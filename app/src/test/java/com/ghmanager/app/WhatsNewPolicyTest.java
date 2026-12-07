package com.ghmanager.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WhatsNewPolicyTest {
    @Test
    public void showsOnceAfterAnUpdate() {
        assertTrue(WhatsNewPolicy.shouldShow(10, 11, false));
        assertFalse(WhatsNewPolicy.shouldShow(11, 11, false));
    }

    @Test
    public void neverShowsOnAFreshInstallButRemembersTheVersion() {
        assertFalse(WhatsNewPolicy.shouldShow(0, 11, true));
        assertTrue(WhatsNewPolicy.markSilently(0, 11, true));
        assertFalse(WhatsNewPolicy.markSilently(11, 11, true));
    }

    @Test
    public void upgradeFromAVersionWithoutTheMarkerStillShows() {
        assertTrue(WhatsNewPolicy.shouldShow(0, 11, false));
    }

    @Test
    public void invalidInstalledCodeShowsNothing() {
        assertFalse(WhatsNewPolicy.shouldShow(0, 0, false));
        assertFalse(WhatsNewPolicy.shouldShow(0, -1, false));
    }

    @Test
    public void downgradeDoesNotShow() {
        assertFalse(WhatsNewPolicy.shouldShow(12, 11, false));
    }
}
