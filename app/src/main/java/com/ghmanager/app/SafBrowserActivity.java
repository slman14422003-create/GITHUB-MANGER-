package com.ghmanager.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Browses folders the user granted through the system folder picker (no broad storage permission). */
public class SafBrowserActivity extends AppCompatActivity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private LinearLayout content;
    private TextView title;
    private TextView subtitle;
    private ActivityResultLauncher<Uri> picker;
    private Uri tree;
    private final List<String> stack = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Themes.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        title = findViewById(R.id.title);
        subtitle = findViewById(R.id.subtitle);
        content = findViewById(R.id.content);
        title.setText(R.string.saf_title);
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        ImageButton add = findViewById(R.id.btnA1);
        add.setImageResource(R.drawable.ic_add);
        add.setContentDescription(getString(R.string.saf_add_folder));
        add.setVisibility(View.VISIBLE);
        add.setOnClickListener(v -> launchPicker());
        ImageButton mk = findViewById(R.id.btnA2);
        mk.setImageResource(R.drawable.ic_folder);
        mk.setContentDescription(getString(R.string.saf_new_folder));
        mk.setVisibility(View.VISIBLE);
        mk.setOnClickListener(v -> newFolder());

        picker = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri == null) {
                render();
                return;
            }
            if (SafStorage.grant(this, uri)) {
                tree = uri;
                stack.clear();
                stack.add(SafStorage.rootId(uri));
            } else {
                Toast.makeText(this, R.string.saf_grant_failed, Toast.LENGTH_LONG).show();
            }
            render();
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (stack.size() > 1) {
                    stack.remove(stack.size() - 1);
                    render();
                } else if (tree != null) {
                    tree = null;
                    stack.clear();
                    render();
                } else {
                    finish();
                }
            }
        });

        if (SafStorage.trees(this).isEmpty() || getIntent().getBooleanExtra("pick", false)) {
            getIntent().removeExtra("pick");
            if (savedInstanceState == null) launchPicker();
        }
        render();
    }

    private void launchPicker() {
        try {
            picker.launch(null);
        } catch (Exception e) {
            Toast.makeText(this, R.string.saf_no_picker, Toast.LENGTH_LONG).show();
        }
    }

    private String currentId() {
        return stack.get(stack.size() - 1);
    }

    private void render() {
        content.removeAllViews();
        if (tree == null) {
            renderRoots();
            return;
        }
        title.setText(SafStorage.treeLabel(tree));
        subtitle.setText(SafTrees.labelOf(currentId()));
        final Uri t = tree;
        final String parent = currentId();
        io.execute(() -> {
            final List<SafStorage.Doc> docs = SafStorage.list(this, t, parent);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || tree != t || !parent.equals(currentId())) return;
                bindDocs(docs);
            });
        });
    }

    private void renderRoots() {
        title.setText(R.string.saf_title);
        subtitle.setText(R.string.saf_subtitle);
        content.addView(Ui.body(this, getString(R.string.saf_intro), 14, R.color.text_secondary));
        List<Uri> trees = SafStorage.trees(this);
        for (final Uri u : trees) {
            Row r = new Row(R.drawable.ic_folder, true, SafStorage.treeLabel(u),
                    getString(R.string.saf_granted_sub), false, true);
            content.addView(Ui.rowView(this, content, r, v -> {
                tree = u;
                stack.clear();
                stack.add(SafStorage.rootId(u));
                render();
            }));
        }
        if (trees.isEmpty()) {
            content.addView(Ui.rowView(this, content, new Row(R.drawable.ic_add, true,
                    getString(R.string.saf_add_folder), null, false, true), v -> launchPicker()));
        }
        final Ui.Toggle all = Ui.toggle(this, content, R.string.saf_all_files, R.string.saf_all_files_sub,
                Store.allFilesMode(this));
        all.onChange((b, on) -> {
            if (on && !Perms.allFilesDeclared(this)) {
                Store.setAllFilesMode(this, false);
                Toast.makeText(this, R.string.saf_all_unavailable, Toast.LENGTH_LONG).show();
                render();
                return;
            }
            Store.setAllFilesMode(this, on);
            if (on && !Perms.hasAllFiles(this)) Perms.openAllFilesScreen(this);
        });
        content.addView(all.view);
        if (!trees.isEmpty()) {
            content.addView(Ui.sectionTitle(this, getString(R.string.saf_manage)));
            for (final Uri u : trees) {
                Row r = new Row(R.drawable.ic_cancel, true,
                        getString(R.string.saf_revoke, SafStorage.treeLabel(u)), null, false, false);
                content.addView(Ui.rowView(this, content, r, v -> {
                    SafStorage.revoke(this, u.toString());
                    render();
                }));
            }
        }
    }

    private void bindDocs(List<SafStorage.Doc> docs) {
        content.removeAllViews();
        if (docs.isEmpty()) {
            content.addView(Ui.body(this, getString(R.string.saf_empty), 14, R.color.text_secondary));
            return;
        }
        for (final SafStorage.Doc d : docs) {
            String sub = d.dir ? null : Fmt.size(d.size);
            Row r = new Row(d.dir ? R.drawable.ic_folder : R.drawable.ic_file, true, d.name, sub, false, d.dir);
            content.addView(Ui.rowView(this, content, r, v -> {
                if (d.dir) {
                    stack.add(d.id);
                    render();
                } else {
                    fileMenu(d);
                }
            }));
        }
    }

    private void fileMenu(final SafStorage.Doc d) {
        new Dlg(this)
                .setTitle(d.name)
                .setItems(new CharSequence[]{getString(R.string.saf_copy_to_app), getString(R.string.saf_delete)},
                        (dlg, which) -> {
                            if (which == 0) copyToApp(d);
                            else confirmDelete(d);
                        })
                .show();
    }

    private void copyToApp(final SafStorage.Doc d) {
        io.execute(() -> {
            try {
                File cached = SafStorage.toCache(this, d);
                File dir = getExternalFilesDir(null);
                if (dir == null) dir = getFilesDir();
                File target = new File(dir, "imported");
                if (!target.exists() && !target.mkdirs()) throw new java.io.IOException("mkdir");
                File dest = new File(target, cached.getName());
                if (!cached.renameTo(dest)) {
                    try (java.io.InputStream in = new java.io.FileInputStream(cached);
                         java.io.OutputStream out = new java.io.FileOutputStream(dest)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    }
                    //noinspection ResultOfMethodCallIgnored
                    cached.delete();
                }
                final String path = target.getAbsolutePath();
                runOnUiThread(() -> startActivity(new Intent(this, FileManagerActivity.class)
                        .putExtra("path", path)));
            } catch (Exception e) {
                final String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.saf_copy_failed, m),
                        Toast.LENGTH_LONG).show());
            }
        });
    }

    private void confirmDelete(final SafStorage.Doc d) {
        new Dlg(this).danger()
                .setTitle(R.string.saf_delete)
                .setMessage(getString(R.string.saf_delete_msg, d.name))
                .setPositiveButton(R.string.delete, (dlg, w) -> io.execute(() -> {
                    try {
                        SafStorage.delete(this, d.uri);
                        runOnUiThread(this::render);
                    } catch (Exception e) {
                        final String m = e.getMessage() == null ? "" : e.getMessage();
                        runOnUiThread(() -> Toast.makeText(this, getString(R.string.saf_delete_failed, m),
                                Toast.LENGTH_LONG).show());
                    }
                }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void newFolder() {
        if (tree == null) return;
        final EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setContentDescription(getString(R.string.saf_new_folder));
        new Dlg(this)
                .setTitle(R.string.saf_new_folder)
                .setView(in)
                .setPositiveButton(android.R.string.ok, (dlg, w) -> {
                    final String name = in.getText().toString().trim();
                    if (name.isEmpty()) return;
                    final Uri t = tree;
                    final String parent = currentId();
                    io.execute(() -> {
                        try {
                            SafStorage.createDir(this, t, parent, name);
                        } catch (Exception ignored) {
                            runOnUiThread(() -> Toast.makeText(this, R.string.saf_create_failed,
                                    Toast.LENGTH_LONG).show());
                        }
                        runOnUiThread(this::render);
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
        SafStorage.clearCache(this);
    }
}
