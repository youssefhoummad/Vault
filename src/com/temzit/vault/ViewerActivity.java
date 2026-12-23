package com.temzit.vault;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.os.Build;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ViewerActivity extends Activity {
    Ui ui;
    Store.Doc doc;
    List<Store.Doc> all;
    LinearLayout bar;
    FrameLayout shareFab;
    TextView titleTv;
    boolean overlay = true;
    PdfRenderer renderer;
    ExecutorService ex = Executors.newSingleThreadExecutor();
    LruCache<Integer, Bitmap> cache = new LruCache<Integer, Bitmap>(60 * 1024 * 1024) {
        @Override protected int sizeOf(Integer k, Bitmap b) { return b.getByteCount(); }
    };

    @Override protected void attachBaseContext(Context b) { super.attachBaseContext(Ui.wrap(b)); }

    @Override protected void onStart() { super.onStart(); Lock.onStart(this); }
    @Override protected void onStop() { super.onStop(); Lock.onStop(this); }
    @Override public void startActivityForResult(Intent i, int r, Bundle o) { Lock.noteLaunch(this, i); super.startActivityForResult(i, r, o); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.lockPhoneOrientation(this);
        ui = new Ui(this);
        String id = getIntent().getStringExtra("id");
        all = Store.load(this);
        for (Store.Doc d : all) if (d.id.equals(id)) doc = d;
        if (doc == null || !Store.fileOf(this, doc).exists()) { Toast.makeText(this, getString(R.string.doc_not_found), Toast.LENGTH_SHORT).show(); finish(); return; }

        // Normal, non-fullscreen viewer: the status bar and gesture/nav bar stay
        // visible at all times and the document area is fixed. Tapping the document
        // only shows or hides the overlay buttons; nothing touches the system bars.
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setLayoutDirection(Ui.dirOf(this));

        View content = null;
        try {
            content = doc.isPdf() ? pdfView() : imageView();
        } catch (Throwable t) {
            TextView e = ui.tv(getString(R.string.open_fail), 16, Color.WHITE, false);
            e.setGravity(Gravity.CENTER);
            content = e;
        }
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xCC000000);
        final int pad = ui.dp(12);
        bar.setPadding(pad, pad, pad, pad);
        FrameLayout close = ui.iconButton("close", 0x33FFFFFF, Color.WHITE, new View.OnClickListener() { public void onClick(View v) { finish(); } });
        bar.addView(close, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        titleTv = ui.tv(doc.title, 17, Color.WHITE, true);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleTv.setPadding(ui.dp(8), 0, ui.dp(8), 0);
        bar.addView(titleTv, new LinearLayout.LayoutParams(0, -2, 1));
        FrameLayout edit = ui.iconButton("edit", 0x33FFFFFF, Color.WHITE, new View.OnClickListener() { public void onClick(View v) { edit(); } });
        edit.setContentDescription(getString(R.string.desc_edit));
        bar.addView(edit, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // share: floating button at the bottom, hides with the overlay
        shareFab = new FrameLayout(this);
        GradientDrawable fg = ui.round(ui.terCont, 32);
        shareFab.setBackground(fg);
        shareFab.addView(ui.icon("ios_share", ui.onTerCont, 26), new FrameLayout.LayoutParams(ui.dp(26), ui.dp(26), Gravity.CENTER));
        ui.morph(shareFab, fg, 32, 22);
        shareFab.setElevation(ui.dp(6));
        shareFab.setContentDescription(getString(R.string.share));
        shareFab.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { shareMenu(); } });
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(ui.dp(64), ui.dp(64), Gravity.BOTTOM | Gravity.END);
        sp.setMargins(ui.dp(20), 0, ui.dp(20), ui.dp(28));
        root.addView(shareFab, sp);
        setContentView(root); Ui.applyLangDir(this, root);
        setOverlay(false);
    }

    void setOverlay(boolean show) {
        overlay = show;
        // Only the overlay buttons toggle; the system bars never change.
        bar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (shareFab != null) shareFab.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    void toggle() { setOverlay(!overlay); }

    static final int REQ_REPLACE = 7;
    Store.Doc pendingNew;

    void dropPending() { if (pendingNew != null) { Store.deleteFile(this, pendingNew); pendingNew = null; } }

    void pickReplacement() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "application/pdf"});
        startActivityForResult(i, REQ_REPLACE);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_REPLACE || res != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri u = data.getData();
        Toast.makeText(this, getString(R.string.copying_file), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() { public void run() {
            Store.Doc n = null;
            try { n = Store.importUri(ViewerActivity.this, u); } catch (Exception e) { }
            final Store.Doc nf = n;
            runOnUiThread(new Runnable() { public void run() {
                if (nf == null) { Toast.makeText(ViewerActivity.this, getString(R.string.bad_file), Toast.LENGTH_LONG).show(); return; }
                dropPending();
                pendingNew = nf;
                if (DocForm.replaceNote != null) {
                    DocForm.replaceNote.setText(getString(R.string.replace_note));
                    DocForm.replaceNote.setVisibility(View.VISIBLE);
                }
            } });
        } }).start();
    }

    void edit() {
        DocForm.show(this, ui, all, doc, false, new DocForm.Done() {
            public void onSave() {
                String old = null;
                if (pendingNew != null) {
                    old = doc.file;
                    doc.file = pendingNew.file; doc.mime = pendingNew.mime;
                    pendingNew = null;
                }
                boolean saved = true;
                try { Store.save(ViewerActivity.this, all); } catch (Exception e) { saved = false; }
                // the replaced file is deleted only once the index records the new one
                if (saved && old != null) {
                    new File(Store.dir(ViewerActivity.this), old).delete();
                    recreate();
                    return;
                }
                titleTv.setText(doc.title);
            }
            public void onCancel() { dropPending(); }
            public void onDelete() {
                dropPending();
                all.remove(doc);
                Store.deleteFile(ViewerActivity.this, doc);
                try { Store.save(ViewerActivity.this, all); } catch (Exception e) { }
                finish();
            }
        }, new DocForm.Replace() { public void pick() { pickReplacement(); } });
    }

    // ---------- images ----------
    View imageView() throws Exception {
        Zoom z = new Zoom(this);
        z.setImageBitmap(Share.loadBitmap(Store.fileOf(this, doc)));
        return z;
    }

    // ---------- share ----------
    void shareMenu() {
        final boolean pdf = doc.isPdf();
        String[] items = pdf
                ? new String[]{getString(R.string.share_pdf), getString(R.string.share_images), getString(R.string.share_redact)}
                : new String[]{getString(R.string.share_image), getString(R.string.share_pdf), getString(R.string.share_redact)};
        new AlertDialog.Builder(this).setTitle(getString(R.string.share_doc))
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (pdf) {
                            if (w == 0) shareOriginal();
                            else if (w == 1) sharePdfAsImages();
                            else startActivity(new Intent(ViewerActivity.this, RedactActivity.class).putExtra("id", doc.id));
                        } else {
                            if (w == 0) shareOriginal();
                            else if (w == 1) shareImageAsPdf();
                            else startActivity(new Intent(ViewerActivity.this, RedactActivity.class).putExtra("id", doc.id));
                        }
                    }
                }).show();
    }

    interface Job { Runnable run() throws Exception; }

    /** Stage files in the cache off the main thread, then hand them to the share sheet. */
    void shareTask(final Job j) {
        Toast.makeText(this, getString(R.string.preparing_file), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() { public void run() {
            Runnable next = null;
            try {
                Share.clean(ViewerActivity.this);
                next = j.run();
            } catch (Exception e) { }
            final Runnable n = next;
            runOnUiThread(new Runnable() { public void run() {
                if (n != null) n.run();
                else Toast.makeText(ViewerActivity.this, getString(R.string.share_fail), Toast.LENGTH_LONG).show();
            } });
        } }).start();
    }

    void shareOriginal() {
        shareTask(new Job() { public Runnable run() throws Exception {
            File src = Store.fileOf(ViewerActivity.this, doc);
            String n = src.getName();
            String ext = n.contains(".") ? n.substring(n.lastIndexOf('.')) : (doc.isPdf() ? ".pdf" : ".jpg");
            final File out = new File(Share.dir(ViewerActivity.this), Share.baseName(doc.title) + ext);
            Share.copy(src, out);
            final String mime = doc.isPdf() ? "application/pdf" : (doc.mime == null || doc.mime.isEmpty() ? "image/*" : doc.mime);
            return new Runnable() { public void run() { Share.one(ViewerActivity.this, out, mime, getString(R.string.share_doc)); } };
        } });
    }

    void shareImageAsPdf() {
        shareTask(new Job() { public Runnable run() throws Exception {
            Bitmap bm = Share.loadBitmap(Store.fileOf(ViewerActivity.this, doc));
            final File out = Share.toPdf(ViewerActivity.this, bm, Share.baseName(doc.title));
            return new Runnable() { public void run() { Share.one(ViewerActivity.this, out, "application/pdf", getString(R.string.share_doc)); } };
        } });
    }

    void sharePdfAsImages() {
        shareTask(new Job() { public Runnable run() throws Exception {
            PdfRenderer r = new PdfRenderer(ParcelFileDescriptor.open(Store.fileOf(ViewerActivity.this, doc), ParcelFileDescriptor.MODE_READ_ONLY));
            final List<File> pages = new ArrayList<>();
            int n = r.getPageCount();
            if (n == 0) { r.close(); throw new IOException("empty pdf"); }
            for (int i = 0; i < n; i++) {
                PdfRenderer.Page p = r.openPage(i);
                int w = Math.min(p.getWidth() * 2, 1800);
                int ph2 = p.getWidth() > 0 ? (int) ((float) w * p.getHeight() / p.getWidth()) : w;
                Bitmap bm = Bitmap.createBitmap(w, ph2, Bitmap.Config.ARGB_8888);
                bm.eraseColor(Color.WHITE);
                p.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                p.close();
                pages.add(Share.savePng(ViewerActivity.this, bm, Share.baseName(doc.title) + "-" + (i + 1)));
                bm.recycle();
            }
            r.close();
            return new Runnable() { public void run() { Share.many(ViewerActivity.this, pages, "image/png", getString(R.string.share_doc)); } };
        } });
    }

    class Zoom extends ImageView {
        final Matrix m = new Matrix();
        float base = 1;
        final ScaleGestureDetector sgd;
        final GestureDetector gd;

        Zoom(Context c) {
            super(c);
            setScaleType(ScaleType.MATRIX);
            sgd = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    float cur = cur();
                    float ns = Math.max(base, Math.min(base * 6, cur * d.getScaleFactor()));
                    float f = ns / cur;
                    m.postScale(f, f, d.getFocusX(), d.getFocusY());
                    fix();
                    return true;
                }
            });
            gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onSingleTapConfirmed(MotionEvent e) { toggle(); return true; }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (cur() > base * 1.05f) fit();
                    else { m.postScale(2.5f, 2.5f, e.getX(), e.getY()); fix(); }
                    return true;
                }
                @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                    m.postTranslate(-dx, -dy);
                    fix();
                    return true;
                }
            });
        }

        float cur() { float[] v = new float[9]; m.getValues(v); return v[Matrix.MSCALE_X]; }

        void fit() {
            if (getDrawable() == null || getWidth() == 0) return;
            fittedW = getWidth();
            float bw = getDrawable().getIntrinsicWidth(), bh = getDrawable().getIntrinsicHeight();
            float s = Math.min(getWidth() / bw, getHeight() / bh);
            m.reset();
            m.postScale(s, s);
            m.postTranslate((getWidth() - bw * s) / 2, (getHeight() - bh * s) / 2);
            base = s;
            setImageMatrix(m);
        }

        void fix() {
            if (getDrawable() == null) return;
            RectF r = new RectF(0, 0, getDrawable().getIntrinsicWidth(), getDrawable().getIntrinsicHeight());
            m.mapRect(r);
            float dx = 0, dy = 0;
            if (r.width() <= getWidth()) dx = (getWidth() - r.width()) / 2 - r.left;
            else if (r.left > 0) dx = -r.left; else if (r.right < getWidth()) dx = getWidth() - r.right;
            if (r.height() <= getHeight()) dy = (getHeight() - r.height()) / 2 - r.top;
            else if (r.top > 0) dy = -r.top; else if (r.bottom < getHeight()) dy = getHeight() - r.bottom;
            m.postTranslate(dx, dy);
            setImageMatrix(m);
        }

        int fittedW = -1;
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            // Refit only when the width changes (rotation). Height-only changes must
            // not move the document.
            if (w != fittedW) fit();
        }
        @Override public void setImageBitmap(Bitmap b) { fittedW = -1; super.setImageBitmap(b); fit(); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            sgd.onTouchEvent(e);
            if (!sgd.isInProgress()) gd.onTouchEvent(e);
            return true;
        }
    }

    // ---------- PDF ----------
    View pdfView() throws Exception {
        final File f = Store.fileOf(this, doc);
        renderer = new PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY));
        final int n = renderer.getPageCount();
        final int[] pw = new int[n], ph = new int[n];
        for (int i = 0; i < n; i++) {
            PdfRenderer.Page p = renderer.openPage(i);
            pw[i] = p.getWidth(); ph[i] = p.getHeight();
            p.close();
        }
        final int sw = getResources().getDisplayMetrics().widthPixels;
        final int renderW = (int) Math.min(sw * 1.6f, 1800);
        ListView lv = new ListView(this);
        lv.setDivider(new ColorDrawable(0xFF202020));
        lv.setDividerHeight(ui.dp(8));
        lv.setBackgroundColor(0xFF202020);
        lv.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        lv.setAdapter(new BaseAdapter() {
            public int getCount() { return n; }
            public Object getItem(int i) { return i; }
            public long getItemId(int i) { return i; }
            public View getView(final int pos, View v, ViewGroup parent) {
                final ImageView iv = (v instanceof ImageView) ? (ImageView) v : new ImageView(ViewerActivity.this);
                iv.setBackgroundColor(Color.WHITE);
                iv.setScaleType(ImageView.ScaleType.FIT_XY);
                // a damaged page can report width 0; never divide by it
                int rowH = pw[pos] > 0 ? (int) ((float) sw * ph[pos] / pw[pos]) : sw;
                iv.setLayoutParams(new AbsListView.LayoutParams(sw, rowH));
                iv.setTag(pos);
                Bitmap c = cache.get(pos);
                if (c != null) { iv.setImageBitmap(c); return iv; }
                iv.setImageBitmap(null);
                ex.execute(new Runnable() { public void run() {
                    Bitmap bm = null;
                    try {
                        synchronized (renderer) {
                            if (isDestroyed()) return;
                            PdfRenderer.Page p = renderer.openPage(pos);
                            int bh = pw[pos] > 0 ? (int) ((float) renderW * ph[pos] / pw[pos]) : renderW;
                            bm = Bitmap.createBitmap(renderW, bh, Bitmap.Config.ARGB_8888);
                            bm.eraseColor(Color.WHITE);
                            p.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                            p.close();
                        }
                    } catch (Throwable t) { return; }
                    final Bitmap fin = bm;
                    cache.put(pos, fin);
                    runOnUiThread(new Runnable() { public void run() {
                        if (iv.getTag() != null && ((Integer) iv.getTag()) == pos) iv.setImageBitmap(fin);
                    } });
                } });
                return iv;
            }
        });
        return new PdfZoom(this, lv);
    }

    // Zoomable container for the PDF list: pinch zoom, one-finger pan while zoomed
    // (panning past the top/bottom edge scrolls to the next pages), double-tap zoom.
    // It owns every tap in the viewer area, so a tap anywhere - on a page or on the
    // empty background below a short document - toggles the overlay.
    class PdfZoom extends FrameLayout {
        float scale = 1f, tx = 0, ty = 0, lastX, lastY;
        boolean tookOver;
        final ListView child;
        final ScaleGestureDetector sd;
        final GestureDetector gd;

        PdfZoom(Context c, ListView lv) {
            super(c);
            child = lv;
            child.setPivotX(0); child.setPivotY(0);
            addView(lv, new FrameLayout.LayoutParams(-1, -1));
            sd = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    float ns = Math.max(1f, Math.min(5f, scale * d.getScaleFactor()));
                    float k = ns / scale;
                    tx = d.getFocusX() - (d.getFocusX() - tx) * k;
                    ty = d.getFocusY() - (d.getFocusY() - ty) * k;
                    scale = ns;
                    applyT();
                    return true;
                }
            });
            gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onSingleTapConfirmed(MotionEvent e) { toggle(); return true; }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (scale > 1.01f) { scale = 1f; tx = ty = 0; }
                    else { scale = 2.5f; tx = e.getX() * (1 - 2.5f); ty = e.getY() * (1 - 2.5f); }
                    applyT();
                    return true;
                }
            });
        }

        void applyT() {
            float w = getWidth(), h = getHeight();
            float minTx = Math.min(0, w - w * scale), minTy = Math.min(0, h - h * scale);
            if (tx < minTx) tx = minTx; if (tx > 0) tx = 0;
            if (ty < minTy) ty = minTy; if (ty > 0) ty = 0;
            child.setScaleX(scale); child.setScaleY(scale);
            child.setTranslationX(tx); child.setTranslationY(ty);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); applyT(); }

        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            sd.onTouchEvent(e);
            gd.onTouchEvent(e);
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                tookOver = false;
                lastX = e.getX(); lastY = e.getY();
            } else if (act == MotionEvent.ACTION_POINTER_UP) {
                int i = e.getActionIndex() == 0 ? 1 : 0;
                lastX = e.getX(i); lastY = e.getY(i);
            }
            boolean mine = tookOver || e.getPointerCount() > 1 || scale > 1.01f;
            if (mine) {
                if (!tookOver) {
                    tookOver = true;
                    MotionEvent c = MotionEvent.obtain(e);
                    c.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(c);
                    c.recycle();
                }
                if (act == MotionEvent.ACTION_MOVE && e.getPointerCount() == 1 && !sd.isInProgress() && scale > 1.01f) {
                    float dx = e.getX() - lastX, dy = e.getY() - lastY;
                    float w = getWidth(), h = getHeight();
                    float minTx = Math.min(0, w - w * scale);
                    tx += dx; if (tx < minTx) tx = minTx; if (tx > 0) tx = 0;
                    float minTy = Math.min(0, h - h * scale);
                    float nty = ty + dy, excess = 0;
                    if (nty > 0) { excess = nty; nty = 0; }
                    else if (nty < minTy) { excess = nty - minTy; nty = minTy; }
                    ty = nty;
                    if (excess != 0) child.scrollListBy((int) -excess);
                    applyT();
                }
                lastX = e.getX(); lastY = e.getY();
                if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) tookOver = false;
                return true;
            }
            lastX = e.getX(); lastY = e.getY();
            return super.dispatchTouchEvent(e);
        }
    }

    /** The PDF page list sizes pages from the screen width once, so a tablet rotation rebuilds it. */
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (doc != null && doc.isPdf()) recreate();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        ex.shutdownNow();
        if (renderer != null) {
            synchronized (renderer) { try { renderer.close(); } catch (Throwable t) { } }
        }
        Share.clean(this);
    }
}
