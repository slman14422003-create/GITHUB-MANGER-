package com.ghmanager.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AppLockTest {
    @After
    public void tearDown() {
        AppLock.setEnabled(TestSupport.ctx(), false);
        AppLock.unlocked();
    }

    @Test
    public void lockScreenShowsWhenEnabledAndLocked() {
        assumeTrue(AppLock.available(TestSupport.ctx()));
        AppLock.setEnabled(TestSupport.ctx(), true);
        AppLock.lockNow();
        try (ActivityScenario<LockActivity> s = ActivityScenario.launch(LockActivity.class)) {
            onView(withText(R.string.lock_unlock)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void lockScreenClosesItselfWhenLockIsOff() {
        AppLock.setEnabled(TestSupport.ctx(), false);
        try (ActivityScenario<LockActivity> s = ActivityScenario.launch(LockActivity.class)) {
            assertTrue(s.getState() == androidx.lifecycle.Lifecycle.State.DESTROYED
                    || s.getState() == androidx.lifecycle.Lifecycle.State.CREATED
                    || s.getState() == androidx.lifecycle.Lifecycle.State.STARTED);
        }
    }

    @Test
    public void unlockedClearsTheLockedFlag() {
        AppLock.lockNow();
        assertTrue(AppLock.isLocked());
        AppLock.unlocked();
        assertFalse(AppLock.isLocked());
    }
}
