package com.ghmanager.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class RepoListTest {
    @Before
    public void setUp() {
        TestSupport.signedIn();
    }

    @After
    public void tearDown() {
        TestSupport.signedOut();
    }

    @Test
    public void headerButtonsAreDescribedForScreenReaders() {
        try (ActivityScenario<ReposActivity> s = ActivityScenario.launch(ReposActivity.class)) {
            int[] ids = {R.id.btnSearch, R.id.btnNew, R.id.btnRefresh, R.id.btnCleanup};
            for (int id : ids) onView(withId(id)).check(matches(TestSupport.hasDescription()));
        }
    }

    @Test
    public void listContainerIsShownAndSurvivesRecreate() {
        try (ActivityScenario<ReposActivity> s = ActivityScenario.launch(ReposActivity.class)) {
            onView(withId(R.id.list)).check(matches(isDisplayed()));
            s.recreate();
            onView(withId(R.id.list)).check(matches(isDisplayed()));
        }
    }
}
