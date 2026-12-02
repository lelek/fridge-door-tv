package net.gebarowski.fridgedoor;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;

/**
 * Phones allowed to add photos. The TV shows a pairing key that works once and only while it is on
 * screen; the phone exchanges it for a token of its own, of which the TV keeps only the hash.
 */
final class PairedPhones {
    private static final String PREFERENCES = "paired_phones";
    private static final String TOKEN_HASHES = "token_hashes";
    private static final int SECRET_BYTES = 16;

    private static String pairingKey;

    private PairedPhones() {}

    static synchronized String showPairingKey() {
        pairingKey = newSecret();
        return pairingKey;
    }

    static synchronized void withdrawPairingKey() {
        pairingKey = null;
    }

    /** Returns the phone's new token, replacing the one it had, or null when the key is not the one on screen. */
    static synchronized String pair(Context context, String offeredKey, String replacedToken) {
        if (pairingKey == null || !sameSecret(pairingKey, offeredKey)) return null;
        pairingKey = null;
        String token = newSecret();
        Set<String> hashes = hashes(context);
        hashes.remove(hash(replacedToken));
        hashes.add(hash(token));
        preferences(context).edit().putStringSet(TOKEN_HASHES, hashes).apply();
        return token;
    }

    static boolean knows(Context context, String token) {
        return hashes(context).contains(hash(token));
    }

    static synchronized void forgetAll(Context context) {
        preferences(context).edit().clear().apply();
    }

    private static Set<String> hashes(Context context) {
        return new HashSet<>(preferences(context).getStringSet(TOKEN_HASHES, new HashSet<>()));
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    private static boolean sameSecret(String expected, String offered) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), offered.getBytes(StandardCharsets.UTF_8));
    }

    private static String newSecret() {
        byte[] secret = new byte[SECRET_BYTES];
        new SecureRandom().nextBytes(secret);
        return hex(secret);
    }

    private static String hash(String token) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) hex.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
        return hex.toString();
    }
}
