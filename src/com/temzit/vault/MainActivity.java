package com.temzit.vault;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONArray;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;

public class MainActivity extends Activity {
    static final int REQ_ADD = 1, REQ_EXPORT = 2, REQ_IMPORT = 3;

    Ui ui;
    List<Store.Doc> docs = new ArrayList<>();
    int tab = 0;
    LinearLayout listBox;
    TextView subtitle;
    LinearLayout navBox;
    FrameLayout root;
    final LinkedList<Store.Doc> pending = new LinkedList<>();
    char[] exportPw;
    Uri importUri;
    int enterIndex = 0;
    String query = "";
    LinearLayout searchBar;
    EditText searchField;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.lockPhoneOrientation(this);
        ui = new Ui(this);
        getWindow().setStatusBarColor(ui.bg);
        getWindow().setNavigationBarColor(ui.bg);
        int fl = getWindow().getDecorView().getSystemUiVisibility();
        if (!ui.night) fl |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10 /* light nav bar */;
        getWindow().getDecorView().setSystemUiVisibility(fl);

        root = new FrameLayout(this);
        root.setBackgroundColor(ui.bg);
        int langDir = Store.langMode(this);
        root.setLayoutDirection(langDir == 0 ? Ui.dirOf(this) : (langDir == 1 ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR));

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        root.addView(main, new FrameLayout.LayoutParams(-1, -1));

