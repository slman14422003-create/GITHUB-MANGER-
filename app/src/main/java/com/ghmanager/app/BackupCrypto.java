package com.ghmanager.app;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class BackupCrypto {
    private BackupCrypto() {
    }

    private static final byte[] MAGIC = {'G', 'H', 'M', 'B', 1};
    private static final int SALT = 16;
    private static final int IV = 12;
    private static final int ITER = 210000;
    private static final int MIN_ITER = 100000;
    private static final int MAX_ITER = 2000000;
    private static final int MAX_PLAIN = 256 * 1024;

    static byte[] encrypt(byte[] plain, char[] password) throws GeneralSecurityException {
        return encrypt(plain, password, ITER);
    }

    static byte[] encrypt(byte[] plain, char[] password, int iterations) throws GeneralSecurityException {
        if (password == null || password.length == 0) throw new GeneralSecurityException("password");
        if (plain.length > MAX_PLAIN) throw new GeneralSecurityException("too large");
        SecureRandom r = new SecureRandom();
        byte[] salt = new byte[SALT];
        byte[] iv = new byte[IV];
        r.nextBytes(salt);
        r.nextBytes(iv);
        byte[] key = pbkdf2(password, salt, iterations, 32);
        byte[] head = header(salt, iv, iterations);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(head);
        byte[] ct = c.doFinal(plain);
        Arrays.fill(key, (byte) 0);
        byte[] out = new byte[head.length + ct.length];
        System.arraycopy(head, 0, out, 0, head.length);
        System.arraycopy(ct, 0, out, head.length, ct.length);
        return out;
    }

    static byte[] decrypt(byte[] data, char[] password) throws GeneralSecurityException, IOException {
        int hl = MAGIC.length + 4 + SALT + IV;
        if (password == null || password.length == 0) throw new GeneralSecurityException("password");
        if (data == null || data.length < hl + 16 || data.length > MAX_PLAIN + hl + 64) throw new IOException("format");
        for (int i = 0; i < MAGIC.length; i++) if (data[i] != MAGIC[i]) throw new IOException("format");
        int it = ((data[5] & 0xff) << 24) | ((data[6] & 0xff) << 16) | ((data[7] & 0xff) << 8) | (data[8] & 0xff);
        if (it < MIN_ITER || it > MAX_ITER) throw new IOException("format");
        byte[] salt = Arrays.copyOfRange(data, 9, 9 + SALT);
        byte[] iv = Arrays.copyOfRange(data, 9 + SALT, hl);
        byte[] key = pbkdf2(password, salt, it, 32);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(Arrays.copyOfRange(data, 0, hl));
        try {
            return c.doFinal(data, hl, data.length - hl);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private static byte[] header(byte[] salt, byte[] iv, int iter) {
        byte[] h = new byte[MAGIC.length + 4 + SALT + IV];
        System.arraycopy(MAGIC, 0, h, 0, MAGIC.length);
        h[5] = (byte) (iter >>> 24);
        h[6] = (byte) (iter >>> 16);
        h[7] = (byte) (iter >>> 8);
        h[8] = (byte) iter;
        System.arraycopy(salt, 0, h, 9, SALT);
        System.arraycopy(iv, 0, h, 9 + SALT, IV);
        return h;
    }

    static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int len) throws GeneralSecurityException {
        byte[] pw = new String(password).getBytes(StandardCharsets.UTF_8);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(pw, "HmacSHA256"));
        Arrays.fill(pw, (byte) 0);
        int hLen = mac.getMacLength();
        int blocks = (len + hLen - 1) / hLen;
        byte[] out = new byte[len];
        for (int b = 1; b <= blocks; b++) {
            mac.update(salt);
            mac.update(new byte[]{(byte) (b >>> 24), (byte) (b >>> 16), (byte) (b >>> 8), (byte) b});
            byte[] u = mac.doFinal();
            byte[] t = u.clone();
            for (int i = 1; i < iterations; i++) {
                u = mac.doFinal(u);
                for (int j = 0; j < t.length; j++) t[j] ^= u[j];
            }
            int off = (b - 1) * hLen;
            System.arraycopy(t, 0, out, off, Math.min(hLen, len - off));
        }
        return out;
    }
}
