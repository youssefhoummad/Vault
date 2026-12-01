package com.temzit.vault;

import android.app.Activity;
import android.content.Context;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.*;

public class LockActivity extends Activity {
    Ui ui;
    EditText pw;
    TextView msg;
    TextView openBtn;
    Handler h = new Handler();
    CancellationSignal cs;
    boolean done = false;

    @Override protected void attachBaseContext(Context b) { super.attachBaseContext(Ui.wrap(b)); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Ui.lockPhoneOrientation(this);
        ui = new Ui(this);
        getWindow().setStatusBarColor(ui.bg);
        getWindow().setNavigationBarColor(ui.bg);
        int fl = getWindow().getDecorView().getSystemUiVisibility();
        if (!ui.night) fl |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10;
        getWindow().getDecorView().setSystemUiVisibility(fl);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(ui.bg);
        sv.setFillViewport(true);
        sv.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(ui.dp(28), ui.dp(40), ui.dp(28), ui.dp(40));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, -1);
        if (L.tablet(this)) bp.width = ui.dp(440);
        sv.addView(box, bp);
        setContentView(sv); Ui.applyLangDir(this, sv);

        TextView lock = ui.tv("🔒", 44, ui.text, false);
        lock.setGravity(Gravity.CENTER);
        lock.setBackground(ui.round(ui.primaryCont, 48));
        box.addView(lock, ui.lpm(ui.dp(96), ui.dp(96), 0, 0, 0, 20));
        TextView t = ui.tv(getString(R.string.app_name), 34, ui.text, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t, ui.lpm(-1, -2, 0, 0, 0, 4));
        TextView s = ui.tv(getString(R.string.locked_msg), 15, ui.sub, false);
        s.setGravity(Gravity.CENTER);
        box.addView(s, ui.lpm(-1, -2, 0, 0, 0, 24));

        pw = new EditText(this);
        pw.setHint(getString(R.string.password));
        pw.setSingleLine(true);
        pw.setTextSize(18);
        pw.setTextColor(ui.text);
        pw.setHintTextColor(ui.sub);
        pw.setGravity(Gravity.CENTER);
        pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pw.setImeOptions(EditorInfo.IME_ACTION_DONE);
        pw.setBackground(ui.round(ui.cardHigh, 28));
        pw.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(16));
        pw.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int a, android.view.KeyEvent e) { tryPassword(); return true; } });
        box.addView(pw, ui.lpm(-1, -2, 0, 0, 0, 8));

        msg = ui.tv("", 14, ui.danger, true);
        msg.setGravity(Gravity.CENTER);
        box.addView(msg, ui.lpm(-1, -2, 0, 4, 0, 12));

        openBtn = ui.button(getString(R.string.unlock), true, new View.OnClickListener() { public void onClick(View v) { tryPassword(); } });
        box.addView(openBtn, ui.lpm(-1, -2, 0, 4, 0, 0));
        if (Lock.bioOn(this) && Lock.bioAvailable(this)) {
            TextView bio = ui.button(getString(R.string.use_bio), false, new View.OnClickListener() { public void onClick(View v) { askBio(); } });
            box.addView(bio, ui.lpm(-1, -2, 0, 12, 0, 0));
        }
        tick();
    }

    @Override protected void onStart() {
        super.onStart();
        Lock.onStart(this);
    }
    @Override protected void onResume() {
        super.onResume();
        if (Lock.bioOn(this) && Lock.bioAvailable(this) && !done && Lock.waitLeft(this) == 0) {
            h.postDelayed(new Runnable() { public void run() { if (!done && !isFinishing()) askBio(); } }, 350);
        }
    }
    @Override protected void onStop() {
        super.onStop();
        Lock.onStop(this);
        if (cs != null) { cs.cancel(); cs = null; }
    }
    @Override protected void onDestroy() { super.onDestroy(); Lock.showing = false; h.removeCallbacksAndMessages(null); }

    @Override public void onBackPressed() { finishAffinity(); }

    void unlock() {
        if (done) return;
        done = true;
        Lock.success(this);
        Lock.showing = false;
        finish();
    }

    boolean waiting = false;
    void tick() {
        long w = Lock.waitLeft(this);
        if (w > 0) {
            waiting = true;
            long sec = (w + 999) / 1000;
            msg.setText(getString(R.string.too_many, sec));
            openBtn.setEnabled(false);
            openBtn.setAlpha(0.5f);
            h.postDelayed(new Runnable() { public void run() { tick(); } }, 500);
        } else {
            openBtn.setEnabled(true);
            openBtn.setAlpha(1f);
            if (waiting) { waiting = false; msg.setText(""); }
        }
    }

    void tryPassword() {
        if (Lock.waitLeft(this) > 0) return;
        final char[] c = pw.getText().toString().toCharArray();
        if (c.length == 0) return;
        if (Lock.check(this, c)) { Lock.wipeSession(); Lock.sessionPw = c.clone(); unlock(); return; }
        Lock.fail(this);
        pw.setText("");
        msg.setText(getString(R.string.pw_wrong));
        tick();
    }

    void askBio() {
        if (Build.VERSION.SDK_INT < 28 || cs != null) return;
        try {
            BiometricPrompt.Builder b = new BiometricPrompt.Builder(this)
                .setTitle(getString(R.string.unlock_title))
                .setNegativeButton(getString(R.string.use_password), getMainExecutor(), new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) { cs = null; } });
            if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG);
            cs = new CancellationSignal();
            b.build().authenticate(cs, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { cs = null; unlock(); }
                @Override public void onAuthenticationError(int code, CharSequence m) { cs = null; }
            });
        } catch (Throwable t) { cs = null; msg.setText(getString(R.string.bio_fail)); }
    }
}
