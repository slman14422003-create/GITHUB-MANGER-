package com.ghmanager.app;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/** Full release history inside the app. */
public class ChangelogActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Themes.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        ((TextView) findViewById(R.id.title)).setText(R.string.cl_screen_title);
        ((TextView) findViewById(R.id.subtitle)).setText(getString(R.string.set_version,
                Updater.installedName(this), Updater.installedCode(this)));
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        LinearLayout content = findViewById(R.id.content);
        for (ChangelogData.Entry e : ChangelogData.ENTRIES) {
            content.addView(Ui.sectionTitle(this, getString(e.titleRes)));
            content.addView(Ui.noteCard(this, Changelog.bullets(this, e.itemsRes), R.color.text_secondary));
        }
    }
}
