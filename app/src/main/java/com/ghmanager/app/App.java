package com.ghmanager.app;

import android.app.Activity;
import android.app.Application;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Android 15+ (and every app targeting API 35/36) draws edge-to-edge and the old opt-out is gone on
 * Android 16. This keeps every screen clear of the status bar, navigation bar, cutout and keyboard.
 */
public class App extends Application {

    /** Screenshots and screen recording are blocked unless the user allowed them in Settings. */
    static void applyShotPolicy(Activity a) {
        if (BuildConfig.DEBUG) return;
        if (Store.blockShots(a)) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    private static volatile Application instance;

    static Application context() {
        return instance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        // more idle sockets kept open = fewer TCP/TLS handshakes when several requests run together
        System.setProperty("http.maxConnections", "10");
        Lang.init(this);
        Mirror.load(this);
        Verify.init(this);
        CommitQueueJob.schedule(this);
        Net.init(this);
        SyncQueueJob.schedule(this);
        TextDrafts.prune(this);
        SplitSetup.init(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity a, Bundle b) {
                // the keyboard must RESIZE the screen, never pan it: panning lifts the top bar out of view
                int adjust = a.getWindow().getAttributes().softInputMode
                        & WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST;
                if (adjust == WindowManager.LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED
                        || adjust == WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN) {
                    a.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                }
                // sensitive app: no screenshots, no screen recording, no content in the recent-apps thumbnail
                applyShotPolicy(a);
            }

            @Override
            public void onActivityStarted(Activity a) {
                View root = a.getWindow().getDecorView();
                // ignore touches while another window (an overlay) covers the app: tapjacking protection
                root.setFilterTouchesWhenObscured(true);
                // Android 12+: system alert windows of other apps are hidden while this app is on screen
                if (Build.VERSION.SDK_INT >= 31) {
                    try {
                        a.getWindow().setHideOverlayWindows(true);
                    } catch (Exception ignored) {
                    }
                }
                AppLock.onStarted(a);
                OfflineBanner.attach(a);
                int barColor = Ui.color(a, R.color.bg);
                a.getWindow().setStatusBarColor(barColor);
                a.getWindow().setNavigationBarColor(Build.VERSION.SDK_INT < 27 ? 0xFF000000 : barColor);
                a.getWindow().getDecorView().setBackgroundColor(barColor);
                if (Build.VERSION.SDK_INT >= 29) a.getWindow().setNavigationBarContrastEnforced(false);
                final int side = Adaptive.sidePaddingPx(a);
                if (Build.VERSION.SDK_INT < 35) {
                    View legacy = a.findViewById(android.R.id.content);
                    if (legacy != null && side > 0) legacy.setPadding(side, legacy.getPaddingTop(), side, legacy.getPaddingBottom());
                    return;
                }
                View content = a.findViewById(android.R.id.content);
                if (content == null || content.getTag(R.id.tag_insets) != null) return;
                content.setTag(R.id.tag_insets, Boolean.TRUE);
                ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
                    Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
                    v.setPadding(Math.max(b.left, side), b.top, Math.max(b.right, side), b.bottom);
                    return WindowInsetsCompat.CONSUMED;
                });
                ViewCompat.requestApplyInsets(content);
            }

            @Override
            public void onActivityResumed(Activity a) {
                Themes.refresh(a);
                applyShotPolicy(a);
                Ui.settleHeader(a);
                // running uploads / downloads get a live progress card on every normal screen
                if (!(a instanceof LockActivity) && !(a instanceof LoginActivity) && !(a instanceof TransfersActivity)) TransferDock.resume(a);
            }

            @Override
            public void onActivityPaused(Activity a) {
                TransferDock.pause(a);
            }
            @Override
            public void onActivityStopped(Activity a) {
                AppLock.onStopped();
            }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override
            public void onActivityDestroyed(Activity a) {
                TransferDock.destroy(a);
            }
        });
    }
}
