package com.ghmanager.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

final class OfflineBanner {
    private OfflineBanner() {
    }

    private static final String TAG = "offline_banner";

    static void attach(final Activity a) {
        if (a instanceof LockActivity || a instanceof LoginActivity || a instanceof SyncQueueActivity) return;
        ViewGroup content = a.findViewById(android.R.id.content);
        if (!(content instanceof FrameLayout) || content.findViewWithTag(TAG) != null) return;
        final TextView t = new TextView(a);
        t.setTag(TAG);
        t.setTextSize(13);
        t.setTextColor(Ui.color(a, R.color.text_primary));
        t.setGravity(Gravity.CENTER);
        int ph = Ui.dp(a, 14);
        int pv = Ui.dp(a, 7);
        t.setPadding(ph, pv, ph, pv);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.color(a, R.color.surface_high));
        bg.setStroke(Ui.dp(a, 1), Ui.color(a, R.color.stroke));
        bg.setCornerRadius(Ui.dp(a, 18));
        t.setBackground(bg);
        t.setElevation(Ui.dp(a, 8));
        t.setVisibility(View.GONE);
        t.setOnClickListener(v -> a.startActivity(new Intent(a, SyncQueueActivity.class)));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = Ui.dp(a, content.getTag(R.id.tag_nav) != null ? 76 : 12);
        content.addView(t, lp);
        final Runnable[] self = new Runnable[1];
        self[0] = () -> {
            if (a.isFinishing() || a.isDestroyed()) {
                Net.unlisten(self[0]);
                SyncQueue.unlisten(self[0]);
                return;
            }
            update(a, t);
        };
        Net.listen(self[0]);
        SyncQueue.listen(self[0]);
        update(a, t);
    }

    private static void update(Activity a, TextView t) {
        final int pending = SyncQueue.count(a);
        boolean off = !Net.online();
        if (!off && pending == 0) {
            t.setVisibility(View.GONE);
            return;
        }
        String s = off ? a.getString(R.string.ofl_banner) : a.getString(R.string.ofl_pending_only, pending);
        if (off && pending > 0) s = s + " · " + a.getString(R.string.ofl_pending, pending);
        t.setText(s);
        t.setVisibility(View.VISIBLE);
    }
}
