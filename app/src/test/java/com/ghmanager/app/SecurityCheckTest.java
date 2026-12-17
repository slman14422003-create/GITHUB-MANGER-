package com.ghmanager.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.Test;

public class SecurityCheckTest {
    @Test
    public void riskyScopesKeepsOnlyBroadOnes() {
        assertEquals(Arrays.asList("delete_repo", "admin:public_key"),
                SecurityCheck.riskyScopes("repo, delete_repo, workflow, admin:public_key, delete_repo"));
        assertTrue(SecurityCheck.riskyScopes("repo, workflow, read:org").isEmpty());
        assertTrue(SecurityCheck.riskyScopes("").isEmpty());
        assertTrue(SecurityCheck.riskyScopes(null).isEmpty());
    }

    @Test
    public void ageAndOld() {
        long now = 1_000L * SecurityCheck.DAY;
        assertEquals(-1, SecurityCheck.ageDays(0, now));
        assertEquals(10, SecurityCheck.ageDays(now - 10 * SecurityCheck.DAY, now));
        assertEquals(0, SecurityCheck.ageDays(now + 5, now));
        assertFalse(SecurityCheck.isOld(364));
        assertTrue(SecurityCheck.isOld(365));
    }

    @Test
    public void expiry() {
        assertFalse(SecurityCheck.expired(0, 100));
        assertFalse(SecurityCheck.expired(200, 100));
        assertTrue(SecurityCheck.expired(100, 100));
    }

    @Test
    public void baselineRoundTripAndNew() {
        Set<String> ids = new LinkedHashSet<>(Arrays.asList("s1", "g2", "s3"));
        String enc = SecurityCheck.encode(ids);
        assertEquals("s1,g2,s3", enc);
        assertEquals(ids, SecurityCheck.decode(enc));
        assertTrue(SecurityCheck.decode(null).isEmpty());
        assertFalse(SecurityCheck.isNew(false, ids, "s9"));
        assertTrue(SecurityCheck.isNew(true, ids, "s9"));
        assertFalse(SecurityCheck.isNew(true, ids, "s1"));
    }
}
