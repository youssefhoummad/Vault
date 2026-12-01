package com.temzit.vault;

import android.content.Context;
import android.view.View;

/** Locale helpers: English-vs-Arabic phrasing for count sentences, display names
 *  for built-in document types (the stored value always stays Arabic), and the
 *  current layout direction. Plain strings live in res/values(-en)/strings.xml. */
public class L {
    public static boolean en(Context c) {
        return !"ar".equals(c.getResources().getConfiguration().locale.getLanguage());
    }

    public static boolean rtl(Context c) {
        int lang = Store.langMode(c);
        if (lang != 0) return lang == 1; // override: the configuration's direction bits stay the phone's
        return c.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    public static boolean tablet(Context c) {
        return c.getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    /** Display name of a document type. Built-in types are stored under their Arabic
     *  name (data and backups stay compatible); custom types are shown as entered. */
    public static String typeName(Context c, String type) {
        if (type == null) return "";
        if (!en(c)) return type;
        if (type.equals("هوية")) return c.getString(R.string.type_identity);
        if (type.equals("عمل")) return c.getString(R.string.type_work);
        if (type.equals("سيارة")) return c.getString(R.string.type_car);
        if (type.equals("منزل")) return c.getString(R.string.type_home);
        if (type.equals("صحة")) return c.getString(R.string.type_health);
        if (type.equals("تعليم")) return c.getString(R.string.type_education);
        if (type.equals("مالية")) return c.getString(R.string.type_finance);
        if (type.equals("أخرى")) return c.getString(R.string.type_other);
        return type;
    }

    public static String docsCount(Context c, int n) {
        if (en(c)) return n == 1 ? "1 document" : n + " documents";
        return n + " وثيقة";
    }

    public static String attention(Context c, int n) {
        if (en(c)) return n == 1 ? "One document needs attention" : n + " documents need attention";
        return n == 1 ? "وثيقة واحدة تحتاج إلى انتباه" : n + " وثائق تحتاج إلى انتباه";
    }

    public static String expiredAgo(Context c, long days) {
        if (en(c)) return days == 1 ? "Expired 1 day ago" : "Expired " + days + " days ago";
        return "انتهت منذ " + days + " يومًا";
    }

    public static String expiresIn(Context c, long days) {
        if (en(c)) return days == 1 ? "Expires in 1 day" : "Expires in " + days + " days";
        return "تنتهي بعد " + days + " يومًا";
    }

    public static String badFiles(Context c, int n) {
        if (n == 1) return c.getString(R.string.bad_file);
        if (en(c)) return n + " unsupported files (images and PDF files only)";
        return n + " ملف غير مقبول (الصور وملفات PDF فقط)";
    }

    public static String exported(Context c, int n) {
        if (en(c)) return n == 1 ? "Exported: 1 document" : "Exported: " + n + " documents";
        return "تم التصدير: " + n + " وثيقة";
    }

    public static String imported(Context c, int added, int skipped) {
        if (en(c)) {
            String s = added == 1 ? "Imported: 1 new document" : "Imported: " + added + " new documents";
            if (skipped > 0) s += ", " + skipped + " already existed";
            return s;
        }
        return "تم الاستيراد: " + added + " وثيقة جديدة" + (skipped > 0 ? "، و" + skipped + " موجودة مسبقًا" : "");
    }
}