        // large header: big title, round tonal action buttons
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPaddingRelative(ui.dp(24), ui.dp(28), ui.dp(16), ui.dp(12));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = ui.tv(getString(R.string.app_name), 40, ui.text, true);
        titles.addView(title);
        subtitle = ui.tv("", 15, ui.sub, false);
        titles.addView(subtitle);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        // connected pair at the top: each button is fully round on its OUTER side
        // (search: end side; menu: start side), flat where they meet.
        boolean rtl = L.rtl(this);
        final FrameLayout searchBtn = ui.iconButtonPair("search", rtl, new View.OnClickListener() {
            public void onClick(View v) { toggleSearch(); } });
        searchBtn.setContentDescription(getString(R.string.desc_search));
        head.addView(searchBtn, ui.lpmRel(ui.dp(52), ui.dp(52), 8, 0, 3, 0));
        final FrameLayout menu = ui.iconButtonPair("more_vert", !rtl, new View.OnClickListener() {
            public void onClick(View v) { showMenu(v); } });
        menu.setContentDescription(getString(R.string.desc_menu));
        head.addView(menu, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        main.addView(head);

        // search bar (hidden until the search button is pressed)
        searchBar = new LinearLayout(this);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBackground(ui.round(ui.cardHigh, 28));
        searchBar.setPaddingRelative(ui.dp(18), 0, ui.dp(6), 0);
        searchBar.setVisibility(View.GONE);
        searchField = new EditText(this);
        searchField.setHint(getString(R.string.search_hint));
        searchField.setHintTextColor(ui.sub);
        searchField.setTextColor(ui.text);
        searchField.setTextSize(17);
        searchField.setSingleLine(true);
        searchField.setBackground(null);
        searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchField.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) { }
            public void onTextChanged(CharSequence a, int b, int c, int d) { }
            public void afterTextChanged(Editable e) { query = e.toString(); refresh(false); }
        });
        searchBar.addView(searchField, new LinearLayout.LayoutParams(0, ui.dp(56), 1));
        FrameLayout sclose = ui.iconButton("close", 0x00000000, ui.sub, new View.OnClickListener() {
            public void onClick(View v) { toggleSearch(); } });
        searchBar.addView(sclose, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        main.addView(searchBar, ui.lpm(-1, -2, 16, 0, 16, 8));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(24));
        sv.addView(listBox, new ViewGroup.LayoutParams(-1, -2));
        // tablet: cap the content column and center it instead of stretching edge to edge
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(-1, 0, 1);
        if (L.tablet(this)) { svp.width = ui.dp(840); svp.gravity = Gravity.CENTER_HORIZONTAL; }
        main.addView(sv, svp);

        // floating bottom navigation bar: detached from the edges, rounded, with margin
        navBox = new LinearLayout(this);
        navBox.setOrientation(LinearLayout.HORIZONTAL);
        navBox.setGravity(Gravity.CENTER_VERTICAL);
        navBox.setBackground(ui.round(ui.cardHigh, 28));
        navBox.setElevation(ui.dp(3));
        navBox.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        LinearLayout.LayoutParams navp = ui.lpm(-1, ui.dp(76), 16, 0, 16, 16);
        if (L.tablet(this)) { navp.width = ui.dp(600); navp.gravity = Gravity.CENTER_HORIZONTAL; }
        main.addView(navBox, navp);

        setContentView(root); Ui.applyLangDir(this, root);
        // first run only: show the introduction; it can be reopened from Settings
        if (!IntroActivity.seen(this)) startActivity(new Intent(this, IntroActivity.class));
    }

    int shownTheme = -1;
    int shownLang = -1;
    @Override protected void attachBaseContext(android.content.Context b) { super.attachBaseContext(Ui.wrap(b)); }
    @Override protected void onStart() { super.onStart(); Lock.onStart(this); }
    @Override protected void onStop() { super.onStop(); Lock.onStop(this); }
    @Override public void startActivityForResult(Intent i, int r, Bundle o) { Lock.noteLaunch(this, i); super.startActivityForResult(i, r, o); }
    @Override protected void onResume() {
        super.onResume();
        int t = Store.themeMode(this);
        if (shownTheme != -1 && shownTheme != t) { shownTheme = t; recreate(); return; }
        shownTheme = t;
        int lg = Store.langMode(this);
        if (shownLang != -1 && shownLang != lg) { shownLang = lg; recreate(); return; }
        shownLang = lg;
        refresh(false);
    }

    void buildNav(boolean animate) {
        navBox.removeAllViews();
        String[] ic = {"description", "group_filled", "calendar_filled"};
        String[] icOff = {"description_outline", "group", "calendar_outline"};
        String[] lb = {getString(R.string.tab_type), getString(R.string.tab_people), getString(R.string.tab_expiry)};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            final boolean sel = i == tab;
            LinearLayout it = new LinearLayout(this);
            it.setOrientation(LinearLayout.VERTICAL);
            it.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout pill = new FrameLayout(this);
            GradientDrawable pg = ui.round(sel ? ui.secCont : 0x00000000, 16);
            pill.setBackground(pg);
            ImageView im = ui.icon(sel ? ic[i] : icOff[i], sel ? ui.onSecCont : ui.sub, 24);
            pill.addView(im, new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER));
            it.addView(pill, new LinearLayout.LayoutParams(ui.dp(68), ui.dp(34)));
            TextView t = ui.tv(lb[i], 12.5f, sel ? ui.text : ui.sub, sel);
            t.setGravity(Gravity.CENTER);
            // one line always; shrinks a little when a label is long so it never wraps
            t.setSingleLine(true);
            t.setAutoSizeTextTypeUniformWithConfiguration(10, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            t.setPadding(0, ui.dp(5), 0, 0);
            it.addView(t);
            it.setClickable(true);
            it.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (idx == tab) return;
                int dir = idx > tab ? 1 : -1;
                tab = idx;
                refresh(true);
                // higher tabs sit further toward the end side, so the slide origin follows the direction
                if (!L.rtl(MainActivity.this)) dir = -dir;
                listBox.setTranslationX(-dir * ui.dp(36));
                listBox.animate().translationX(0).setDuration(450).setInterpolator(ui.spring).start();
            } });
            navBox.addView(it, new LinearLayout.LayoutParams(0, -1, 1));
            if (sel && animate) {
                // indicator grows from the middle with a spring, icon pops
                pill.setScaleX(0.3f);
                pill.animate().scaleX(1f).setDuration(480).setInterpolator(ui.spring).start();
                im.setScaleX(0.6f); im.setScaleY(0.6f);
                im.animate().scaleX(1f).scaleY(1f).setDuration(480).setInterpolator(ui.spring).start();
            }
        }
        // separator, then the add-document action as a distinct filled item beside the tabs
        View sep = new View(this);
        sep.setBackgroundColor(ui.outline);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ui.dp(1), ui.dp(36));
        sp.gravity = Gravity.CENTER_VERTICAL;
        sp.setMargins(ui.dp(4), 0, ui.dp(4), 0);
        navBox.addView(sep, sp);
        LinearLayout add = new LinearLayout(this);
        add.setOrientation(LinearLayout.VERTICAL);
        add.setGravity(Gravity.CENTER);
        GradientDrawable ag = ui.round(ui.addCont, 20);
        add.setBackground(ag);
        add.addView(ui.icon("add", ui.onAddCont, 24));
        TextView at = ui.tv(getString(R.string.add), 12.5f, ui.onAddCont, true);
        at.setGravity(Gravity.CENTER);
        at.setPadding(0, ui.dp(2), 0, 0);
        add.addView(at);
        ui.morph(add, ag, 20, 14);
        add.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startAdd(); } });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, -1, 1);
        ap.setMargins(ui.dp(4), 0, ui.dp(4), 0);
        navBox.addView(add, ap);
    }

    void refresh(boolean animate) {
        docs = Store.load(this);
        buildNav(animate);
        listBox.removeAllViews();
        enterIndex = 0;
        subtitle.setText(docs.size() == 0 ? getString(R.string.no_documents) : L.docsCount(this, docs.size()));
        if (!query.trim().isEmpty()) { showResults(); return; }
        // attention card: documents that expired or expire within 30 days
        int soon = 0;
        for (Store.Doc d : docs) { Long l = d.daysLeft(); if (l != null && l <= 30) soon++; }
        if (soon > 0 && tab != 2) addAlert(soon);
        if (tab == 0) {
            Map<String, List<Store.Doc>> g = new LinkedHashMap<>();
            List<String> order = Store.allTypes(this, docs);
            for (String t : order) g.put(t, new ArrayList<Store.Doc>());
            for (Store.Doc d : docs) {
                List<Store.Doc> bucket = g.get(d.type);
                if (bucket == null) { bucket = new ArrayList<>(); g.put(d.type, bucket); }
                bucket.add(d);
            }
            for (String t : order) addGroup(Store.icon(this, t) + "  " + L.typeName(this, t), g.get(t));
        } else if (tab == 1) {
            TreeMap<String, List<Store.Doc>> g = new TreeMap<>();
            for (Store.Doc d : docs) {
                if (!g.containsKey(d.owner)) g.put(d.owner, new ArrayList<Store.Doc>());
                g.get(d.owner).add(d);
            }
            for (Map.Entry<String, List<Store.Doc>> e : g.entrySet()) addGroup("\uD83D\uDC64  " + e.getKey(), e.getValue());
        } else {
            List<Store.Doc> exp = new ArrayList<>();
            for (Store.Doc d : docs) if (d.daysLeft() != null) exp.add(d);
            Collections.sort(exp, new Comparator<Store.Doc>() {
                public int compare(Store.Doc a, Store.Doc b) { return a.expiry.compareTo(b.expiry); }
            });
            List<Store.Doc> a = new ArrayList<>(), b = new ArrayList<>(), c = new ArrayList<>(), e = new ArrayList<>();
            for (Store.Doc d : exp) {
                long n = d.daysLeft();
                if (n < 0) a.add(d); else if (n <= 30) b.add(d); else if (n <= 90) c.add(d); else e.add(d);
            }
            addGroup(getString(R.string.grp_expired), a);
            addGroup(getString(R.string.grp_30), b);
            addGroup(getString(R.string.grp_90), c);
            addGroup(getString(R.string.grp_later), e);
            if (exp.isEmpty()) listBox.addView(empty("hourglass_top", getString(R.string.empty_expiry_t), getString(R.string.empty_expiry_b)));
            return;
        }
        if (docs.isEmpty()) listBox.addView(empty("folder", getString(R.string.empty_docs_t), getString(R.string.empty_docs_b)));
    }

    static String norm(String x) {
        StringBuilder b = new StringBuilder();
        for (char ch : x.toLowerCase(Locale.ROOT).toCharArray()) {
            if ((ch >= '\u064B' && ch <= '\u0652') || ch == '\u0640') continue;
            if (ch == '\u0623' || ch == '\u0625' || ch == '\u0622' || ch == '\u0671') ch = '\u0627';
            else if (ch == '\u0649') ch = '\u064A';
            else if (ch == '\u0629') ch = '\u0647';
            b.append(ch);
        }
        return b.toString();
    }

    void showResults() {
        String[] words = norm(query.trim()).split("\\s+");
        List<Store.Doc> hit = new ArrayList<>();
        for (Store.Doc d : docs) {
            String all = norm(d.title + " " + d.owner + " " + d.type);
            boolean ok = true;
            for (String w : words) if (!all.contains(w)) { ok = false; break; }
            if (ok) hit.add(d);
        }
        if (hit.isEmpty()) listBox.addView(empty("search", getString(R.string.empty_search_t), getString(R.string.empty_search_b)));
        else addGroup(getString(R.string.search_results, hit.size()), hit);
    }

    void toggleSearch() {
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (searchBar.getVisibility() == View.VISIBLE) {
            searchBar.setVisibility(View.GONE);
            im.hideSoftInputFromWindow(searchField.getWindowToken(), 0);
            searchField.setText("");
            query = "";
            refresh(false);
        } else {
            searchBar.setVisibility(View.VISIBLE);
            searchField.requestFocus();
            im.showSoftInput(searchField, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    void addAlert(int n) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(16));
        GradientDrawable g = ui.round(ui.errCont, 28);
        c.setBackground(g);
        c.addView(ui.icon("event_busy", ui.onErrCont, 28));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPaddingRelative(0, 0, ui.dp(14), 0);
        col.addView(ui.tv(L.attention(this, n), 17, ui.onErrCont, true));
        col.addView(ui.tv(getString(R.string.alert_sub), 13, ui.onErrCont, false));
        c.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        ui.morph(c, g, 28, 14);
        c.setLayoutParams(ui.lpm(-1, -2, 0, 4, 0, 8));
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab = 2; refresh(true); } });
        listBox.addView(c);
        ui.enter(c, enterIndex++);
    }

    View empty(String icon, String s, String s2) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(ui.dp(24), ui.dp(64), ui.dp(24), ui.dp(24));
        FrameLayout f = new FrameLayout(this);
        f.setBackground(ui.round(ui.primaryCont, 44));
        f.addView(ui.icon(icon, ui.onPrimaryCont, 44), new FrameLayout.LayoutParams(ui.dp(44), ui.dp(44), Gravity.CENTER));
        l.addView(f, new LinearLayout.LayoutParams(ui.dp(120), ui.dp(120)));
        TextView t = ui.tv(s, 20, ui.text, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, ui.dp(24), 0, ui.dp(6));
        l.addView(t);
        TextView t2 = ui.tv(s2, 15, ui.sub, false);
        t2.setGravity(Gravity.CENTER);
        l.addView(t2);
        ui.enter(l, 0);
        return l;
    }

    void addGroup(String title, List<Store.Doc> l) {
        if (l.isEmpty()) return;
        Collections.sort(l, new Comparator<Store.Doc>() {
            public int compare(Store.Doc a, Store.Doc b) { return a.title.compareToIgnoreCase(b.title); }
        });
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(ui.dp(12), ui.dp(20), ui.dp(12), ui.dp(8));
        h.addView(ui.tv(title, 16, ui.primary, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView cnt = ui.tv(String.valueOf(l.size()), 13, ui.onPrimaryCont, true);
        cnt.setGravity(Gravity.CENTER);
        cnt.setBackground(ui.round(ui.primaryCont, 12));
        cnt.setPadding(ui.dp(10), ui.dp(2), ui.dp(10), ui.dp(2));
        h.addView(cnt);
        listBox.addView(h);
        if (!L.tablet(this)) {
            for (int i = 0; i < l.size(); i++) listBox.addView(card(l.get(i), i == 0, i == l.size() - 1, false));
            return;
        }
        // tablet: cards flow in a grid (2 columns portrait, 3 landscape) instead of one stretched column
        int cols = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 3 : 2;
        for (int i = 0; i < l.size(); i += cols) {
            LinearLayout rowL = new LinearLayout(this);
            rowL.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < cols; k++) {
                if (i + k < l.size()) {
                    View cd = card(l.get(i + k), false, false, true);
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1);
                    cp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
                    rowL.addView(cd, cp);
                } else {
                    View filler = new View(this);
                    rowL.addView(filler, new LinearLayout.LayoutParams(0, 1, 1));
                }
            }
            listBox.addView(rowL, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    View card(final Store.Doc d, boolean first, boolean last, boolean grid) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        GradientDrawable g = grid ? ui.round(ui.card, 16) : ui.seg(ui.card, first, last);
        c.setBackground(g);
        FrameLayout ic = new FrameLayout(this);
        ic.setBackground(ui.round(ui.tile(d.type), 18));
        TextView em = ui.tv(Store.icon(this, d.type), 24, ui.text, false);
        ic.addView(em, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        c.addView(ic, new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPaddingRelative(ui.dp(8), 0, ui.dp(14), 0);
        col.addView(ui.tv(d.title, 17, ui.text, true));
        col.addView(ui.tv(d.owner + "  ·  " + L.typeName(this, d.type) + (d.isPdf() ? "  ·  PDF" : ""), 13, ui.sub, false));
        Long left = d.daysLeft();
        if (left != null) {
            String s; int bgc, fgc;
            if (left < 0) { s = L.expiredAgo(this, -left); bgc = ui.errCont; fgc = ui.onErrCont; }
            else if (left == 0) { s = getString(R.string.chip_today); bgc = ui.errCont; fgc = ui.onErrCont; }
            else if (left <= 30) { s = L.expiresIn(this, left); bgc = ui.warnBg; fgc = ui.warnFg; }
            else { s = getString(R.string.chip_valid, d.expiry); bgc = ui.okBg; fgc = ui.okFg; }
            // chip_valid already carries the date; only the expired/expiring texts need it appended
            TextView chip = ui.tv(left > 30 ? s : s + "  ·  " + d.expiry, 12, fgc, true);
            chip.setBackground(ui.round(bgc, 10));
            chip.setPadding(ui.dp(10), ui.dp(3), ui.dp(10), ui.dp(3));
            col.addView(chip, ui.lpm(-2, -2, 0, 8, 0, 0));
        }
        c.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(ui.icon("arrow_forward", ui.sub, 20));
        // the arrow points toward the content's end: rotated 180 in RTL, straight in LTR
        if (L.rtl(this)) ((ImageView) c.getChildAt(2)).setRotation(180);
        if (!grid) c.setLayoutParams(ui.lpm(-1, -2, 0, first ? 0 : 2, 0, 0));
        ui.morph(c, g, grid ? 16 : 6, grid ? 22 : 28);
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            Intent i = new Intent(MainActivity.this, ViewerActivity.class);
            i.putExtra("id", d.id);
            startActivity(i);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } });
        c.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) {
            editDoc(d);
            return true;
        } });
        ui.enter(c, enterIndex++);
        return c;
    }

    static final int REQ_REPLACE = 7;
    Store.Doc pendingNew;
    void dropPending() { if (pendingNew != null) { Store.deleteFile(this, pendingNew); pendingNew = null; } }

    void editDoc(final Store.Doc d) {
        DocForm.show(this, ui, docs, d, false, new DocForm.Done() {
            public void onSave() {
                String old = null;
                if (pendingNew != null) {
                    old = d.file;
                    d.file = pendingNew.file; d.mime = pendingNew.mime;
                    pendingNew = null;
                }
                // the replaced file is deleted only once the new one is recorded in the index
                if (save() && old != null) new File(Store.dir(MainActivity.this), old).delete();
                refresh(false);
            }
            public void onCancel() { dropPending(); refresh(false); }
            public void onDelete() { dropPending(); docs.remove(d); Store.deleteFile(MainActivity.this, d); save(); refresh(false); }
        }, new DocForm.Replace() { public void pick() {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "application/pdf"});
            startActivityForResult(i, REQ_REPLACE);
        } });
    }

    void gotReplacement(final Uri u) {
        toast(getString(R.string.copying_file));
        new Thread(new Runnable() { public void run() {
            Store.Doc n = null;
            try { n = Store.importUri(MainActivity.this, u); } catch (Exception e) { }
            final Store.Doc nf = n;
            runOnUiThread(new Runnable() { public void run() {
                if (nf == null) { toast(getString(R.string.bad_file)); return; }
                dropPending();
                pendingNew = nf;
                if (DocForm.replaceNote != null) {
                    DocForm.replaceNote.setText(getString(R.string.replace_note));
                    DocForm.replaceNote.setVisibility(View.VISIBLE);
                }
            } });
        } }).start();
    }

    boolean save() {
        try { Store.save(this, docs); return true; }
        catch (Exception e) { toast(getString(R.string.save_fail, e.getMessage())); return false; }
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    // ---------- menu ----------
    String verText() {
        try {
            android.content.pm.PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0);
            return p.versionName + " (" + p.versionCode + ")";
        } catch (Exception e) { return ""; }
    }

    void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add(0, 1, 0, getString(R.string.menu_export));
        pm.getMenu().add(0, 2, 1, getString(R.string.menu_import));
        pm.getMenu().add(0, 4, 2, getString(R.string.menu_settings));
        pm.getMenu().add(0, 3, 3, getString(R.string.menu_about));
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(MenuItem m) {
                if (m.getItemId() == 1) startExport();
                else if (m.getItemId() == 2) startImport();
                else if (m.getItemId() == 4) startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                else new AlertDialog.Builder(MainActivity.this).setTitle(getString(R.string.app_name))
                        .setMessage(getString(R.string.about_msg, verText()))
                        .setPositiveButton(getString(R.string.ok), null).show();
                return true;
            }
        });
        pm.show();
    }

    void askPassword(final boolean confirm, final String title, final PwCb cb) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        l.setLayoutDirection(Ui.dirOf(this));
        final EditText p1 = new EditText(this), p2 = new EditText(this);
        p1.setHint(getString(R.string.password)); p2.setHint(getString(R.string.password_again));
        p1.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        p2.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        l.addView(p1);
        if (confirm) l.addView(p2);
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle(title).setView(l)
                .setPositiveButton(getString(R.string.cont), null).setNegativeButton(getString(R.string.cancel), null).create();
        dlg.show();
        ui.styleDialog(dlg);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String a = p1.getText().toString();
            if (confirm) {
                if (a.length() < 6) { toast(getString(R.string.pw_short)); return; }
                if (!a.equals(p2.getText().toString())) { toast(getString(R.string.pw_mismatch)); return; }
            } else if (a.isEmpty()) { return; }
            dlg.dismiss();
            cb.ok(a.toCharArray());
        } });
    }

    interface PwCb { void ok(char[] pw); }

    // ---------- add ----------
    void startAdd() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "application/pdf"});
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_ADD);
    }

    void startExport() {
        if (docs.isEmpty()) { toast(getString(R.string.no_docs_export)); return; }
        if (Lock.enabled(this)) {
            if (Lock.sessionPw != null) { launchExport(Lock.sessionPw.clone()); return; }
            askPassword(false, getString(R.string.app_pw_title), new PwCb() { public void ok(char[] pw) {
                if (!Lock.check(MainActivity.this, pw)) { toast(getString(R.string.pw_wrong)); return; }
                Lock.sessionPw = pw.clone();
                launchExport(pw);
            } });
            return;
        }
        askPassword(true, getString(R.string.export_pw_title), new PwCb() { public void ok(char[] pw) { launchExport(pw); } });
    }

    void launchExport(char[] pw) {
        {
            exportPw = pw;
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/octet-stream");
            i.putExtra(Intent.EXTRA_TITLE, "khazna-" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + ".wthq");
            startActivityForResult(i, REQ_EXPORT);
        }
    }

    void startImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_IMPORT);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_REPLACE) { if (res == RESULT_OK && data != null && data.getData() != null) gotReplacement(data.getData()); return; }
        if (res != RESULT_OK || data == null) { if (req == REQ_EXPORT) wipePw(); return; }
        if (req == REQ_ADD) {
            final List<Uri> uris = new ArrayList<>();
            ClipData cd = data.getClipData();
            if (cd != null) for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
            else if (data.getData() != null) uris.add(data.getData());
            final AlertDialog wait = waitDialog(getString(R.string.copying_files));
            new Thread(new Runnable() { public void run() {
                final List<Store.Doc> got = new ArrayList<>();
                int bad = 0;
                for (Uri u : uris) {
                    try { got.add(Store.importUri(MainActivity.this, u)); } catch (Exception e) { bad++; }
                }
                final int badF = bad;
                runOnUiThread(new Runnable() { public void run() {
                    wait.dismiss();
                    if (badF > 0) toast(L.badFiles(MainActivity.this, badF));
                    pending.addAll(got);
                    nextForm();
                } });
            } }).start();
        } else if (req == REQ_EXPORT) {
            doExport(data.getData());
        } else if (req == REQ_IMPORT) {
            importUri = data.getData();
            askPassword(false, getString(R.string.import_pw_title), new PwCb() { public void ok(char[] pw) { doImport(importUri, pw); } });
        }
    }

    void wipePw() { if (exportPw != null) Arrays.fill(exportPw, ' '); exportPw = null; }

    AlertDialog waitDialog(String msg) {
        AlertDialog d = new AlertDialog.Builder(this).setMessage(msg).setCancelable(false).create();
        d.show();
        ui.styleDialog(d);
        return d;
    }

    void nextForm() {
        if (pending.isEmpty()) { refresh(false); return; }
        final Store.Doc d = pending.removeFirst();
        DocForm.show(this, ui, docs, d, true, new DocForm.Done() {
            public void onSave() { docs.add(d); save(); nextForm(); }
            public void onCancel() { Store.deleteFile(MainActivity.this, d); nextForm(); }
            public void onDelete() { }
        });
    }

    // ---------- export / import ----------
    void doExport(final Uri uri) {
        final char[] pw = exportPw;
        exportPw = null;
        final List<Store.Doc> snapshot = new ArrayList<>(docs);
        final AlertDialog wait = waitDialog(getString(R.string.exporting));
        new Thread(new Runnable() { public void run() {
            String err = null;
            try {
                OutputStream os = getContentResolver().openOutputStream(uri, "wt");
                if (os == null) throw new IOException("cannot open");
                ZipOutputStream z = new ZipOutputStream(Backup.encrypt(os, pw));
                z.setLevel(1);
                z.putNextEntry(new ZipEntry("index.json"));
                z.write(Store.toIndexBytes(snapshot));
                z.closeEntry();
                for (Store.Doc d : snapshot) {
                    File f = Store.fileOf(MainActivity.this, d);
                    if (!f.exists()) continue;
                    z.putNextEntry(new ZipEntry("f/" + d.file));
                    InputStream in = new FileInputStream(f);
                    try {
                        byte[] t = new byte[65536]; int n;
                        // to -1: a short read must not put a truncated document into the backup
                        while ((n = in.read(t)) != -1) z.write(t, 0, n);
                    } finally { in.close(); }
                    z.closeEntry();
                }
                z.close();
            } catch (Exception e) { err = e.getMessage(); }
            Arrays.fill(pw, ' ');
            final String errF = err;
            runOnUiThread(new Runnable() { public void run() {
                wait.dismiss();
                toast(errF == null ? L.exported(MainActivity.this, snapshot.size()) : getString(R.string.export_fail, errF));
            } });
        } }).start();
    }

    void doImport(final Uri uri, final char[] pw) {
        final AlertDialog wait = waitDialog(getString(R.string.importing));
        new Thread(new Runnable() { public void run() {
            String msg;
            List<File> written = new ArrayList<>();
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                ZipInputStream z = new ZipInputStream(Backup.decrypt(in, pw));
                List<Store.Doc> cur = Store.load(MainActivity.this);
                Set<String> ids = new HashSet<>();
                for (Store.Doc d : cur) ids.add(d.id);
                List<Store.Doc> incoming = null;
                int added = 0, skipped = 0;
                ZipEntry e;
                while ((e = z.getNextEntry()) != null) {
                    String n = e.getName();
                    if (n.equals("index.json")) {
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        byte[] t = new byte[8192]; int k;
                        while ((k = z.read(t)) != -1) bo.write(t, 0, k);
                        JSONArray a = new JSONArray(bo.toString("UTF-8"));
                        incoming = new ArrayList<>();
                        for (int i = 0; i < a.length(); i++) incoming.add(Store.Doc.fromJson(a.getJSONObject(i)));
                    } else if (n.startsWith("f/") && incoming != null) {
                        String fn = n.substring(2);
                        if (!fn.equals(new File(fn).getName())) continue;
                        Store.Doc m = null;
                        for (Store.Doc d : incoming) if (d.file.equals(fn)) m = d;
                        if (m == null) continue;
                        if (ids.contains(m.id)) { skipped++; continue; }
                        File out = new File(Store.dir(MainActivity.this), fn);
                        written.add(out);
                        FileOutputStream o = new FileOutputStream(out);
                        try {
                            byte[] t = new byte[65536]; int k;
                            while ((k = z.read(t)) != -1) o.write(t, 0, k);
                            o.getFD().sync();
                        } finally { o.close(); }
                        ids.add(m.id);
                        cur.add(m);
                        added++;
                    }
                }
                if (incoming == null) throw new IOException("no index");
                Store.save(MainActivity.this, cur);
                msg = L.imported(MainActivity.this, added, skipped);
            } catch (Backup.BadPassword bp) {
                for (File f : written) f.delete();
                msg = getString(R.string.import_bad_pw);
            } catch (Exception ex) {
                for (File f : written) f.delete();
                msg = getString(R.string.import_bad_file);
            }
            Arrays.fill(pw, ' ');
            final String m2 = msg;
            runOnUiThread(new Runnable() { public void run() { wait.dismiss(); toast(m2); refresh(false); } });
        } }).start();
    }
}
