package com.ghmanager.app;

import android.content.ContentResolver;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;

final class TransferHash {
    private TransferHash() {
    }

    static String hex(byte[] d) {
        StringBuilder sb = new StringBuilder(40);
        for (byte b : d) sb.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        return sb.toString();
    }

    static String gitShaOf(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            md.update(("blob " + data.length + "\0").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            md.update(data);
            return hex(md.digest());
        } catch (Exception e) {
            return "";
        }
    }

    static String gitSha(File f) {
        if (f == null || !f.isFile()) return null;
        return gitSha(null, Uri.fromFile(f), f.length());
    }

    /** Same sha git itself would give the file, computed while streaming (no file is held in memory). */
    static String gitSha(ContentResolver cr, Uri u, long size) {
        InputStream is = null;
        try {
            is = cr == null ? new java.io.FileInputStream(new File(u.getPath())) : cr.openInputStream(u);
            if (is == null) return null;
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            md.update(("blob " + size + "\0").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] buf = new byte[65536];
            int n;
            long read = 0;
            while ((n = is.read(buf)) != -1) {
                md.update(buf, 0, n);
                read += n;
            }
            if (read != size) return null;
            StringBuilder sb = new StringBuilder(40);
            for (byte b : md.digest()) {
                sb.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (is != null) {
                try {
                    is.close();
                } catch (IOException ignored) {
                }
            }
        }
    }
}
