package com.temzit.vault;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

public class Store {
    public static class Doc {
        public String id, title, type, owner, file, mime, expiry = "";
        public long added;
        public JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("title", title); o.put("type", type); o.put("owner", owner);
            o.put("file", file); o.put("mime", mime); o.put("expiry", expiry); o.put("added", added);
            return o;
        }
        public static Doc fromJson(JSONObject o) throws Exception {
            Doc d = new Doc();
            d.id = o.getString("id"); d.title = o.optString("title", ""); d.type = o.optString("type", "أخرى");
            // a document with no type still has to land in a group, never on a blank header
            if (d.type.length() == 0) d.type = "أخرى";
            d.owner = o.optString("owner", ""); d.file = o.getString("file"); d.mime = o.optString("mime", "");
            d.expiry = o.optString("expiry", ""); d.added = o.optLong("added", 0);
            return d;
        }
        public boolean isPdf() {
            return "application/pdf".equals(mime) || file.toLowerCase(Locale.US).endsWith(".pdf");
        }
        /** Days until expiry (negative = already expired); null when no expiry date. */
        public Long daysLeft() {
            if (expiry == null || expiry.isEmpty()) return null;
            try { return ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(expiry)); }
            catch (Exception e) { return null; }
        }
    }

    public static final String[] DEFAULT_TYPES = {"هوية", "عمل", "سيارة", "منزل", "صحة", "تعليم", "مالية", "أخرى"};

    static android.content.SharedPreferences sp(Context c) { return c.getSharedPreferences("s", 0); }

    public static String builtinIcon(String type) {
        switch (type) {
            case "هوية": return "\uD83E\uDEAA";
            case "عمل": return "\uD83D\uDCBC";
            case "سيارة": return "\uD83D\uDE97";
            case "منزل": return "\uD83C\uDFE0";
            case "صحة": return "\uD83C\uDFE5";
            case "تعليم": return "\uD83C\uDF93";
            case "مالية": return "\uD83D\uDCB3";
            default: return "\uD83D\uDCC4";
        }
    }

    static JSONObject emojiMap(Context c) {
        try { return new JSONObject(sp(c).getString("emoji", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    public static String icon(Context c, String type) {
        String e = emojiMap(c).optString(type, "");
        return e.isEmpty() ? builtinIcon(type) : e;
    }

    public static void setEmoji(Context c, String type, String emoji) {
        try {
            JSONObject o = emojiMap(c);
            o.put(type, emoji);
            sp(c).edit().putString("emoji", o.toString()).apply();
        } catch (Exception e) { }
    }

    public static List<String> customTypes(Context c) {
        List<String> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("custom", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(a.getString(i));
        } catch (Exception e) { }
        return l;
    }

    public static void addCustomType(Context c, String name, String emoji) {
        List<String> l = customTypes(c);
        if (!l.contains(name) && !Arrays.asList(DEFAULT_TYPES).contains(name)) l.add(name);
        sp(c).edit().putString("custom", new JSONArray(l).toString()).apply();
        setEmoji(c, name, emoji);
    }

    public static void removeCustomType(Context c, String name) {
        List<String> l = customTypes(c);
        l.remove(name);
        sp(c).edit().putString("custom", new JSONArray(l).toString()).apply();
        // drop the icon and colour that belonged to the removed type
        try {
            JSONObject o = emojiMap(c);
            o.remove(name);
            sp(c).edit().putString("emoji", o.toString()).apply();
        } catch (Exception e) { }
        setColor(c, name, -1);
    }

    /** Defaults, then custom types, then any type used by a document. */
    public static List<String> allTypes(Context c, List<Doc> docs) {
        List<String> l = new ArrayList<>(Arrays.asList(DEFAULT_TYPES));
        for (String t : customTypes(c)) if (!l.contains(t)) l.add(t);
        List<String> extra = new ArrayList<>();
        for (Doc d : docs) if (d.type.length() > 0 && !l.contains(d.type) && !extra.contains(d.type)) extra.add(d.type);
        Collections.sort(extra);
        l.addAll(extra);
        return l;
    }

    public static int colorIdx(Context c, String type) {
        try { return new JSONObject(sp(c).getString("tcolor", "{}")).optInt(type, -1); } catch (Exception e) { return -1; }
    }
    public static void setColor(Context c, String type, int idx) {
        try {
            JSONObject o = new JSONObject(sp(c).getString("tcolor", "{}"));
            if (idx < 0) o.remove(type); else o.put(type, idx);
            sp(c).edit().putString("tcolor", o.toString()).apply();
        } catch (Exception e) { }
    }
    public static int themeMode(Context c) { return sp(c).getInt("theme", 0); }
    /** 0 = system, 1 = Arabic, 2 = English. */
    public static int langMode(Context c) { return sp(c).getInt("lang", 0); }

    static File dir(Context c) {
        File f = new File(c.getFilesDir(), "docs");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    public static File fileOf(Context c, Doc d) { return new File(dir(c), d.file); }

    /** True when the index on disk could not be read in full; save() then keeps the old file intact. */
    static boolean indexBroken = false;

    public static synchronized List<Doc> load(Context c) {
        File f = new File(c.getFilesDir(), "index.json");
        if (!f.exists()) {
            // the index vanished (a crash between the two writes): fall back to the last good copy
            List<Doc> bak = readIndex(new File(c.getFilesDir(), "index.json.bak"));
            return bak != null ? bak : new ArrayList<>();
        }
        List<Doc> l = readIndex(f);
        if (l != null) { indexBroken = false; return l; }
        // Never hand back half a list: a partial index saved again would drop documents for good.
        keepBroken(c, f);
        List<Doc> bak = readIndex(new File(c.getFilesDir(), "index.json.bak"));
        return bak != null ? bak : new ArrayList<>();
    }

    /** All-or-nothing read: null when the file is unreadable or not a complete JSON array. */
    static List<Doc> readIndex(File f) {
        if (!f.exists()) return null;
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            InputStream in = new FileInputStream(f);
            try {
                byte[] t = new byte[8192]; int n;
                while ((n = in.read(t)) != -1) b.write(t, 0, n);
            } finally { in.close(); }
            JSONArray a = new JSONArray(b.toString("UTF-8"));
            List<Doc> l = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) l.add(Doc.fromJson(a.getJSONObject(i)));
            return l;
        } catch (Exception e) { return null; }
    }

    /** Keep the first unreadable index so the documents can still be recovered by hand. */
    static void keepBroken(Context c, File f) {
        indexBroken = true;
        File bad = new File(c.getFilesDir(), "index.json.bad");
        if (bad.exists()) return;
        try { copyFile(f, bad); } catch (Exception e) { }
    }

    static void copyFile(File src, File dst) throws IOException {
        InputStream in = new FileInputStream(src);
        try {
            FileOutputStream o = new FileOutputStream(dst);
            try {
                byte[] t = new byte[8192]; int n;
                while ((n = in.read(t)) != -1) o.write(t, 0, n);
                o.getFD().sync();
            } finally { o.close(); }
        } finally { in.close(); }
    }

    public static byte[] toIndexBytes(List<Doc> l) throws Exception {
        JSONArray a = new JSONArray();
        for (Doc d : l) a.put(d.toJson());
        return a.toString().getBytes("UTF-8");
    }

    public static synchronized void save(Context c, List<Doc> l) throws Exception {
        File dir = c.getFilesDir();
        File f = new File(dir, "index.json");
        File tmp = new File(dir, "index.json.tmp");
        FileOutputStream o = new FileOutputStream(tmp);
        try {
            o.write(toIndexBytes(l));
            o.getFD().sync();
        } finally { o.close(); }
        // keep the last good index, then swap it in; the old file is never deleted before the new one is in place
        if (f.exists() && !indexBroken) {
            try { copyFile(f, new File(dir, "index.json.bak")); } catch (Exception e) { }
        }
        if (!tmp.renameTo(f)) {
            copyFile(tmp, f);
            tmp.delete();
        }
        indexBroken = false;
    }

    public static String displayName(Context c, Uri u) {
        Cursor q = null;
        try {
            q = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (q != null && q.moveToFirst()) return q.getString(0);
        } catch (Exception e) { } finally { if (q != null) q.close(); }
        String p = u.getLastPathSegment();
        return p == null ? "document" : p;
    }

    /** Copies a picked file into private storage. Returns a Doc not yet in the index. */
    public static Doc importUri(Context c, Uri u) throws Exception {
        String mime = c.getContentResolver().getType(u);
        String name = displayName(c, u);
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot >= name.length() - 6) ext = name.substring(dot).toLowerCase(Locale.US).replaceAll("[^a-z0-9.]", "");
        if (mime == null || mime.equals("application/octet-stream")) {
            if (ext.equals(".pdf")) mime = "application/pdf";
            else if (ext.equals(".png")) mime = "image/png";
            else if (ext.equals(".jpg") || ext.equals(".jpeg")) mime = "image/jpeg";
            else if (ext.equals(".webp")) mime = "image/webp";
        }
        if (mime == null || !(mime.startsWith("image/") || mime.equals("application/pdf")))
            throw new IOException("unsupported");
        if (ext.isEmpty()) ext = mime.equals("application/pdf") ? ".pdf" : ".jpg";
        Doc d = new Doc();
        d.id = UUID.randomUUID().toString();
        d.file = d.id + ext;
        d.mime = mime;
        d.added = System.currentTimeMillis();
        d.title = dot > 0 ? name.substring(0, dot) : name;
        d.type = "أخرى"; d.owner = "";
        File out = new File(dir(c), d.file);
        InputStream in = c.getContentResolver().openInputStream(u);
        if (in == null) throw new IOException("cannot open");
        try {
            FileOutputStream o = new FileOutputStream(out);
            try {
                byte[] t = new byte[65536]; int n;
                // read to -1: a provider may return 0 and then more, and stopping at 0 truncates the document
                while ((n = in.read(t)) != -1) o.write(t, 0, n);
                o.getFD().sync();
            } finally { o.close(); }
        } catch (IOException | RuntimeException e) {
            out.delete(); // never leave a half-copied document behind
            throw e;
        } finally { in.close(); }
        return d;
    }

    public static void deleteFile(Context c, Doc d) { new File(dir(c), d.file).delete(); }
}
