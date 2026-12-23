package com.temzit.vault;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.pdf.PdfDocument;
import android.media.ExifInterface;
import android.net.Uri;
import java.io.*;
import java.util.*;

/** Sharing helpers: stage copies in the cache, hand them out through ShareProvider, clean up. */
public class Share {
    public static File dir(Context c) {
        File d = new File(c.getCacheDir(), "share");
        if (!d.exists()) d.mkdir();
        return d;
    }

    /** Delete previously staged files. Runs before staging a new share and when a viewer closes. */
    public static void clean(Context c) {
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }

    static String baseName(String title) {
        String s = title == null ? "" : title.replaceAll("[\\\\/:*?\"<>|]", " ").trim();
        return s.isEmpty() ? "khazna" : s;
    }

    public static Uri uri(Context c, File f) {
        return Uri.parse("content://" + c.getPackageName() + ".share/" + f.getName());
    }

    public static void copy(File src, File dst) throws IOException {
        InputStream in = new FileInputStream(src);
        OutputStream o = new FileOutputStream(dst);
        byte[] t = new byte[65536];
        int n;
        // read to -1: stopping at a 0-byte read would cut the shared copy short
        while ((n = in.read(t)) != -1) o.write(t, 0, n);
        in.close();
        o.close();
    }

    public static File savePng(Context c, Bitmap bm, String name) throws IOException {
        File out = new File(dir(c), name + ".png");
        FileOutputStream o = new FileOutputStream(out);
        bm.compress(Bitmap.CompressFormat.PNG, 100, o);
        o.close();
        return out;
    }

    /** Wrap a bitmap in a one-page PDF staged for sharing. */
    public static File toPdf(Context c, Bitmap bm, String name) throws IOException {
        PdfDocument d = new PdfDocument();
        PdfDocument.Page p = d.startPage(new PdfDocument.PageInfo.Builder(bm.getWidth(), bm.getHeight(), 1).create());
        p.getCanvas().drawBitmap(bm, 0, 0, null);
        d.finishPage(p);
        File out = new File(dir(c), name + ".pdf");
        FileOutputStream o = new FileOutputStream(out);
        d.writeTo(o);
        o.close();
        d.close();
        return out;
    }

    public static void one(Context c, File f, String mime, String label) {
        Uri u = uri(c, f);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_STREAM, u);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newUri(c.getContentResolver(), label, u));
        c.startActivity(Intent.createChooser(i, label));
    }

    public static void many(Context c, List<File> fs, String mime, String label) {
        if (fs == null || fs.isEmpty()) return; // nothing staged: no share sheet rather than a crash
        ArrayList<Uri> us = new ArrayList<>();
        for (File f : fs) us.add(uri(c, f));
        Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE);
        i.setType(mime);
        i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, us);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // every uri goes into the ClipData: strict receiving apps rely on it for the grant
        ClipData cd = ClipData.newUri(c.getContentResolver(), label, us.get(0));
        for (int k = 1; k < us.size(); k++) cd.addItem(new ClipData.Item(us.get(k)));
        i.setClipData(cd);
        c.startActivity(Intent.createChooser(i, label));
    }

    /** Decode a stored image (downsampled, EXIF rotation applied). */
    public static Bitmap loadBitmap(File f) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int max = Math.max(o.outWidth, o.outHeight), s = 1;
        while (max / s > 3000) s *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = s;
        Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (bm == null) throw new IOException("decode");
        int rot = 0;
        try {
            int ori = new ExifInterface(f.getAbsolutePath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            if (ori == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
            else if (ori == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
            else if (ori == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
        } catch (Throwable t) { }
        if (rot != 0) {
            Matrix m = new Matrix();
            m.postRotate(rot);
            bm = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
        }
        return bm;
    }
}
