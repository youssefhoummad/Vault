package com.temzit.vault;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.biometrics.BiometricManager;
import android.os.Build;
import android.view.WindowManager;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** App lock: password (PBKDF2 hash only, never the password) + optional fingerprint. */
public class Lock {
    static boolean unlocked = false;
    static int started = 0;
    static boolean external = false;
    static boolean showing = false;
    /** When the app last left the foreground (0 = never), used to re-arm the lock after a long absence. */
    static long leftAt = 0;
    /** Returning from the share sheet or a file picker within this window keeps the vault open. */
    static final long RELOCK_AFTER_MS = 120000L;
    /** App password kept in memory only while unlocked by password (used for export). */
    static char[] sessionPw = null;
    static void wipeSession() { if (sessionPw != null) java.util.Arrays.fill(sessionPw, ' '); sessionPw = null; }

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("s", 0); }
    public static boolean enabled(Context c) { return sp(c).getString("lk_hash", null) != null; }
    public static boolean bioOn(Context c) { return enabled(c) && sp(c).getBoolean("lk_bio", false); }
    public static void setBio(Context c, boolean on) { sp(c).edit().putBoolean("lk_bio", on).apply(); }

    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    static byte[] unhex(String h) { byte[] b = new byte[h.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16); return b; }
    static byte[] hash(char[] pw, byte[] salt) throws Exception {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(pw, salt, 150000, 256)).getEncoded();
    }

    public static void setPassword(Context c, char[] pw) {
        try {
            byte[] salt = new byte[16]; new SecureRandom().nextBytes(salt);
            wipeSession(); sessionPw = pw.clone();
            sp(c).edit().putString("lk_salt", hex(salt)).putString("lk_hash", hex(hash(pw, salt)))
                .putInt("lk_fails", 0).putLong("lk_until", 0).apply();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public static boolean check(Context c, char[] pw) {
        try {
            SharedPreferences p = sp(c);
            byte[] h = unhex(p.getString("lk_hash", ""));
            return MessageDigest.isEqual(h, hash(pw, unhex(p.getString("lk_salt", ""))));
        } catch (Exception e) { return false; }
    }

    public static void disable(Context c) {
        wipeSession();
        sp(c).edit().remove("lk_hash").remove("lk_salt").remove("lk_bio").remove("lk_fails").remove("lk_until").apply();
    }

    /** Returns remaining wait in ms (0 if none). */
    public static long waitLeft(Context c) {
        long l = sp(c).getLong("lk_until", 0) - System.currentTimeMillis();
        return l > 0 ? l : 0;
    }

    /** Record a wrong attempt; after 3 wrong tries the wait doubles: 30s, 60s, ... max 15 min. */
    public static void fail(Context c) {
        int f = sp(c).getInt("lk_fails", 0) + 1;
        long until = 0;
        if (f >= 3) {
            long w = 30000L << Math.min(f - 3, 5);
            until = System.currentTimeMillis() + Math.min(w, 900000L);
        }
        sp(c).edit().putInt("lk_fails", f).putLong("lk_until", until).apply();
    }
    public static void success(Context c) {
        sp(c).edit().putInt("lk_fails", 0).putLong("lk_until", 0).apply();
        unlocked = true;
    }

    public static boolean bioAvailable(Context c) {
        if (Build.VERSION.SDK_INT < 28) return false;
        if (Build.VERSION.SDK_INT < 29) return true;
        try {
            BiometricManager m = c.getSystemService(BiometricManager.class);
            if (m == null) return false;
            int r = Build.VERSION.SDK_INT >= 30 ? m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) : m.canAuthenticate();
            return r == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Throwable t) { return false; }
    }

    // ---- lifecycle hooks called by every activity ----
    public static void onStart(Activity a) {
        started++;
        boolean cameBack = external;
        external = false;
        if (enabled(a)) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else { a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE); unlocked = true; }
        // leaving through a share sheet or picker must not relock, but coming back much later must:
        // otherwise the vault stays open for as long as the phone is away from the app
        if (cameBack && unlocked && leftAt > 0 && System.currentTimeMillis() - leftAt > RELOCK_AFTER_MS) {
            unlocked = false;
            wipeSession();
        }
        if (enabled(a) && !unlocked && !(a instanceof LockActivity) && !showing) {
            showing = true;
            a.startActivity(new Intent(a, LockActivity.class));
        }
    }
    public static void onStop(Activity a) {
        started--;
        if (started <= 0 && !a.isChangingConfigurations()) {
            leftAt = System.currentTimeMillis();
            if (!external) { unlocked = false; wipeSession(); }
        }
    }
    /** Call before starting an activity of another app (file picker, share sheet) so it does not relock. */
    public static void noteLaunch(Activity a, Intent i) {
        if (i.getComponent() == null || !a.getPackageName().equals(i.getComponent().getPackageName())) external = true;
    }
}
