package com.ghmanager.app;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class SettingsBackupTest {

    private static Map<String, Object> sample() {
        Map<String, Object> m = new HashMap<>();
        m.put("upd_auto", true);
        m.put("upd_theme", 2);
        m.put("upd_lang", "en");
        m.put("push_events", "run_fail,review,mention");
        m.put("push_quiet_from", 1320);
        m.put("push_quiet_to", 420);
        m.put("push_wear", false);
        return m;
    }

    @Test
    public void roundTripThroughEncryption() throws Exception {
        Map<String, Object> in = sample();
        byte[] plain = SettingsBackup.serialize(in).getBytes(StandardCharsets.UTF_8);
        byte[] enc = BackupCrypto.encrypt(plain, "correct horse".toCharArray(), 100000);
        assertFalse(new String(enc, StandardCharsets.ISO_8859_1).contains("upd_theme"));
        byte[] dec = BackupCrypto.decrypt(enc, "correct horse".toCharArray());
        assertArrayEquals(plain, dec);
        Map<String, Object> out = SettingsBackup.parse(new String(dec, StandardCharsets.UTF_8));
        assertEquals(in, out);
    }

    @Test
    public void wrongPasswordFails() throws Exception {
        byte[] enc = BackupCrypto.encrypt("x".getBytes(StandardCharsets.UTF_8), "one".toCharArray(), 100000);
        try {
            BackupCrypto.decrypt(enc, "two".toCharArray());
            fail("decrypted with wrong password");
        } catch (java.security.GeneralSecurityException expected) {
        }
    }

    @Test
    public void tamperingFails() throws Exception {
        byte[] enc = BackupCrypto.encrypt("hello".getBytes(StandardCharsets.UTF_8), "pw".toCharArray(), 100000);
        for (int pos : new int[]{2, 6, 12, 30, enc.length - 1}) {
            byte[] bad = enc.clone();
            bad[pos] ^= 1;
            try {
                BackupCrypto.decrypt(bad, "pw".toCharArray());
                fail("accepted tampered byte " + pos);
            } catch (java.security.GeneralSecurityException | java.io.IOException expected) {
            }
        }
    }

    @Test
    public void garbageAndShortInputAreRejected() throws Exception {
        try {
            BackupCrypto.decrypt(new byte[10], "pw".toCharArray());
            fail();
        } catch (java.io.IOException expected) {
        }
        try {
            BackupCrypto.decrypt(new byte[200], "pw".toCharArray());
            fail();
        } catch (java.io.IOException expected) {
        }
    }

    @Test
    public void everyEncryptionUsesFreshSaltAndIv() throws Exception {
        byte[] a = BackupCrypto.encrypt("same".getBytes(StandardCharsets.UTF_8), "pw".toCharArray(), 100000);
        byte[] b = BackupCrypto.encrypt("same".getBytes(StandardCharsets.UTF_8), "pw".toCharArray(), 100000);
        assertFalse(java.util.Arrays.equals(a, b));
    }

    @Test
    public void pbkdf2MatchesRfc7914Vector() throws Exception {
        byte[] dk = BackupCrypto.pbkdf2("passwd".toCharArray(), "salt".getBytes(StandardCharsets.UTF_8), 1, 64);
        StringBuilder h = new StringBuilder();
        for (int i = 0; i < 8; i++) h.append(String.format("%02x", dk[i]));
        assertEquals("55ac046e56e3089f", h.toString());
    }

    @Test
    public void secretsAreNeverExported() {
        Map<String, Object> m = sample();
        m.put("token", "ghp_secret");
        m.put("acc_token_1", "ghp_secret");
        m.put("totp_secret", "ABCDEF");
        m.put("totp_enc", "blob");
        m.put("ver_ops", "merge");
        m.put("verify_sensitive", true);
        m.put("mirror_key", "k");
        m.put("upd_lock", true);
        String s = SettingsBackup.serialize(m);
        assertFalse(s.contains("secret"));
        assertFalse(s.contains("ghp_"));
        assertFalse(s.contains("totp"));
        assertFalse(s.contains("mirror"));
        assertFalse(s.contains("ver_ops"));
        assertFalse(s.contains("upd_lock"));
        assertFalse(s.contains("verify_sensitive"));
        for (String k : SettingsBackup.allowedKeys()) {
            String l = k.toLowerCase();
            assertFalse(k, l.contains("token") || l.contains("totp") || l.contains("secret") || l.contains("key_") || l.contains("pass") || l.contains("pin") && !l.contains("pinned"));
        }
    }

    @Test
    public void importDropsUnknownAndWronglyTypedValues() {
        String t = SettingsBackup.HEADER + "\n"
                + "b|upd_auto|true\n"
                + "b|token|true\n"
                + "i|upd_theme|99\n"
                + "i|upd_theme|abc\n"
                + "b|upd_theme|true\n"
                + "s|upd_lang|fr\n"
                + "s|upd_lang|ar\n"
                + "i|push_quiet_from|1440\n"
                + "i|push_quiet_to|-1\n"
                + "s|push_events|a%3Bb\n"
                + "garbage\n"
                + "i|upd_repo_sort|3\n";
        Map<String, Object> m = SettingsBackup.parse(t);
        assertEquals(true, m.get("upd_auto"));
        assertEquals("ar", m.get("upd_lang"));
        assertEquals(3, m.get("upd_repo_sort"));
        assertEquals(3, m.size());
    }

    @Test
    public void importRejectsWrongHeaderAndDuplicates() {
        assertTrue(SettingsBackup.parse("b|upd_auto|true\n").isEmpty());
        assertTrue(SettingsBackup.parse(null).isEmpty());
        Map<String, Object> m = SettingsBackup.parse(SettingsBackup.HEADER + "\nb|upd_auto|true\nb|upd_auto|false\n");
        assertEquals(true, m.get("upd_auto"));
    }
}
