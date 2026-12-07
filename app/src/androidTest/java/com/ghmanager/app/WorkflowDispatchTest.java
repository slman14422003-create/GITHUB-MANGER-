package com.ghmanager.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import android.content.Intent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class WorkflowDispatchTest {
    private static final String YAML = "on:\n  workflow_dispatch:\n    inputs:\n      environment:\n"
            + "        description: Target\n        required: false\n        default: staging\n";

    @Test
    public void dialogShowsOneFieldPerDeclaredInput() {
        Intent i = new Intent(TestSupport.ctx(), PermissionsActivity.class);
        try (ActivityScenario<PermissionsActivity> s = ActivityScenario.launch(i)) {
            s.onActivity(a -> DispatchDialog.show(a, "Run", "main", YAML, null,
                    (ref, inputs, semo) -> { }, () -> { }));
            onView(withText("environment")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.run)).inRoot(isDialog()).check(matches(isDisplayed()));
        }
    }

    @Test
    public void runnerReceivesTheBranchAndInputs() throws Exception {
        final String[] got = new String[1];
        Intent i = new Intent(TestSupport.ctx(), PermissionsActivity.class);
        try (ActivityScenario<PermissionsActivity> s = ActivityScenario.launch(i)) {
            s.onActivity(a -> DispatchDialog.show(a, "Run", "main", YAML, null,
                    (ref, inputs, semo) -> got[0] = ref + ":" + inputs.optString("environment"), () -> { }));
            onView(withText(R.string.run)).inRoot(isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click());
            Thread.sleep(1500);
        }
        org.junit.Assert.assertEquals("main:staging", got[0]);
    }
}
