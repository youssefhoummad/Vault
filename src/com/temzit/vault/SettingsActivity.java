package com.temzit.vault;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;

public class SettingsActivity extends Activity {
    Ui ui;
    LinearLayout box;

    @Override protected void attachBaseContext(Context b) { super.attachBaseContext(Ui.wrap(b)); }

    @Override protected void onStart() { super.onStart(); Lock.onStart(this); }
    @Override protected void onStop() { super.onStop(); Lock.onStop(this); }
    @Override public void startActivityForResult(Intent i, int r, Bundle o) { Lock.noteLaunch(this, i); super.startActivityForResult(i, r, o); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.lockPhoneOrientation(this);
        ui = new Ui(this);
        getWindow().setStatusBarColor(ui.bg);
        getWindow().setNavigationBarColor(ui.bg);
        int fl = getWindow().getDecorView().getSystemUiVisibility();
        if (!ui.night) fl |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10;
        getWindow().getDecorView().setSystemUiVisibility(fl);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(ui.bg);
        sv.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(40));
        // tablet: a centered readable column instead of a stretched full-width list
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, -2);
        if (L.tablet(this)) { bp.width = ui.dp(640); bp.gravity = Gravity.CENTER_HORIZONTAL; }
        sv.addView(box, bp);
        setContentView(sv); Ui.applyLangDir(this, sv);
        build();
    }

    void build() {
        box.removeAllViews();
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.FrameLayout back = ui.iconButton("arrow_forward", ui.secCont, ui.onSecCont, new View.OnClickListener() {
            public void onClick(View v) { finish(); } });
        top.addView(back, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        TextView t = ui.tv(getString(R.string.settings), 32, ui.text, true);
        t.setPaddingRelative(ui.dp(16), 0, 0, 0);
        top.addView(t);
        box.addView(top, ui.lpm(-1, -2, 0, 12, 0, 8));

        // theme: connected button group, the selected button is fully round
        box.addView(header(getString(R.string.appearance)));
        final int cur = Store.themeMode(this);
        String[] names = {getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark)};
        String[] icons = {"\uD83D\uDCF1", "☀️", "\uD83C\uDF19"};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            final boolean sel = i == cur;
            TextView c = ui.tv(icons[i] + "  " + names[i], 15, sel ? ui.onPrimary : ui.onSecCont, true);
            c.setGravity(Gravity.CENTER);
            c.setMinHeight(ui.dp(56));
            c.setPadding(ui.dp(6), ui.dp(12), ui.dp(6), ui.dp(12));
            android.graphics.drawable.GradientDrawable g = ui.round(sel ? ui.primary : ui.secCont, sel ? 28 : 10);
            c.setBackground(g);
            ui.morph(c, g, sel ? 28 : 10, 12);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (mode == Store.themeMode(SettingsActivity.this)) return;
                Store.sp(SettingsActivity.this).edit().putInt("theme", mode).apply();
                recreate();
            } });
            LinearLayout.LayoutParams lp = ui.lpm(0, -2, i == 0 ? 0 : 2, 0, i == 2 ? 0 : 2, 0);
            lp.weight = 1;
            row.addView(c, lp);
        }
        box.addView(row);
        ui.enter(row, 0);

        // language: same connected group; switching recreates into the new locale
        box.addView(header(getString(R.string.language)));
        final int curLang = Store.langMode(this);
        String[] lnames = {getString(R.string.lang_system), getString(R.string.lang_ar), getString(R.string.lang_en)};
        LinearLayout lrow = new LinearLayout(this);
        lrow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            final boolean sel = i == curLang;
            TextView c = ui.tv(lnames[i], 15, sel ? ui.onPrimary : ui.onSecCont, true);
            c.setGravity(Gravity.CENTER);
            c.setMinHeight(ui.dp(56));
            c.setPadding(ui.dp(6), ui.dp(12), ui.dp(6), ui.dp(12));
            android.graphics.drawable.GradientDrawable g = ui.round(sel ? ui.primary : ui.secCont, sel ? 28 : 10);
            c.setBackground(g);
            ui.morph(c, g, sel ? 28 : 10, 12);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (mode == Store.langMode(SettingsActivity.this)) return;
                Store.sp(SettingsActivity.this).edit().putInt("lang", mode).apply();
                recreate();
            } });
            LinearLayout.LayoutParams lp = ui.lpm(0, -2, i == 0 ? 0 : 2, 0, i == 2 ? 0 : 2, 0);
            lp.weight = 1;
            lrow.addView(c, lp);
        }
        box.addView(lrow);
        ui.enter(lrow, 0);

        // app lock
        box.addView(header(getString(R.string.lock_section)));
        final boolean lockOn = Lock.enabled(this);
        LinearLayout lk = new LinearLayout(this);
        lk.setOrientation(LinearLayout.VERTICAL);
        lk.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(18));
        lk.setBackground(ui.round(ui.card, 28));
        lk.addView(ui.tv(getString(lockOn ? R.string.lock_on : R.string.lock_off), 17, ui.text, true));
        TextView lkd = ui.tv(getString(lockOn ? R.string.lock_on_desc : R.string.lock_off_desc), 13, ui.sub, false);
        lkd.setPadding(0, ui.dp(4), 0, ui.dp(12));
        lk.addView(lkd);
        if (!lockOn) {
            lk.addView(ui.button(getString(R.string.lock_enable), true, new View.OnClickListener() { public void onClick(View v) { pwDialog(0); } }));
        } else {
            if (Lock.bioAvailable(this)) {
                final Switch sw = new Switch(this);
                sw.setText(getString(R.string.bio_switch));
                sw.setTextSize(16);
                sw.setTextColor(ui.text);
                sw.setChecked(Lock.bioOn(this));
                sw.setPadding(0, ui.dp(4), 0, ui.dp(12));
                sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean on) {
                    if (on && !Lock.bioOn(SettingsActivity.this)) testBio(sw); else if (!on) Lock.setBio(SettingsActivity.this, false);
                } });
                lk.addView(sw);
            }
            lk.addView(ui.button(getString(R.string.lock_change), true, new View.OnClickListener() { public void onClick(View v) { pwDialog(1); } }));
            lk.addView(ui.button(getString(R.string.lock_disable), false, new View.OnClickListener() { public void onClick(View v) { pwDialog(2); } }), ui.lpm(-1, -2, 0, 10, 0, 0));
        }
        box.addView(lk);

        // types: one segmented container
        box.addView(header(getString(R.string.types_section)));
        final List<Store.Doc> docs = Store.load(this);
        final List<String> custom = Store.customTypes(this);
        List<String> all = Store.allTypes(this, docs);
        for (int idx = 0; idx < all.size(); idx++) {
            final String ty = all.get(idx);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
            android.graphics.drawable.GradientDrawable g = ui.seg(ui.card, idx == 0, idx == all.size() - 1);
            r.setBackground(g);
            TextView ic = ui.tv(Store.icon(this, ty), 24, ui.text, false);
            ic.setGravity(Gravity.CENTER);
            ic.setBackground(ui.round(ui.tile(ty), 16));
            r.addView(ic, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            TextView nm = ui.tv(L.typeName(this, ty), 16, ui.text, true);
            nm.setPaddingRelative(ui.dp(14), 0, ui.dp(8), 0);
            r.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
            int used = 0;
            for (Store.Doc d : docs) if (d.type.equals(ty)) used++;
            if (used > 0) {
                TextView cnt = ui.tv(String.valueOf(used), 13, ui.onPrimaryCont, true);
                cnt.setBackground(ui.round(ui.primaryCont, 12));
                cnt.setPadding(ui.dp(10), ui.dp(2), ui.dp(10), ui.dp(2));
                r.addView(cnt);
            }
            if (custom.contains(ty)) {
                android.widget.ImageView del = ui.icon("delete", ui.danger, 24);
                del.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
                final int usedF = used;
                del.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    if (usedF > 0) { Toast.makeText(SettingsActivity.this, getString(R.string.type_in_use), Toast.LENGTH_LONG).show(); return; }
                    Store.removeCustomType(SettingsActivity.this, ty);
                    build();
                } });
                LinearLayout.LayoutParams dl = ui.lpmRel(ui.dp(32), ui.dp(32), 12, 0, 0, 0);
                dl.width = ui.dp(32); dl.height = ui.dp(32);
                r.addView(del, dl);
            }
            ui.morph(r, g, 6, 28);
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { typeDialog(ty); } });
            box.addView(r, ui.lpm(-1, -2, 0, idx == 0 ? 0 : 2, 0, 0));
            ui.enter(r, idx + 1);
        }
        TextView add = ui.button(getString(R.string.add_type), true, new View.OnClickListener() { public void onClick(View v) { typeDialog(null); } });
        box.addView(add, ui.lpm(-1, -2, 0, 20, 0, 0));
        box.addView(ui.tv(getString(R.string.type_hint), 13, ui.sub, false), ui.lpmRel(-2, -2, 8, 10, 0, 0));

        // replay the first-run introduction
        box.addView(header(getString(R.string.about_section)));
        box.addView(ui.button(getString(R.string.tour), false, new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(SettingsActivity.this, IntroActivity.class));
        } }));
    }

    TextView header(String s) {
        TextView t = ui.tv(s, 16, ui.primary, true);
        t.setPadding(ui.dp(8), ui.dp(28), 0, ui.dp(10));
        return t;
    }

    void paint(View[] sw, int sel) {
        for (int i = 0; i < sw.length; i++) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(ui.swatch(i));
            if (i == sel) g.setStroke(ui.dp(3), ui.primary); else g.setStroke(ui.dp(1), ui.outline);
            sw[i].setBackground(g);
        }
    }

    void typeDialog(final String existing) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
        final EditText name = new EditText(this);
        name.setHint(getString(R.string.type_name_hint));
        name.setSingleLine(true);
        if (existing != null) { name.setText(existing); name.setEnabled(false); }
        final EditText emoji = new EditText(this);
        emoji.setHint(getString(R.string.emoji_hint));
        emoji.setSingleLine(true);
        emoji.setTextSize(24);
        if (existing != null) emoji.setText(Store.icon(this, existing));
        l.addView(name);
        l.addView(emoji);
        TextView cl = ui.tv(getString(R.string.bg_color), 14, ui.sub, true);
        cl.setPadding(0, ui.dp(16), 0, ui.dp(8));
        l.addView(cl);
        final int[] sel = {existing == null ? -1 : Store.colorIdx(this, existing)};
        final View[] sw = new View[20];
        for (int r = 0; r < 4; r++) {
            LinearLayout rowL = new LinearLayout(this);
            for (int k = 0; k < 5; k++) {
                final int idx = r * 5 + k;
                View v = new View(this);
                sw[idx] = v;
                v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { sel[0] = idx; paint(sw, sel[0]); } });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(44), 1);
                lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
                rowL.addView(v, lp);
            }
            l.addView(rowL);
        }
        paint(sw, sel[0]);
        TextView reset = ui.tv(getString(R.string.default_color), 14, ui.primary, true);
        reset.setPadding(0, ui.dp(10), 0, ui.dp(6));
        reset.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { sel[0] = -1; paint(sw, -1); } });
        l.addView(reset);
        ScrollView dsv = new ScrollView(this);
        dsv.addView(l);
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle(getString(existing == null ? R.string.new_type_title : R.string.edit_type_title))
                .setView(dsv).setPositiveButton(getString(R.string.save), null).setNegativeButton(getString(R.string.cancel), null).create();
        dlg.show();
        ui.styleDialog(dlg);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String n = name.getText().toString().trim();
            String e = emoji.getText().toString().trim();
            if (n.isEmpty()) { Toast.makeText(SettingsActivity.this, getString(R.string.enter_type), Toast.LENGTH_SHORT).show(); return; }
            if (e.isEmpty() || e.length() > 12) { Toast.makeText(SettingsActivity.this, getString(R.string.enter_emoji), Toast.LENGTH_SHORT).show(); return; }
            if (existing == null) { Store.addCustomType(SettingsActivity.this, n, e); Store.setColor(SettingsActivity.this, n, sel[0]); }
            else { Store.setEmoji(SettingsActivity.this, existing, e); Store.setColor(SettingsActivity.this, existing, sel[0]); }
            dlg.dismiss();
            build();
        } });
    }

    void testBio(final Switch sw) {
        try {
            android.hardware.biometrics.BiometricPrompt.Builder b = new android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle(getString(R.string.bio_confirm))
                .setNegativeButton(getString(R.string.cancel), getMainExecutor(), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { sw.setChecked(false); } });
            if (android.os.Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG);
            b.build().authenticate(new android.os.CancellationSignal(), getMainExecutor(), new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) { Lock.setBio(SettingsActivity.this, true); }
                @Override public void onAuthenticationError(int c, CharSequence m) { sw.setChecked(false); }
            });
        } catch (Throwable t) { sw.setChecked(false); Toast.makeText(this, getString(R.string.bio_unavailable), Toast.LENGTH_LONG).show(); }
    }

    /** mode 0 = set new password, 1 = change, 2 = disable. */
    void pwDialog(final int mode) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
        final EditText cur = new EditText(this), p1 = new EditText(this), p2 = new EditText(this);
        cur.setHint(getString(R.string.current_pw)); p1.setHint(getString(R.string.new_pw)); p2.setHint(getString(R.string.password_again));
        for (EditText e : new EditText[]{cur, p1, p2}) e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (mode != 0) l.addView(cur);
        if (mode != 2) { l.addView(p1); l.addView(p2); }
        if (mode == 0) {
            TextView w = ui.tv(getString(R.string.pw_warning), 13, ui.danger, false);
            w.setPadding(0, ui.dp(10), 0, 0);
            l.addView(w);
        }
        String title = getString(mode == 0 ? R.string.enable_lock : mode == 1 ? R.string.lock_change : R.string.lock_disable);
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle(title).setView(l)
                .setPositiveButton(getString(R.string.confirm), null).setNegativeButton(getString(R.string.cancel), null).create();
        dlg.show();
        ui.styleDialog(dlg);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (mode != 0) {
                if (Lock.waitLeft(SettingsActivity.this) > 0) { Toast.makeText(SettingsActivity.this, getString(R.string.wait_retry), Toast.LENGTH_SHORT).show(); return; }
                if (!Lock.check(SettingsActivity.this, cur.getText().toString().toCharArray())) {
                    Lock.fail(SettingsActivity.this);
                    Toast.makeText(SettingsActivity.this, getString(R.string.current_pw_wrong), Toast.LENGTH_SHORT).show(); return; }
                Lock.success(SettingsActivity.this);
            }
            if (mode == 2) { Lock.disable(SettingsActivity.this); dlg.dismiss(); build(); return; }
            String a = p1.getText().toString();
            if (a.length() < 6) { Toast.makeText(SettingsActivity.this, getString(R.string.pw_short), Toast.LENGTH_SHORT).show(); return; }
            if (!a.equals(p2.getText().toString())) { Toast.makeText(SettingsActivity.this, getString(R.string.pw_mismatch), Toast.LENGTH_SHORT).show(); return; }
            Lock.setPassword(SettingsActivity.this, a.toCharArray());
            Lock.unlocked = true;
            dlg.dismiss();
            Toast.makeText(SettingsActivity.this, getString(mode == 0 ? R.string.lock_enabled : R.string.pw_changed), Toast.LENGTH_SHORT).show();
            build();
        } });
    }
}
