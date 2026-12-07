package com.ghmanager.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

public class DeepLinkActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Uri data = getIntent() == null ? null : getIntent().getData();
        DeepLinkParser.Target t = data == null ? null : DeepLinkParser.parse(data.toString());
        if (t == null) {
            browser(data);
            finish();
            return;
        }
        if (Accounts.active(this) == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        if (DeepLinks.needsLookup(t)) {
            lookup(t, data);
            return;
        }
        Intent i = DeepLinks.intent(this, t);
        if (i == null) browser(data);
        else startActivity(i);
        finish();
    }

    private void lookup(final DeepLinkParser.Target t, final Uri data) {
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            long id = 0;
            try {
                id = new GitHubApi(app).ext().releaseByTag(t.owner, t.repo, t.ref).optLong("id");
            } catch (Exception ignored) {
            }
            final long rid = id;
            runOnUiThread(() -> {
                if (rid > 0) {
                    Intent i = DeepLinks.intent(this, new DeepLinkParser.Target(DeepLinkParser.RELEASE, t.owner, t.repo, "", "", rid, 0));
                    if (i != null) startActivity(i);
                } else {
                    android.widget.Toast.makeText(this, R.string.dl_release_fail, android.widget.Toast.LENGTH_SHORT).show();
                    browser(data);
                }
                finish();
            });
        }).start();
    }

    private void browser(Uri data) {
        if (data == null) return;
        Intent b = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER);
        b.setData(data);
        b.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(b);
        } catch (ActivityNotFoundException ignored) {
        }
    }
}
