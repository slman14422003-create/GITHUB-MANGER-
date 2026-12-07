package com.ghmanager.app;

import android.app.Activity;
import android.content.Intent;

/** "What's new" sheet: shown once after each update and reachable from Settings, About. */
final class Changelog {
    private Changelog() {
    }

    static boolean freshInstall(Activity a) {
        try {
            android.content.pm.PackageInfo pi = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            return pi.firstInstallTime == pi.lastUpdateTime;
        } catch (Exception e) {
            return false;
        }
    }

    static void maybeShow(Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        long code = Updater.installedCode(a);
        long seen = Store.whatsNewSeen(a);
        boolean fresh = freshInstall(a);
        if (WhatsNewPolicy.markSilently(seen, code, fresh)) {
            Store.setWhatsNewSeen(a, code);
            return;
        }
        if (!WhatsNewPolicy.shouldShow(seen, code, fresh)) return;
        Store.setWhatsNewSeen(a, code);
        show(a);
    }

    static String bullets(Activity a, int arrayRes) {
        StringBuilder sb = new StringBuilder();
        for (String s : a.getResources().getStringArray(arrayRes)) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("• ").append(s);
        }
        return sb.toString();
    }

    static void show(final Activity a) {
        String name = Updater.installedName(a);
        new Dlg(a)
                .sheet()
                .setTitle(a.getString(R.string.whatsnew_title, name))
                .setMessage(bullets(a, ChangelogData.ENTRIES[0].itemsRes))
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.cl_full, (d, w) -> a.startActivity(new Intent(a, ChangelogActivity.class)))
                .show();
    }
}
