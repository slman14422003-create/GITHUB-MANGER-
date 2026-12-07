package com.ghmanager.app;

import java.util.List;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Shared plumbing for every repository screen: API client, threading, dialogs, downloads. */
final class RepoApkInstall {
    private final BaseRepoActivity h;

    RepoApkInstall(BaseRepoActivity host) {
        this.h = host;
    }

    void offerInstall(final java.io.File apkFile) {
        new Dlg(h)
                .setTitle(R.string.saved)
                .setMessage(R.string.install_apk_msg)
                .setPositiveButton(R.string.install_now, (d, w) -> installApk(apkFile))
                .setNegativeButton(R.string.install_later, null)
                .show();
    }

    /**
     * Copies the saved APK to the app cache and installs it through a FileProvider URI. Installing
     * straight from a Storage-Access-Framework URI fails on many devices ("parse error"), and the
     * "install unknown apps" permission is checked first so the user is sent to the right screen.
     */
    private void installApk(final java.io.File saved) {
        h.showProgress(h.getString(R.string.preparing));
        h.bg(() -> {
            java.io.File dir = new java.io.File(h.getCacheDir(), "apk");
            if (!dir.exists()) dir.mkdirs();
            java.io.File[] old = dir.listFiles();
            if (old != null) for (java.io.File o : old) o.delete();
            final java.io.File apk = new java.io.File(dir, "install.apk");
            try (InputStream in = new java.io.FileInputStream(saved);
                 OutputStream out = new java.io.FileOutputStream(apk)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            }
            h.post(() -> {
                h.hideProgress();
                Perms.shareApk(h, apk);
            });
        });
    }
}
