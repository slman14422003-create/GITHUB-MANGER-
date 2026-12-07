package com.ghmanager.app;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

public class PushTest {
    private static final String VECTOR = "AAECAwQFBgcICQoLPCCgOf_U7jnmKPnvk9NaH_a42FKREjNeFEWX4G0GIogjf4GOje0w7B3QE4iqvQpMzoHHVfQOCQKXT43BqcGIS7HByvHaz_PVBxHzHK1haQ";

    private static byte[] seq(int n) {
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) b[i] = (byte) i;
        return b;
    }

    @Test
    public void opensWhatTheWorkerSeals() throws Exception {
        String plain = PushCrypto.open(seq(32), VECTOR);
        assertEquals("{\"v\":1,\"kind\":\"run_fail\",\"repo\":\"o/r\",\"title\":\"t \u0627\u062e\u062a\u0628\u0627\u0631\"}", plain);
    }

    @Test
    public void sealAndOpenRoundTrip() throws Exception {
        byte[] key = PushCrypto.newKey();
        String m = PushCrypto.seal(key, seq(12), "hello \u2603");
        assertEquals("hello \u2603", PushCrypto.open(key, m));
    }

    @Test
    public void sealMatchesTheWorkerVector() throws Exception {
        String plain = "{\"v\":1,\"kind\":\"run_fail\",\"repo\":\"o/r\",\"title\":\"t \u0627\u062e\u062a\u0628\u0627\u0631\"}";
        assertEquals(VECTOR, PushCrypto.seal(seq(32), seq(12), plain));
    }

    @Test
    public void wrongKeyAndTamperingFail() throws Exception {
        byte[] other = seq(32);
        other[0] = 9;
        try {
            PushCrypto.open(other, VECTOR);
            fail();
        } catch (GeneralSecurityException expected) {
        }
        char[] c = VECTOR.toCharArray();
        c[40] = c[40] == 'A' ? 'B' : 'A';
        try {
            PushCrypto.open(seq(32), new String(c));
            fail();
        } catch (GeneralSecurityException expected) {
        }
    }

    @Test
    public void malformedInputIsRejected() {
        for (String bad : new String[]{"", "!!!!", "AAAA", "A", "AAECAwQFBgcICQoL"}) {
            try {
                PushCrypto.open(seq(32), bad);
                fail(bad);
            } catch (GeneralSecurityException expected) {
            }
        }
        try {
            PushCrypto.open(new byte[16], VECTOR);
            fail();
        } catch (GeneralSecurityException expected) {
        }
    }

    @Test
    public void base64UrlRoundTrips() throws Exception {
        for (int n = 0; n < 40; n++) {
            byte[] d = seq(n);
            for (int i = 0; i < n; i++) d[i] = (byte) (i * 37 + 200);
            assertArrayEquals(d, PushCrypto.unb64(PushCrypto.b64url(d)));
        }
        assertArrayEquals("any carnal pleas".getBytes(StandardCharsets.UTF_8), PushCrypto.unb64("YW55IGNhcm5hbCBwbGVhcw=="));
    }

    @Test
    public void quietHoursWrapAroundMidnight() {
        assertTrue(PushRules.inQuiet(true, 22 * 60, 7 * 60, 23 * 60));
        assertTrue(PushRules.inQuiet(true, 22 * 60, 7 * 60, 3 * 60));
        assertFalse(PushRules.inQuiet(true, 22 * 60, 7 * 60, 12 * 60));
        assertFalse(PushRules.inQuiet(true, 22 * 60, 7 * 60, 7 * 60));
        assertTrue(PushRules.inQuiet(true, 22 * 60, 7 * 60, 22 * 60));
        assertTrue(PushRules.inQuiet(true, 9 * 60, 17 * 60, 9 * 60));
        assertFalse(PushRules.inQuiet(true, 9 * 60, 17 * 60, 17 * 60));
        assertFalse(PushRules.inQuiet(false, 22 * 60, 7 * 60, 23 * 60));
        assertFalse(PushRules.inQuiet(true, 300, 300, 300));
    }

    @Test
    public void repoAndEventFiltering() {
        assertTrue(PushRules.wanted("run_fail", "", "O/r", ""));
        assertTrue(PushRules.wanted("run_fail", "run_fail,pr_review", "o/r", "o/r,a/b"));
        assertTrue(PushRules.wanted("run_fail", "run_fail", "O/R", "o/r"));
        assertFalse(PushRules.wanted("run_ok", "run_fail", "o/r", ""));
        assertFalse(PushRules.wanted("run_fail", "", "x/y", "o/r"));
        assertFalse(PushRules.wanted("bogus", "", "o/r", ""));
        assertFalse(PushRules.wanted("run_fail", "", "", ""));
        assertFalse(PushRules.wanted(null, "", "o/r", ""));
    }

    @Test
    public void csvHelpers() {
        assertEquals(Arrays.asList("a", "b"), PushRules.csv(" a, b ,,a"));
        assertTrue(PushRules.csv(null).isEmpty());
        assertEquals("a,b", PushRules.join(Arrays.asList("a", "b")));
    }

    @Test
    public void repoNamesAreValidated() {
        assertTrue(PushRules.validRepo("octo/hello-world.js"));
        assertFalse(PushRules.validRepo("octo"));
        assertFalse(PushRules.validRepo("a/b/c"));
        assertFalse(PushRules.validRepo("a/ b"));
        assertFalse(PushRules.validRepo("/b"));
        assertFalse(PushRules.validRepo(null));
    }

    @Test
    public void sensitiveActionsOpenTheAppWhenVerifyIsOn() {
        assertTrue(PushRules.needsApp("merge", true, true));
        assertFalse(PushRules.needsApp("merge", true, false));
        assertTrue(PushRules.needsApp("approve", true, false));
        assertFalse(PushRules.needsApp("approve", false, true));
        assertTrue(PushRules.needsApp("rerun", true, true));
        assertFalse(PushRules.needsApp("rerun", true, false));
        assertFalse(PushRules.needsApp("markread", true, true));
        assertFalse(PushRules.needsApp("read", true, true));
    }
}
