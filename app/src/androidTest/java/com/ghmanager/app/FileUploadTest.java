package com.ghmanager.app;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.not;

import android.content.Intent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;

@RunWith(AndroidJUnit4.class)
public class FileUploadTest {
    private File dir;

    @Before
    public void setUp() throws Exception {
        File base = TestSupport.ctx().getExternalFilesDir(null);
        if (base == null) base = TestSupport.ctx().getFilesDir();
        dir = new File(base, "upload_test");
        dir.mkdirs();
        try (FileOutputStream os = new FileOutputStream(new File(dir, "sample.txt"))) {
            os.write("hello".getBytes("UTF-8"));
        }
    }

    @After
    public void tearDown() {
        File[] f = dir.listFiles();
        if (f != null) for (File x : f) x.delete();
        dir.delete();
    }

    @Test
    public void uploadButtonEnablesOnlyAfterSelectingAFile() {
        Intent i = new Intent(TestSupport.ctx(), FileManagerActivity.class)
                .putExtra("path", dir.getAbsolutePath())
                .putExtra("pick", "files");
        try (ActivityScenario<FileManagerActivity> s = ActivityScenario.launch(i)) {
            onView(withId(R.id.pickGo)).check(matches(not(isEnabled())));
            onView(withText("sample.txt")).check(matches(isDisplayed())).perform(click());
            onView(withId(R.id.pickGo)).check(matches(isEnabled()));
        }
    }
}
