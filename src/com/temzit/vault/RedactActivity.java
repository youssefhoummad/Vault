package com.temzit.vault;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.*;

/** Black out parts of a document, then share the redacted copy. The stored file is never touched.
 *  Images: one page. PDFs: pages rendered to bitmaps, redacted page by page, shared as images or a flattened PDF. */
public class RedactActivity extends Activity {
    Ui ui;
    Store.Doc doc;
    RView rv;
    boolean pdf;
    int page, pageCount = 1;
    PdfRenderer renderer;
    final LruCache<Integer, Bitmap> pageCache = new LruCache<Integer, Bitmap>(60 * 1024 * 1024) {
        @Override protected int sizeOf(Integer k, Bitmap b) { return b.getByteCount(); }
    };
    final Map<Integer, List<RectF>> pageRects = new HashMap<>();
    /** Rectangles as they were when the share started (taken on the UI thread, read by the share thread). */
    Map<Integer, List<RectF>> burnSnapshot;
    TextView pageTv;

    @Override protected void attachBaseContext(Context b) { super.attachBaseContext(Ui.wrap(b)); }

    @Override protected void onStart() { super.onStart(); Lock.onStart(this); }
    @Override protected void onStop() { super.onStop(); Lock.onStop(this); }
    @Override public void startActivityForResult(Intent i, int r, Bundle o) { Lock.noteLaunch(this, i); super.startActivityForResult(i, r, o); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        String id = getIntent().getStringExtra("id");
        for (Store.Doc d : Store.load(this)) if (d.id.equals(id)) doc = d;
        if (doc == null || !Store.fileOf(this, doc).exists()) { finish(); return; }
        Ui.lockPhoneOrientation(this);
        pdf = doc.isPdf();
        Bitmap bm;
        try {
            if (pdf) {
                renderer = new PdfRenderer(ParcelFileDescriptor.open(Store.fileOf(this, doc), ParcelFileDescriptor.MODE_READ_ONLY));
                pageCount = renderer.getPageCount();
                bm = pageBitmap(0);
            } else {
                bm = Share.loadBitmap(Store.fileOf(this, doc));
            }
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.open_fail), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        pageRects.put(0, new ArrayList<RectF>());

        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setLayoutDirection(Ui.dirOf(this));
        rv = new RView(this, bm, pageRects.get(0));
        root.addView(rv, new FrameLayout.LayoutParams(-1, -1));

        // top bar: close, title + hint, undo
        final LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xCC000000);
        final int pad = ui.dp(12);
        top.setPadding(pad, pad, pad, pad);
        FrameLayout close = ui.iconButton("close", 0x33FFFFFF, Color.WHITE, new View.OnClickListener() { public void onClick(View v) { finish(); } });
        top.addView(close, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(ui.dp(8), 0, ui.dp(8), 0);
        col.addView(ui.tv(getString(R.string.redact_title), 17, Color.WHITE, true));
        col.addView(ui.tv(getString(R.string.redact_hint), 12.5f, 0xB3FFFFFF, false));
        top.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        FrameLayout undo = ui.iconButton("undo", 0x33FFFFFF, Color.WHITE, new View.OnClickListener() { public void onClick(View v) { rv.undo(); } });
        top.addView(undo, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // bottom bar: page navigation row (PDF only) above a clean actions row
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(0xCC000000);
        bottom.setPadding(pad, pad, pad, pad);
        if (pdf) {
            // previous is at the start side pointing outward, next at the end side; both flip with direction
            boolean rtl = L.rtl(this);
            LinearLayout pager = new LinearLayout(this);
            pager.setOrientation(LinearLayout.HORIZONTAL);
            pager.setGravity(Gravity.CENTER);
            FrameLayout prev = ui.iconButton("arrow_forward", 0x33FFFFFF, Color.WHITE, new View.OnClickListener() { public void onClick(View v) { go(-1); } });
            if (!rtl) ((ImageView) prev.getChildAt(0)).setRotation(180);
            pager.addView(prev, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
            pageTv = ui.tv("", 14, Color.WHITE, true);
            pageTv.setGravity(Gravity.CENTER);
            pageTv.setTextDirection(View.TEXT_DIRECTION_LTR); // keep "2 / 5" in this order inside both directions
            pager.addView(pageTv, new LinearLayout.LayoutParams(ui.dp(64), -2));
            FrameLayout next = ui.iconButton("arrow_forward", 0x33FFFFFF, Color.WHITE, new View.OnClickListener() { public void onClick(View v) { go(1); } });
            if (rtl) ((ImageView) next.getChildAt(0)).setRotation(180);
            pager.addView(next, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
            bottom.addView(pager, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        if (pdf) actions.setPadding(0, ui.dp(10), 0, 0);
        TextView clear = ui.tv(getString(R.string.clear_all), 15, Color.WHITE, true);
        clear.setGravity(Gravity.CENTER);
        clear.setSingleLine(true);
        clear.setMinHeight(ui.dp(52));
        clear.setPadding(ui.dp(16), 0, ui.dp(16), 0);
        clear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { clearAll(); } });
        actions.addView(clear, new LinearLayout.LayoutParams(-2, -2));
        View gap = new View(this);
        actions.addView(gap, new LinearLayout.LayoutParams(ui.dp(12), 1));
        TextView share = ui.button(getString(R.string.share), true, new View.OnClickListener() { public void onClick(View v) { shareMenu(); } });
        share.setSingleLine(true);
        share.setEllipsize(android.text.TextUtils.TruncateAt.END);
        actions.addView(share, new LinearLayout.LayoutParams(0, -2, 1));
        bottom.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        setContentView(root); Ui.applyLangDir(this, root);
        updatePageTv();
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            top.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                    top.setPadding(pad, pad + in.getInsets(WindowInsets.Type.statusBars()).top, pad, pad);
                    bottom.setPadding(pad, pad, pad, pad + in.getInsets(WindowInsets.Type.navigationBars()).bottom);
                    return in;
                }
            });
        }
    }

    void updatePageTv() {
        if (pageTv != null) pageTv.setText((page + 1) + " / " + pageCount);
    }

    /** Render a PDF page to a bitmap (cached). */
    Bitmap pageBitmap(int i) {
        Bitmap c = pageCache.get(i);
        if (c != null) return c;
        Bitmap bm;
        synchronized (renderer) {
            PdfRenderer.Page p = renderer.openPage(i);
            int w = Math.min(p.getWidth() * 2, 1800);
            bm = Bitmap.createBitmap(w, (int) ((float) w * p.getHeight() / p.getWidth()), Bitmap.Config.ARGB_8888);
            bm.eraseColor(Color.WHITE);
            p.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
            p.close();
        }
        pageCache.put(i, bm);
        return bm;
    }

    void go(int d) {
        int n = page + d;
        if (n < 0 || n >= pageCount) return;
        page = n;
        List<RectF> r = pageRects.get(page);
        if (r == null) { r = new ArrayList<RectF>(); pageRects.put(page, r); }
        rv.setPage(pageBitmap(page), r);
        updatePageTv();
    }

    void clearAll() {
        boolean any = false;
        for (List<RectF> r : pageRects.values()) if (!r.isEmpty()) { r.clear(); any = true; }
        if (any) rv.invalidate();
    }

    int totalRects() {
        int n = 0;
        for (List<RectF> r : pageRects.values()) n += r.size();
        return n;
    }

    void shareMenu() {
        if (totalRects() == 0) {
            Toast.makeText(this, getString(R.string.redact_need_one), Toast.LENGTH_LONG).show();
            return;
        }
        if (!pdf) { shareRedacted(); return; }
        new AlertDialog.Builder(this).setTitle(getString(R.string.share_redacted))
                .setItems(new String[]{getString(R.string.share_images), getString(R.string.share_pdf)}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { shareRedactedPdf(w == 1); }
                }).show();
    }

    /** Copy of the rectangles, so a share never races the finger drawing another one. */
    Map<Integer, List<RectF>> snapshotRects() {
        Map<Integer, List<RectF>> m = new HashMap<>();
        for (Map.Entry<Integer, List<RectF>> e : pageRects.entrySet()) m.put(e.getKey(), new ArrayList<>(e.getValue()));
        return m;
    }

    /** Burn every rectangle into its page bitmap, exactly what gets shared. */
    Bitmap burnedPage(int i) {
        Bitmap out = pageBitmap(i).copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(out);
        Paint p = new Paint();
        p.setColor(Color.BLACK);
        List<RectF> r = burnSnapshot != null ? burnSnapshot.get(i) : pageRects.get(i);
        if (r != null) for (RectF f : r) c.drawRect(f, p);
        return out;
    }

    void shareRedacted() {
        Toast.makeText(this, getString(R.string.preparing_image), Toast.LENGTH_SHORT).show();
        final List<RectF> snap = new ArrayList<>(rv.rects);
        new Thread(new Runnable() { public void run() {
            File out = null;
            try {
                Share.clean(RedactActivity.this);
                Bitmap burned = rv.burned(snap);
                out = Share.savePng(RedactActivity.this, burned, Share.baseName(doc.title) + "-" + getString(R.string.redacted_suffix));
                burned.recycle();
            } catch (Exception e) { }
            final File f = out;
            runOnUiThread(new Runnable() { public void run() {
                if (f == null) Toast.makeText(RedactActivity.this, getString(R.string.share_fail), Toast.LENGTH_LONG).show();
                else Share.one(RedactActivity.this, f, "image/png", getString(R.string.share_doc));
            } });
        } }).start();
    }

    void shareRedactedPdf(final boolean asPdf) {
        if (pageCount <= 0) { Toast.makeText(this, getString(R.string.share_fail), Toast.LENGTH_LONG).show(); return; }
        burnSnapshot = snapshotRects();
        Toast.makeText(this, getString(R.string.preparing_pages), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() { public void run() {
            String err = null;
            final List<File> pages = new ArrayList<>();
            File pdfOut = null;
            try {
                Share.clean(RedactActivity.this);
                PdfDocument pd = asPdf ? new PdfDocument() : null;
                for (int i = 0; i < pageCount; i++) {
                    Bitmap b = burnedPage(i);
                    if (asPdf) {
                        PdfDocument.Page pg = pd.startPage(new PdfDocument.PageInfo.Builder(b.getWidth(), b.getHeight(), i + 1).create());
                        pg.getCanvas().drawBitmap(b, 0, 0, null);
                        pd.finishPage(pg);
                    } else {
                        pages.add(Share.savePng(RedactActivity.this, b, Share.baseName(doc.title) + "-" + getString(R.string.redacted_suffix) + "-" + (i + 1)));
                    }
                    b.recycle();
                }
                if (asPdf) {
                    pdfOut = new File(Share.dir(RedactActivity.this), Share.baseName(doc.title) + "-" + getString(R.string.redacted_suffix) + ".pdf");
                    FileOutputStream o = new FileOutputStream(pdfOut);
                    pd.writeTo(o);
                    o.close();
                    pd.close();
                }
            } catch (Exception e) { err = "x"; }
            final File pf = pdfOut;
            final String e2 = err;
            runOnUiThread(new Runnable() { public void run() {
                if (e2 != null) { Toast.makeText(RedactActivity.this, getString(R.string.share_fail), Toast.LENGTH_LONG).show(); return; }
                if (asPdf) Share.one(RedactActivity.this, pf, "application/pdf", getString(R.string.share_doc));
                else Share.many(RedactActivity.this, pages, "image/png", getString(R.string.share_doc));
            } });
        } }).start();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (renderer != null) {
            synchronized (renderer) { try { renderer.close(); } catch (Throwable t) { } }
        }
        Share.clean(this);
    }

    /** Image fit to screen; one finger draws black rectangles, two fingers pinch-zoom and pan. Rectangles live in bitmap coordinates. */
    static class RView extends View {
        Bitmap bm;
        List<RectF> rects;
        final Matrix fit = new Matrix(), zm = new Matrix(), disp = new Matrix(), inv = new Matrix();
        RectF cur;
        final Paint black = new Paint();
        final Paint curPaint = new Paint();
        final float[] pts = new float[2];
        final ScaleGestureDetector sgd;
        float lastX, lastY;
        boolean zooming;

        RView(Context c, Bitmap b, List<RectF> r) {
            super(c);
            bm = b;
            rects = r;
            black.setColor(Color.BLACK);
            curPaint.setColor(0xAA000000);
            sgd = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    float cur2 = zoomFactor();
                    float ns = Math.max(1f, Math.min(10f, cur2 * d.getScaleFactor()));
                    float f = ns / cur2;
                    zm.postScale(f, f, d.getFocusX(), d.getFocusY());
                    fix();
                    invalidate();
                    return true;
                }
            });
        }

        void setPage(Bitmap b, List<RectF> r) {
            bm = b;
            rects = r;
            cur = null;
            zm.reset();
            if (getWidth() != 0) {
                computeFit();
                recompute();
            }
            invalidate();
        }

        float zoomFactor() {
            float[] v = new float[9];
            zm.getValues(v);
            return v[Matrix.MSCALE_X];
        }

        void computeFit() {
            float s = Math.min((float) getWidth() / bm.getWidth(), (float) getHeight() / bm.getHeight());
            fit.reset();
            fit.postScale(s, s);
            fit.postTranslate((getWidth() - bm.getWidth() * s) / 2, (getHeight() - bm.getHeight() * s) / 2);
        }

        void recompute() {
            disp.set(fit);
            disp.postConcat(zm);
            disp.invert(inv);
        }

        /** Keep the zoomed image covering the screen, like the viewer's pan clamp. */
        void fix() {
            recompute();
            RectF r = new RectF(0, 0, bm.getWidth(), bm.getHeight());
            disp.mapRect(r);
            float dx = 0, dy = 0;
            if (r.width() <= getWidth()) dx = (getWidth() - r.width()) / 2 - r.left;
            else if (r.left > 0) dx = -r.left;
            else if (r.right < getWidth()) dx = getWidth() - r.right;
            if (r.height() <= getHeight()) dy = (getHeight() - r.height()) / 2 - r.top;
            else if (r.top > 0) dy = -r.top;
            else if (r.bottom < getHeight()) dy = getHeight() - r.bottom;
            zm.postTranslate(dx, dy);
            recompute();
        }

        void undo() {
            if (!rects.isEmpty()) { rects.remove(rects.size() - 1); invalidate(); }
        }

        /** Copy of the current page with the given rectangles burned in black. */
        Bitmap burned(List<RectF> rs) {
            Bitmap out = bm.copy(Bitmap.Config.ARGB_8888, true);
            Canvas c = new Canvas(out);
            for (RectF r : rs) c.drawRect(r, black);
            return out;
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            computeFit();
            recompute();
        }

        void map(MotionEvent e) {
            pts[0] = e.getX();
            pts[1] = e.getY();
            inv.mapPoints(pts);
            pts[0] = Math.max(0, Math.min(bm.getWidth(), pts[0]));
            pts[1] = Math.max(0, Math.min(bm.getHeight(), pts[1]));
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            sgd.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    zooming = false;
                    lastX = e.getX();
                    lastY = e.getY();
                    map(e);
                    cur = new RectF(pts[0], pts[1], pts[0], pts[1]);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    // second finger: stop drawing, switch to zoom/pan
                    if (cur != null) { cur = null; invalidate(); }
                    zooming = true;
                    lastX = (e.getX(0) + e.getX(1)) / 2;
                    lastY = (e.getY(0) + e.getY(1)) / 2;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (e.getPointerCount() >= 2) {
                        float mx = (e.getX(0) + e.getX(1)) / 2, my = (e.getY(0) + e.getY(1)) / 2;
                        zm.postTranslate(mx - lastX, my - lastY);
                        lastX = mx;
                        lastY = my;
                        fix();
                        invalidate();
                    } else if (!zooming && cur != null) {
                        map(e);
                        cur.right = pts[0];
                        cur.bottom = pts[1];
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    // continue the pan from the remaining finger without a jump
                    if (e.getPointerCount() == 2) {
                        int ri = e.getActionIndex() == 0 ? 1 : 0;
                        lastX = e.getX(ri);
                        lastY = e.getY(ri);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (cur != null) {
                        cur.sort();
                        if (cur.width() > 4 && cur.height() > 4) rects.add(cur);
                        cur = null;
                    }
                    zooming = false;
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(e);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(Color.BLACK);
            c.concat(disp);
            c.drawBitmap(bm, 0, 0, null);
            for (RectF r : rects) c.drawRect(r, black);
            if (cur != null) {
                RectF t = new RectF(cur);
                t.sort();
                c.drawRect(t, curPaint);
            }
        }
    }
}
