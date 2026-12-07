package com.ghmanager.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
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
public class LoginFlowTest {
    @Before
    public void setUp() {
        TestSupport.signedOut();
    }

    @After
    public void tearDown() {
        TestSupport.signedOut();
    }

    @Test
    public void loginScreenShowsTitleAndTokenPanelToggles() {
        try (ActivityScenario<LoginActivity> s = ActivityScenario.launch(LoginActivity.class)) {
            onView(withId(R.id.loginTitle)).check(matches(isDisplayed()));
            onView(withId(R.id.tokenToggle)).perform(click());
            onView(withId(R.id.tokenPanel)).check(matches(isDisplayed()));
            onView(withId(R.id.token)).perform(replaceText("ghp_invalid"), closeSoftKeyboard());
            onView(withId(R.id.token)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void screenSurvivesRotation() {
        try (ActivityScenario<LoginActivity> s = ActivityScenario.launch(LoginActivity.class)) {
            s.recreate();
            onView(withId(R.id.loginTitle)).check(matches(isDisplayed()));
        }
    }
}
