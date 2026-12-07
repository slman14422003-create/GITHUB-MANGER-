package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class SecretScanTest {
    @Test
    public void findsGithubToken() {
        String t = "token = ghp_" + "a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6q7R8";
        List<SecretScan.Finding> f = SecretScan.scan("a.txt", t);
        assertEquals(1, f.size());
        assertEquals("GitHub token", f.get(0).kind);
        assertEquals(1, f.get(0).line);
        assertFalse(f.get(0).preview.contains("a1B2c3D4e5F6g7H8"));
    }

    @Test
    public void findsPrivateKeyAndAws() {
        String t = "x\n-----BEGIN RSA " + "PRIVATE KEY-----\nMIIE\nAKIA" + "ABCDEFGHIJKLMNOP\n";
        List<SecretScan.Finding> f = SecretScan.scan(t);
        assertEquals(2, f.size());
        assertEquals(2, f.get(0).line);
        assertEquals(4, f.get(1).line);
    }

    @Test
    public void ignoresPlaceholders() {
        assertTrue(SecretScan.scan("password = \"your-password-here\"").isEmpty());
        assertTrue(SecretScan.scan("api_key: \"${API_KEY_VALUE}\"").isEmpty());
        assertEquals(1, SecretScan.scan("password = \"Zx9!kQw82mPl\"").size());
    }

    @Test
    public void ordinaryCodeIsClean() {
        assertTrue(SecretScan.scan("int x = 5;\nString s = \"hello world\";\n// ghp_ is a prefix").isEmpty());
    }

    @Test
    public void sensitiveNames() {
        assertTrue(SecretScan.sensitiveName("app/.env"));
        assertTrue(SecretScan.sensitiveName(".env.production"));
        assertTrue(SecretScan.sensitiveName("keys/server.pem"));
        assertTrue(SecretScan.sensitiveName("id_rsa"));
        assertFalse(SecretScan.sensitiveName("id_rsa.pub"));
        assertFalse(SecretScan.sensitiveName(".env.example"));
        assertFalse(SecretScan.sensitiveName("README.md"));
    }

    @Test
    public void urlCredentials() {
        assertEquals(1, SecretScan.scan("u = https://bob:S3cretPass@db.internal.net/x").size());
        assertTrue(SecretScan.scan("u = https://db.internal.net/x").isEmpty());
    }
}
