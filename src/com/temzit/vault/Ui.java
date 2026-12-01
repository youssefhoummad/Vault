package com.temzit.vault;

import android.animation.Animator;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

/** Material 3 Expressive style: colors, shapes, springy motion. Built by hand (no Material library). */
public class Ui {
    public final Context ctx;
    public final float d;
    public final boolean night;
    public int bg, card, cardHigh, primary, onPrimary, primaryCont, onPrimaryCont;
    public int secondary, onSecondary, secCont, onSecCont, tertiary, onTertiary, terCont, onTerCont;
    public int text, sub, outline, danger, errCont, onErrCont, warnBg, warnFg, okBg, okFg;
    public int warn, ok, tileDef, addCont, onAddCont;

    public Ui(Context c) {
        ctx = c;
        d = c.getResources().getDisplayMetrics().density;
        night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (!night) {
            bg = 0xFFF4F6F8; card = 0xFFFFFFFF; cardHigh = 0xFFE6ECF1;
            primary = 0xFF123B5D; onPrimary = 0xFFFFFFFF; primaryCont = 0xFFD2E3F5; onPrimaryCont = 0xFF0B2A45;
            secondary = 0xFF20A68A; onSecondary = 0xFF002B22; secCont = 0xFFC4EFE4; onSecCont = 0xFF00382D;
            tertiary = 0xFF20A68A; onTertiary = 0xFF002B22; terCont = 0xFF20A68A; onTerCont = 0xFF00251C;
            text = 0xFF14212E; sub = 0xFF4B5C6B; outline = 0xFFC3CDD6;
            danger = 0xFFBA1A1A; errCont = 0xFFFFDAD6; onErrCont = 0xFF410002;
            warnBg = 0xFFFFDEA6; warnFg = 0xFF4A3500; okBg = secCont; okFg = onSecCont;
            addCont = 0xFF20A68A; onAddCont = 0xFF000000;
        } else {
            bg = 0xFF0D1620; card = 0xFF152130; cardHigh = 0xFF1E2E40;
            primary = 0xFF9CC7F0; onPrimary = 0xFF0A2A47; primaryCont = 0xFF1C4A73; onPrimaryCont = 0xFFD2E3F5;
            secondary = 0xFF4FD6B8; onSecondary = 0xFF00382D; secCont = 0xFF0E5446; onSecCont = 0xFFBDF2E4;
            tertiary = 0xFF4FD6B8; onTertiary = 0xFF00251C; terCont = 0xFF20A68A; onTerCont = 0xFF00251C;
            text = 0xFFE6EDF3; sub = 0xFFA9B8C6; outline = 0xFF3A4B5C;
            danger = 0xFFFFB4AB; errCont = 0xFF93000A; onErrCont = 0xFFFFDAD6;
            warnBg = 0xFF5E4200; warnFg = 0xFFFFDEA6; okBg = secCont; okFg = onSecCont;
            addCont = 0xFF20A68A; onAddCont = 0xFF000000;
        }
        warn = warnFg; ok = okFg;
        tileDef = soft(primaryCont, card, 0.35f, night ? 0.30f : 0.25f);
    }

    /** Softer variant of a tile color: less saturation and pulled toward the card behind it. */
    static int soft(int c, int toward, float desat, float blend) {
        float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float h = 0f, l = (max + min) / 2f, s = 0f;
        if (max != min) {
            float dd = max - min;
            s = l > 0.5f ? dd / (2f - max - min) : dd / (max + min);
            if (max == r) h = (g - b) / dd + (g < b ? 6f : 0f);
            else if (max == g) h = (b - r) / dd + 2f;
            else h = (r - g) / dd + 4f;
            h /= 6f;
        }
        s *= (1f - desat);
        float r2, g2, b2;
        if (s == 0f) { r2 = l; g2 = l; b2 = l; }
        else {
            float q = l < 0.5f ? l * (1f + s) : l + s - l * s;
            float p = 2f * l - q;
            r2 = hue(p, q, h + 1f / 3f); g2 = hue(p, q, h); b2 = hue(p, q, h - 1f / 3f);
        }
        float tr = ((toward >> 16) & 0xFF) / 255f, tg = ((toward >> 8) & 0xFF) / 255f, tb = (toward & 0xFF) / 255f;
        int rr = (int) ((r2 * (1f - blend) + tr * blend) * 255 + 0.5f);
        int gg = (int) ((g2 * (1f - blend) + tg * blend) * 255 + 0.5f);
        int bb = (int) ((b2 * (1f - blend) + tb * blend) * 255 + 0.5f);
        return 0xFF000000 | (rr << 16) | (gg << 8) | bb;
    }

    static float hue(float p, float q, float t) {
        if (t < 0f) t += 1f;
        if (t > 1f) t -= 1f;
        if (t < 1f / 6f) return p + (q - p) * 6f * t;
        if (t < 1f / 2f) return q;
        if (t < 2f / 3f) return p + (q - p) * (2f / 3f - t) * 6f;
        return p;
    }

