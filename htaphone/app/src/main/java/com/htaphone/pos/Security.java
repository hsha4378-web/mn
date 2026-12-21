package com.htaphone.pos;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.util.Base64;

import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** کۆدی PIN بۆ خاوەن و کارمەند (تەنها هاشەکە هەڵدەگیرێت) و پەنجەمۆر. */
class Security {

    interface Result {
        void done(boolean ok);
    }

    private static final int MAX_FAILS = 5;
    private final Activity act;
    private final SharedPreferences sp;

    Security(Activity a) {
        act = a;
        sp = a.getSharedPreferences("sec", Context.MODE_PRIVATE);
    }

    static String hash(String pin, byte[] salt) throws Exception {
        PBEKeySpec k = new PBEKeySpec(pin.toCharArray(), salt, 4000, 256);
        return Base64.encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(k).getEncoded(), Base64.NO_WRAP);
    }

    boolean has(String role) {
        return sp.contains(role);
    }

    void set(String role, String pin) {
        try {
            if (pin == null || pin.isEmpty()) {
                sp.edit().remove(role).apply();
                return;
            }
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            sp.edit().putString(role, Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + hash(pin, salt)).apply();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** owner / staff / "" (هەڵە) / wait:چرکە */
    synchronized String check(String pin) {
        long now = System.currentTimeMillis(), until = sp.getLong("until", 0);
        if (until > now && until - now < 3600_000L) return "wait:" + ((until - now) / 1000 + 1);
        for (String role : new String[]{"owner", "staff"}) {
            String v = sp.getString(role, null);
            if (v == null) continue;
            try {
                String[] p = v.split(":");
                if (MessageDigest.isEqual(hash(pin, Base64.decode(p[0], Base64.NO_WRAP)).getBytes(), p[1].getBytes())) {
                    sp.edit().remove("fails").remove("until").apply();
                    return role;
                }
            } catch (Exception ignored) {
            }
        }
        int f = sp.getInt("fails", 0) + 1;
        SharedPreferences.Editor e = sp.edit().putInt("fails", f);
        if (f >= MAX_FAILS) e.putLong("until", now + Math.min(900, 30L << Math.min(5, f - MAX_FAILS)) * 1000);
        e.apply();
        return "";
    }

    boolean bioReady() {
        return Build.VERSION.SDK_INT >= 28 && act.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FINGERPRINT);
    }

    @android.annotation.TargetApi(28)
    void bio(Result r) {
        if (!bioReady() || Build.VERSION.SDK_INT < 28) return;
        try {
            new BiometricPrompt.Builder(act).setTitle("HtaPhone").setSubtitle("پەنجەمۆرەکەت دابنێ")
                    .setNegativeButton("کۆد بنووسە", act.getMainExecutor(), (d, w) -> r.done(false))
                    .build().authenticate(new CancellationSignal(), act.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult x) {
                            r.done(true);
                        }
                    });
        } catch (Exception e) {
            r.done(false);
        }
    }
}
