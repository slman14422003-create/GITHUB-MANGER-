package com.ghmanager.app;

import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;

import android.content.Context;
import android.view.View;

import androidx.test.platform.app.InstrumentationRegistry;

import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;

final class TestSupport {
    private TestSupport() {
    }

    static Context ctx() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    static void signedIn() {
        Store.setToken(ctx(), "ghp_instrumented_test_token");
    }

    static void signedOut() {
        Store.clear(ctx());
    }

    static Matcher<View> hasDescription() {
        return new TypeSafeMatcher<View>() {
            @Override
            protected boolean matchesSafely(View v) {
                CharSequence d = v.getContentDescription();
                return d != null && d.toString().trim().length() > 0;
            }

            @Override
            public void describeTo(Description d) {
                d.appendText("has a non-empty contentDescription");
            }
        };
    }
}
