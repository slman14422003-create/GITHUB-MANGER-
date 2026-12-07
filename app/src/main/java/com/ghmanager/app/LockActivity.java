package com.ghmanager.app;

import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen lock that asks for the phone's screen lock before the app can be used. */
public class LockActivity extends androidx.appcompat.app.AppCompatActivity {
    private static final int REQ = 77;
    private boolean asking = false;
    /** the user dismissed the system prompt: wait for the Unlock button instead of asking again in a loop */
    private boolean dismissed = false;

    @Override
    protected void onCreate(Bundle b) {
        Themes.apply(this);
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.color(this, R.color.bg));
        int p = Ui.dp(this, 32);
        root.setPadding(p, p, p, p);

        ImageView icon = new ImageView(this);
        icon.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setImageResource(R.drawable.ic_lock);
        icon.setColorFilter(Ui.color(this, R.color.accent_text));
        root.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));

        TextView t = new TextView(this);
        t.setText(R.string.lock_title);
        t.setTextColor(Ui.color(this, R.color.text_primary));
        t.setTextSize(22);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 20));
        root.addView(t);

        Button unlock = Ui.button(this, R.string.lock_unlock, true);
        unlock.setOnClickListener(v -> {
            dismissed = false;
            ask();
        });
        root.addView(unlock, new LinearLayout.LayoutParams(Ui.dp(this, 220),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        // Android 16 no longer calls onBackPressed(); without this callback Back would close the lock
        // screen and show the app behind it without any unlock.
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> moveTaskToBack(true));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!AppLock.isLocked() || !AppLock.enabled(this) || !AppLock.available(this)) {
            finish();
            return;
        }
        if (!asking && !dismissed) ask();
    }

    private void ask() {
        if (Biometric.available(this)) {
            asking = true;
            Biometric.prompt(this, getString(R.string.app_name), getString(R.string.bio_hint), new Biometric.Result() {
                @Override
                public void ok() {
                    asking = false;
                    AppLock.unlocked();
                    finish();
                }

                @Override
                public void cancelled() {
                    asking = false;
                    dismissed = true;
                }

                @Override
                public void unavailable() {
                    asking = false;
                    legacy();
                }
            });
            return;
        }
        legacy();
    }

    private void legacy() {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km == null) return;
        Intent i = km.createConfirmDeviceCredentialIntent(getString(R.string.app_name),
                getString(R.string.lock_title));
        if (i == null) {
            AppLock.unlocked();
            finish();
            return;
        }
        asking = true;
        startActivityForResult(i, REQ);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        asking = false;
        if (req == REQ && res != RESULT_OK) dismissed = true;
        if (req == REQ && res == RESULT_OK) {
            AppLock.unlocked();
            finish();
        }
    }

    /** Back must not reveal the app behind the lock: send the whole task to the background. */
    @Override
    public void onBackPressed() {
        moveTaskToBack(true);
    }
}
