package com.ghmanager.app;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;

/** One place for every permission the app needs: all-files access and installing APKs. */
public final class Perms {
    public static final int REQ_STORAGE = 4021;

    private Perms() {
    }

    // ------------------------------------------------------------------ storage

    /** True when the build declares the all-files permission (optional build flavour). */
    public static boolean allFilesDeclared(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(),
                    PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions == null) return false;
            for (String p : pi.requestedPermissions) {
                if ("android.permission.MANAGE_EXTERNAL_STORAGE".equals(p)) return true;
            }
        } catch (Exception ignored) {
            return false;
        }
        return false;
    }

    /** All-files access is used only when the user turned the switch on and the system granted it. */
    public static boolean hasAllFiles(Context c) {
        if (!Store.allFilesMode(c)) return false;
        return systemAllFiles(c);
    }

    private static boolean systemAllFiles(Context c) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!allFilesDeclared(c)) return false;
            return Environment.isExternalStorageManager();
        }
        return ContextCompat.checkSelfPermission(c, Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(c, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Entry point for "give the app file access": offers the folder picker (recommended) and, only
     * when this build supports it, the optional all-files mode.
     */
    public static void requestAllFiles(final Activity a) {
        if (allFilesDeclared(a)) {
            Store.setAllFilesMode(a, true);
            openAllFilesScreen(a);
            return;
        }
        Dlg d = new Dlg(a);
        d.setTitle(R.string.saf_choose_title);
        d.setMessage(allFilesDeclared(a) ? R.string.saf_choose_msg_full : R.string.saf_choose_msg);
        d.setPositiveButton(R.string.saf_pick_folder, (x, w) ->
                a.startActivity(new Intent(a, SafBrowserActivity.class).putExtra("pick", true)));
        if (allFilesDeclared(a)) {
            d.setNeutralButton(R.string.saf_enable_all, (x, w) -> {
                Store.setAllFilesMode(a, true);
                openAllFilesScreen(a);
            });
        }
        d.setNegativeButton(R.string.cancel, null);
        d.show();
    }

    public static boolean autoSaveBlocked(Context c) {
        return allFilesDeclared(c) && !hasAllFiles(c);
    }

    public static void askAutoSave(final Activity a, final Runnable chooseOnce) {
        Dlg d = new Dlg(a);
        d.setTitle(R.string.autosave_title);
        d.setMessage(R.string.autosave_msg);
        d.setPositiveButton(R.string.autosave_allow, (x, w) -> {
            Store.setAllFilesMode(a, true);
            openAllFilesScreen(a);
        });
        d.setNeutralButton(R.string.autosave_choose, (x, w) -> chooseOnce.run());
        d.setNegativeButton(R.string.cancel, null);
        d.show();
    }

    /** Opens the right system screen (or dialog) to grant all-files access. */
    public static void openAllFilesScreen(Activity a) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + a.getPackageName()));
                a.startActivity(i);
                return;
            } catch (Exception ignored) {
            }
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                return;
            } catch (Exception ignored) {
            }
            openAppSettings(a);
        } else {
            ActivityCompat.requestPermissions(a, new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
        }
    }

    // ------------------------------------------------------------------ notifications (transfer progress)

    public static final int REQ_NOTIF = 4022;

    /** Android 13+: asks once so the progress of background transfers is visible. Transfers run either way. */
    public static void ensureNotifications(Activity a) {
        if (Build.VERSION.SDK_INT < 33) return;
        if (ContextCompat.checkSelfPermission(a, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        android.content.SharedPreferences sp = a.getSharedPreferences("gh", Context.MODE_PRIVATE);
        if (sp.getBoolean("upd_notif_asked", false)) return;
        sp.edit().putBoolean("upd_notif_asked", true).apply();
        try {
            ActivityCompat.requestPermissions(a, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ install unknown apps

    public static boolean canInstall(Context c) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return c.getPackageManager().canRequestPackageInstalls();
        }
        return true;
    }

    public static void requestInstall(Activity a) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName())));
                return;
            } catch (Exception ignored) {
            }
        }
        openAppSettings(a);
    }

    public static void openAppSettings(Activity a) {
        try {
            a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + a.getPackageName())));
        } catch (Exception ignored) {
        }
    }

    /**
     * Installs an APK file. When the "install unknown apps" permission is missing, explains why and
     * sends the user to the exact system screen instead of silently failing.
     */
    /** Hands an APK to another app (installer, file manager) without needing the install permission. */
    public static void shareApk(final Activity a, final File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", apk);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/vnd.android.package-archive");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(i, a.getString(R.string.apk_share_title)));
        } catch (Exception e) {
            android.widget.Toast.makeText(a, R.string.install_failed, android.widget.Toast.LENGTH_LONG).show();
        }
    }

    /** The only place that installs an APK itself: the in-app updater. */
    public static void installUpdate(final Activity a, final File apk) {
        if (!canInstall(a)) {
            new Dlg(a)
                    .setTitle(R.string.perm_install_title)
                    .setMessage(R.string.perm_install_dialog)
                    .setPositiveButton(R.string.perm_open_settings, (d, w) -> requestInstall(a))
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }
        if (!Integrity.safeToInstall(a, apk)) {
            android.widget.Toast.makeText(a, R.string.install_rejected, android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(i);
        } catch (Exception e) {
            android.widget.Toast.makeText(a, R.string.install_failed, android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
