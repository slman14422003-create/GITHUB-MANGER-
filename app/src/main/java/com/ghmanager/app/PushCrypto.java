package com.ghmanager.app;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class PushCrypto {
    private PushCrypto() {
    }

    private static final char[] ALPHA = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_".toCharArray();

    static String b64url(byte[] d) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length; i += 3) {
            int n = (d[i] & 0xff) << 16 | (i + 1 < d.length ? (d[i + 1] & 0xff) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 0xff : 0);
            b.append(ALPHA[n >> 18 & 63]).append(ALPHA[n >> 12 & 63]);
            if (i + 1 < d.length) b.append(ALPHA[n >> 6 & 63]);
            if (i + 2 < d.length) b.append(ALPHA[n & 63]);
        }
        return b.toString();
    }

    static byte[] unb64(String s) throws GeneralSecurityException {
        String t = s.trim().replace('+', '-').replace('/', '_');
        while (t.endsWith("=")) t = t.substring(0, t.length() - 1);
        int[] map = new int[128];
        Arrays.fill(map, -1);
        for (int i = 0; i < ALPHA.length; i++) map[ALPHA[i]] = i;
        int full = t.length() / 4 * 3;
        int rem = t.length() % 4;
        if (rem == 1) throw new GeneralSecurityException("b64");
        byte[] out = new byte[full + (rem == 0 ? 0 : rem - 1)];
        int o = 0;
        int acc = 0;
        int bits = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= 128 || map[c] < 0) throw new GeneralSecurityException("b64");
            acc = acc << 6 | map[c];
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out[o++] = (byte) (acc >> bits & 0xff);
            }
        }
        return out;
    }

    static byte[] newKey() {
        byte[] k = new byte[32];
        new SecureRandom().nextBytes(k);
        return k;
    }

    static String open(byte[] key, String message) throws GeneralSecurityException {
        if (key == null || key.length != 32 || message == null) throw new GeneralSecurityException("args");
        byte[] raw = unb64(message);
        if (raw.length < 12 + 16 || raw.length > 16 * 1024) throw new GeneralSecurityException("size");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, raw, 0, 12));
        return new String(c.doFinal(raw, 12, raw.length - 12), StandardCharsets.UTF_8);
    }

    static String seal(byte[] key, byte[] iv, String plain) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        byte[] out = new byte[iv.length + ct.length];
        System.arraycopy(iv, 0, out, 0, iv.length);
        System.arraycopy(ct, 0, out, iv.length, ct.length);
        return b64url(out);
    }
}
