package com.temzit.vault;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** First-run introduction: a few short steps explaining what the app does.
 *  Shown once on first launch; can be reopened any time from Settings. */
public class IntroActivity extends Activity {
    Ui ui;
    int step = 0;
    FrameLayout iconBox;
    TextView titleTv, bodyTv, nextBtn, dots;
    LinearLayout skipBtn;

    static final String[] ICONS = {"\uD83D\uDCC4", "\uD83D\uDDC2️", "⏳", "\uD83D\uDD12"};
    static final int[] TITLES = {R.string.intro_t1, R.string.intro_t2, R.string.intro_t3, R.string.intro_t4};
    static final int[] BODIES = {R.string.intro_b1, R.string.intro_b2, R.string.intro_b3, R.string.intro_b4};

    static boolean seen(Context c) { return Store.sp(c).getBoolean("intro_seen", false); }
    static void markSeen(Context c) { Store.sp(c).edit().putBoolean("intro_seen", true).apply(); }

    @Override protected void attachBaseContext(Context b) { super.attachBaseContext(Ui.wrap(b)); }
    @Override protected void onStart() { super.onStart(); Lock.onStart(this); }
    @Override protected void onStop() { super.onStop(); Lock.onStop(this); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.lockPhoneOrientation(this);
        ui = new Ui(this);
        getWindow().setStatusBarColor(ui.bg);
        getWindow().setNavigationBarColor(ui.bg);
        int fl = getWindow().getDecorView().getSystemUiVisibility();
        if (!ui.night) fl |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10 /* light nav bar */;
        getWindow().getDecorView().setSystemUiVisibility(fl);

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setBackgroundColor(ui.bg);
        main.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
        // tablet: keep the content a comfortable centered column in both orientations
        if (L.tablet(this)) main.setGravity(Gravity.CENTER_HORIZONTAL);
        setContentView(main); Ui.applyLangDir(this, main);

        // top row: skip on the inner side
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), 0);
        skipBtn = new LinearLayout(this);
        TextView skipTv = ui.tv(getString(R.string.skip), 15, ui.sub, true);
        skipTv.setGravity(Gravity.CENTER);
        skipBtn.addView(skipTv, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(44)));
        skipBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { close(); } });
        top.addView(skipBtn, new LinearLayout.LayoutParams(0, -2, 1));
        main.addView(top, contentLp());

        // center: icon in a tonal circle, title, body
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        center.setPadding(ui.dp(32), 0, ui.dp(32), 0);
        iconBox = new FrameLayout(this);
        iconBox.setBackground(ui.round(ui.secCont, 56));
        center.addView(iconBox, new LinearLayout.LayoutParams(ui.dp(112), ui.dp(112)));
        titleTv = ui.tv("", 26, ui.text, true);
        titleTv.setGravity(Gravity.CENTER);
        titleTv.setPadding(0, ui.dp(28), 0, ui.dp(10));
        center.addView(titleTv);
        bodyTv = ui.tv("", 15.5f, ui.sub, false);
        bodyTv.setGravity(Gravity.CENTER);
        bodyTv.setLineSpacing(0, 1.25f);
        center.addView(bodyTv);
        LinearLayout.LayoutParams clp = contentLp();
        clp.height = 0;
        clp.weight = 1;
        main.addView(center, clp);

        // bottom: dots + next button
        dots = ui.tv("", 15, ui.primary, true);
        dots.setGravity(Gravity.CENTER);
        main.addView(dots, contentLp());
        LinearLayout.LayoutParams nb = ui.lpm(-1, -2, 24, 16, 24, 28);
        if (L.tablet(this)) nb.width = ui.dp(560);
        nextBtn = ui.button("", true, new View.OnClickListener() { public void onClick(View v) { next(); } });
        main.addView(nextBtn, nb);

        showStep(false);
    }

    /** Content width: full on phones, a capped centered column on tablets. */
    LinearLayout.LayoutParams contentLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        if (L.tablet(this)) p.width = ui.dp(560);
        return p;
    }

    void showStep(boolean animate) {
        TextView em = ui.tv(ICONS[step], 44, ui.text, false);
        em.setGravity(Gravity.CENTER);
        iconBox.removeAllViews();
        iconBox.addView(em, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        titleTv.setText(TITLES[step]);
        bodyTv.setText(BODIES[step]);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < TITLES.length; i++) s.append(i == step ? "●" : "○").append(' ');
        dots.setText(s.toString().trim());
        dots.setTextDirection(View.TEXT_DIRECTION_LTR);
        nextBtn.setText(getString(step == TITLES.length - 1 ? R.string.get_started : R.string.next));
        skipBtn.setVisibility(step == TITLES.length - 1 ? View.INVISIBLE : View.VISIBLE);
        if (animate) ui.enter(iconBox, 0);
    }

    void next() {
        if (step < TITLES.length - 1) { step++; showStep(true); return; }
        close();
    }

    void close() {
        markSeen(this);
        finish();
    }

    @Override public void onBackPressed() { close(); }
}