    /** Phones stay portrait-only; tablets may rotate to landscape. Call from onCreate. */
    public static void lockPhoneOrientation(android.app.Activity a) {
        if (!L.tablet(a)) a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    /** Relative (start/end) margins, resolved against the view's layout direction. */
    public android.widget.LinearLayout.LayoutParams lpmRel(int w, int h, int start, int t, int end, int b) {
        android.widget.LinearLayout.LayoutParams p = new android.widget.LinearLayout.LayoutParams(w, h);
        p.setMarginStart(dp(start));
        p.setMarginEnd(dp(end));
        p.topMargin = dp(t);
        p.bottomMargin = dp(b);
        return p;
    }

    /** With a language override active, force the window direction: an override Configuration
        changes resources (strings) but the view tree keeps the base direction otherwise. */
    /** Resolved layout direction: explicit when a language override is active, else the locale's. */
    public static int dirOf(Context c) {
        int lang = Store.langMode(c);
        return lang == 0 ? View.LAYOUT_DIRECTION_LOCALE : (lang == 1 ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
    }

    public static void applyLangDir(android.app.Activity a, View root) {
        int lang = Store.langMode(a);
        if (lang == 0) return;
        int dir = lang == 1 ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
        a.getWindow().getDecorView().setLayoutDirection(dir);
        if (root != null) root.setLayoutDirection(dir);
    }

    public static Context wrap(Context base) {
        int m = Store.themeMode(base);
        int lang = Store.langMode(base);
        if (m == 0 && lang == 0) return base;
        Configuration c = new Configuration(base.getResources().getConfiguration());
        if (m != 0) c.uiMode = (c.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | (m == 2 ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        if (lang != 0) {
            java.util.Locale loc = new java.util.Locale(lang == 1 ? "ar" : "en");
            c.setLocale(loc);
            c.setLayoutDirection(loc); // setLocale alone keeps the base direction
        }
        return base.createConfigurationContext(c);
    }

    static final int[] TILE_L = {0xFFD2E3F5, 0xFFC4EFE4, 0xFFD6EBC9, 0xFFE6F2C2, 0xFFFFF1B8, 0xFFFFE0B2, 0xFFFFD3C4, 0xFFFFD6DC, 0xFFF7D0E8, 0xFFE6D3F5,
        0xFFD9D6F7, 0xFFC9E7F2, 0xFFBDEBEF, 0xFFCFE8E0, 0xFFE8E0D2, 0xFFE3D5C8, 0xFFDADFE4, 0xFFCBD5E1, 0xFFF2D4D4, 0xFFD8F0D0};
    static final int[] TILE_D = {0xFF1C4A73, 0xFF0E5446, 0xFF40602F, 0xFF4B5A1F, 0xFF6B5A12, 0xFF6B4416, 0xFF6B3A2B, 0xFF6B2F3B, 0xFF5E2D52, 0xFF4B3668,
        0xFF3F3F73, 0xFF1F5568, 0xFF17595E, 0xFF2F5547, 0xFF5A5040, 0xFF5A4535, 0xFF3E4650, 0xFF36475C, 0xFF5E3434, 0xFF2F5A2A};
    public int swatch(int i) { return soft(night ? TILE_D[i] : TILE_L[i], card, 0.35f, night ? 0.30f : 0.25f); }
    /** Background color of the emoji tile for a document type (default: the soft blue). */
    public int tile(String type) {
        int i = Store.colorIdx(ctx, type);
        return i < 0 || i >= TILE_L.length ? tileDef : swatch(i);
    }

    public int dp(float v) { return (int) (v * d + 0.5f); }

    // ---------- shapes ----------
    public GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** Segmented list shape: big outer corners, small inner corners (containment). */
    public GradientDrawable seg(int color, boolean first, boolean last) {
        float big = dp(28), small = dp(6);
        float t = first ? big : small, b = last ? big : small;
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadii(new float[]{t, t, t, t, b, b, b, b});
        return g;
    }

    // ---------- motion ----------
    public final Interpolator spring = new OvershootInterpolator(1.6f);
    public final Interpolator settle = new DecelerateInterpolator(2f);

    /** Press feedback: scale down + shape morph from rest radius to pressed radius, springs back on release. */
    public void morph(final View v, final GradientDrawable g, final float restDp, final float pressedDp) {
        v.setClickable(true);
        v.setOnTouchListener(new View.OnTouchListener() {
            ValueAnimator va;
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) animate2(true);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) animate2(false);
                return false;
            }
            void animate2(final boolean down) {
                if (va != null) va.cancel();
                final float r0 = g.getCornerRadius(), r1 = dp(down ? pressedDp : restDp);
                final float s0 = v.getScaleX(), s1 = down ? 0.94f : 1f;
                va = ValueAnimator.ofFloat(0f, 1f);
                va.setDuration(down ? 120 : 420);
                va.setInterpolator(down ? settle : spring);
                va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(ValueAnimator a) {
                        float f = (Float) a.getAnimatedValue();
                        g.setCornerRadius(Math.max(0, r0 + (r1 - r0) * f));
                        float s = s0 + (s1 - s0) * f;
                        v.setScaleX(s); v.setScaleY(s);
                    }
                });
                va.start();
            }
        });
    }

    /** Fade and rise in, with a short stagger. */
    public void enter(View v, int index) {
        v.setAlpha(0f);
        v.setTranslationY(dp(28));
        v.animate().alpha(1f).translationY(0).setStartDelay(Math.min(index * 40, 360)).setDuration(420)
                .setInterpolator(spring).start();
    }

    // ---------- views ----------
    public TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        int ld = Store.langMode(ctx);
        t.setTextDirection(ld == 0 ? View.TEXT_DIRECTION_LOCALE : (ld == 1 ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR));
        return t;
    }

    public ImageView icon(String name, int tint, float sizeDp) {
        ImageView v = new ImageView(ctx);
        int id = ctx.getResources().getIdentifier("ic_" + name, "drawable", ctx.getPackageName());
        v.setImageResource(id);
        v.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
        v.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    public android.widget.LinearLayout.LayoutParams lp(int w, int h) { return new android.widget.LinearLayout.LayoutParams(w, h); }

    public android.widget.LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) {
        android.widget.LinearLayout.LayoutParams p = new android.widget.LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    /** Round icon button (circle that morphs to a rounded square while pressed). */
    public android.widget.FrameLayout iconButton(String icon, int bgColor, int tint, final View.OnClickListener l) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(ctx);
        GradientDrawable g = round(bgColor, 24);
        f.setBackground(g);
        ImageView i = icon(icon, tint, 24);
        f.addView(i, new android.widget.FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        morph(f, g, 24, 14);
        f.setOnClickListener(l);
        return f;
    }

    /** One button of a connected pair: fully round on its outer side, small corners on the inner side. */
    public android.widget.FrameLayout iconButtonPair(String iconName, boolean outerIsRight, View.OnClickListener l) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(ctx);
        float big = 26, small = 8;
        // corner order: top-left, top-right, bottom-right, bottom-left (x and y each)
        float[] rest = outerIsRight
                ? new float[]{small, small, big, big, big, big, small, small}
                : new float[]{big, big, small, small, small, small, big, big};
        float[] pressed = outerIsRight
                ? new float[]{5, 5, 14, 14, 14, 14, 5, 5}
                : new float[]{14, 14, 5, 5, 5, 5, 14, 14};
        GradientDrawable g = new GradientDrawable();
        g.setColor(secCont);
        float[] px = new float[8];
        for (int i = 0; i < 8; i++) px[i] = dp(rest[i]);
        g.setCornerRadii(px);
        f.setBackground(g);
        ImageView i = icon(iconName, onSecCont, 24);
        f.addView(i, new android.widget.FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        morphRadii(f, g, rest, pressed);
        f.setOnClickListener(l);
        return f;
    }

    /** Press feedback for asymmetric corners: corner radii glide between two shapes, with the usual scale bounce. */
    public void morphRadii(final View v, final GradientDrawable g, final float[] restDp, final float[] pressedDp) {
        final float[] rest = new float[8], pressed = new float[8], cur = new float[8];
        for (int i = 0; i < 8; i++) { rest[i] = dp(restDp[i]); pressed[i] = dp(pressedDp[i]); cur[i] = rest[i]; }
        v.setClickable(true);
        v.setOnTouchListener(new View.OnTouchListener() {
            ValueAnimator va;
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) anim(true);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) anim(false);
                return false;
            }
            void anim(final boolean down) {
                if (va != null) va.cancel();
                final float[] from = cur.clone();
                final float[] to = down ? pressed : rest;
                final float s0 = v.getScaleX(), s1 = down ? 0.94f : 1f;
                va = ValueAnimator.ofFloat(0f, 1f);
                va.setDuration(down ? 120 : 420);
                va.setInterpolator(down ? settle : spring);
                va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(ValueAnimator a) {
                        float f = (Float) a.getAnimatedValue();
                        for (int i = 0; i < 8; i++) cur[i] = from[i] + (to[i] - from[i]) * f;
                        g.setCornerRadii(cur.clone());
                        float s = s0 + (s1 - s0) * f;
                        v.setScaleX(s); v.setScaleY(s);
                    }
                });
                va.start();
            }
        });
    }

    /** Large pill button; filled uses primary, tonal uses secondary container. */
    public TextView button(String s, boolean filled, View.OnClickListener l) {
        TextView t = tv(s, 16, filled ? onPrimary : onSecCont, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(56));
        t.setPadding(dp(24), dp(12), dp(24), dp(12));
        GradientDrawable g = round(filled ? primary : secCont, 28);
        t.setBackground(g);
        morph(t, g, 28, 14);
        t.setOnClickListener(l);
        return t;
    }

    public void styleDialog(AlertDialog dlg) {
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(round(cardHigh, 28));
            int lang = Store.langMode(ctx);
            if (lang != 0) dlg.getWindow().getDecorView().setLayoutDirection(lang == 1 ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        }
    }
}
