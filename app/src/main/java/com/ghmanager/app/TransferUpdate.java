package com.ghmanager.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.nio.channels.Channels;
import java.security.MessageDigest;
import java.util.Locale;

final class TransferUpdate {
    private TransferUpdate() {
    }

    static File updateApkFile(Context c) {
        return new File(new File(c.getCacheDir(), "apk"), "update.apk");
    }

    static Transfers.Task updateDownload(final GitHubApi api, final String owner, final String repo,
                                                final Updater.Info in) {
        return job -> {
            File apk = updateApkFile(job.app);
            File dir = apk.getParentFile();
            if (dir != null && !dir.exists())
                dir.mkdirs();
            File[] old = dir == null ? null : dir.listFiles();
            if (old != null) for (File o : old)
                o.delete();
            job.progress(job.app.getString(R.string.tr_connecting), 0, 0);
            HttpURLConnection c = api.openDownload(api.assetPath(owner, repo, in.assetId), "application/octet-stream");
            try {
                long total = c.getContentLengthLong();
                if (total <= 0) total = in.assetSize;
                InputStream is = c.getInputStream();
                RandomAccessFile raf = new RandomAccessFile(apk, "rw");
                try {
                    TransferTasks.reserve(job, apk, raf, total);
                    long written = GitHubApi.copy(is, Channels.newOutputStream(raf.getChannel()), total,
                            (done, tot) -> {
                                job.progressBytes(in.assetName, done, tot);
                                job.check();
                            });
                    raf.setLength(written);
                } catch (RuntimeException | IOException e) {
                    try {
                        raf.close();
                    } catch (Exception ignored) {
                    }
                    apk.delete();
                    throw e;
                } finally {
                    try {
                        raf.close();
                    } catch (Exception ignored) {
                    }
                    try {
                        is.close();
                    } catch (Exception ignored) {
                    }
                }
            } finally {
                c.disconnect();
            }
            if (in.assetSize > 0 && apk.length() != in.assetSize) {
                apk.delete();
                throw new IOException(job.app.getString(R.string.upd_size_bad));
            }
            if (!in.sha256.isEmpty()) {
                job.progress(job.app.getString(R.string.upd_verifying), 0, 0);
                String got = sha256Hex(apk);
                if (!got.equalsIgnoreCase(in.sha256)) {
                    apk.delete();
                    throw new IOException(job.app.getString(R.string.upd_hash_bad));
                }
            }
            // the update must be signed by the same key as the installed app
            if (!Integrity.sameSigner(job.app, apk)) {
                apk.delete();
                throw new IOException(job.app.getString(R.string.upd_sig_bad));
            }
            job.openIntent = installIntent(job.app, apk);
            job.message = job.app.getString(R.string.tr_tap_install);
        };
    }

    static String sha256Hex(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new java.io.FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format(Locale.US, "%02x", b & 0xff));
        return sb.toString();
    }

    /** Intent that opens the system installer for an APK (usable from a notification). */
    static Intent installIntent(Context c, File apk) {
        Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".files", apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }
}
