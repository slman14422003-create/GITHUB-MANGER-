package com.ghmanager.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class BackupActivity extends BaseRepoActivity {
    private static final int MAX_BYTES = 300 * 1024;
    private LinearLayout content;
    private ActivityResultLauncher<String> createLauncher;
    private ActivityResultLauncher<String[]> openLauncher;
    private char[] pendingPassword;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_detail);
        bindHeader(getString(R.string.bk_title), null);
        content = findViewById(R.id.content);
        btnRefresh.setVisibility(android.view.View.GONE);
        createLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("application/octet-stream"), this::doExport);
        openLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::askImportPassword);
        content.addView(Ui.rowView(this, content, new Row(R.drawable.ic_upload, true, getString(R.string.bk_export), getString(R.string.bk_export_sub), false, true), v -> askExportPassword()));
        content.addView(Ui.rowView(this, content, new Row(R.drawable.ic_download, true, getString(R.string.bk_import), getString(R.string.bk_import_sub), false, true), v -> openLauncher.launch(new String[]{"*/*"})));
        content.addView(Ui.rowView(this, content, new Row(R.drawable.ic_info, false, getString(R.string.bk_note), null, false, false), null));
    }

    private SharedPreferences prefs() {
        return getApplicationContext().getSharedPreferences("gh", Context.MODE_PRIVATE);
    }

    private void askExportPassword() {
        LinearLayout box = Ui.box(this);
        final EditText p1 = Ui.edit(this, getString(R.string.bk_password), null);
        final EditText p2 = Ui.edit(this, getString(R.string.bk_password2), null);
        p1.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        p2.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(p1);
        box.addView(p2);
        new Dlg(this).setTitle(R.string.bk_export).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String a = p1.getText().toString();
                    String c = p2.getText().toString();
                    if (a.length() < 8) {
                        toast(R.string.bk_pw_short);
                        Dlg.stay(d);
                        return;
                    }
                    if (!a.equals(c)) {
                        toast(R.string.bk_pw_mismatch);
                        Dlg.stay(d);
                        return;
                    }
                    pendingPassword = a.toCharArray();
                    createLauncher.launch(getString(R.string.bk_file_name));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void doExport(final Uri uri) {
        final char[] pw = pendingPassword;
        pendingPassword = null;
        if (uri == null || pw == null) return;
        showProgress(getString(R.string.bk_working));
        bg(() -> {
            try {
                Map<String, ?> all = prefs().getAll();
                byte[] plain = SettingsBackup.serialize(all).getBytes(StandardCharsets.UTF_8);
                byte[] enc = BackupCrypto.encrypt(plain, pw);
                try (OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                    if (out == null) throw new java.io.IOException("open");
                    out.write(enc);
                }
                post(() -> {
                    hideProgress();
                    toast(R.string.bk_exported);
                });
            } catch (Exception e) {
                post(this::hideProgress);
                throw e;
            } finally {
                java.util.Arrays.fill(pw, '\0');
            }
        });
    }

    private void askImportPassword(final Uri uri) {
        if (uri == null) return;
        LinearLayout box = Ui.box(this);
        final EditText p1 = Ui.edit(this, getString(R.string.bk_password), null);
        p1.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(p1);
        new Dlg(this).setTitle(R.string.bk_import).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String a = p1.getText().toString();
                    if (a.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    doImport(uri, a.toCharArray());
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void doImport(final Uri uri, final char[] pw) {
        showProgress(getString(R.string.bk_working));
        bg(() -> {
            Map<String, Object> parsed = null;
            try {
                byte[] data;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new java.io.IOException("open");
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (bo.size() + n > MAX_BYTES) throw new java.io.IOException("big");
                        bo.write(buf, 0, n);
                    }
                    data = bo.toByteArray();
                }
                byte[] plain = BackupCrypto.decrypt(data, pw);
                parsed = SettingsBackup.parse(new String(plain, StandardCharsets.UTF_8));
            } catch (Exception e) {
                parsed = null;
            } finally {
                java.util.Arrays.fill(pw, '\0');
            }
            final Map<String, Object> result = parsed;
            post(() -> {
                hideProgress();
                if (result == null) {
                    toast(R.string.bk_bad);
                    return;
                }
                if (result.isEmpty()) {
                    toast(R.string.bk_empty);
                    return;
                }
                SharedPreferences.Editor e = prefs().edit();
                for (Map.Entry<String, Object> en : result.entrySet()) {
                    Object v = en.getValue();
                    if (!SettingsBackup.valid(en.getKey(), v)) continue;
                    if (v instanceof Boolean) e.putBoolean(en.getKey(), (Boolean) v);
                    else if (v instanceof Integer) e.putInt(en.getKey(), (Integer) v);
                    else if (v instanceof String) e.putString(en.getKey(), (String) v);
                }
                e.apply();
                toast(getString(R.string.bk_imported, String.valueOf(result.size())));
                recreate();
            });
        });
    }
}
