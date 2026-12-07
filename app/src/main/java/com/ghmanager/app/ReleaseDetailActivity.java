package com.ghmanager.app;

import android.content.ContentResolver;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** One release: notes, assets (download / upload / delete), publish, edit, delete. */
public class ReleaseDetailActivity extends BaseRepoActivity {
    private long releaseId;
    private JSONObject rel;
    private LinearLayout content;
    private ActivityResultLauncher<Intent> pickFiles;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        releaseId = getIntent().getLongExtra("releaseId", 0);
        bindHeader(getString(R.string.release), repo);
        content = findViewById(R.id.content);
        // files are chosen in the app's own file manager
        pickFiles = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
            Intent d = res.getData();
            if (res.getResultCode() != RESULT_OK || d == null) return;
            ArrayList<String> paths = d.getStringArrayListExtra("paths");
            if (paths == null || paths.isEmpty()) return;
            List<Uri> uris = new ArrayList<>();
            for (String p : paths) uris.add(Uri.fromFile(new java.io.File(p)));
            uploadFiles(uris);
        });
        btnRefresh.setOnClickListener(v -> load());
        action(btnA1, R.drawable.ic_open, R.string.open_in_github, v -> {
            if (rel != null) openUrl(Fmt.s(rel, "html_url"));
        });
        action(btnA2, R.drawable.ic_more, R.string.more, v -> moreMenu());
        load();
    }

    @Override
    protected void onAccessChanged() {
        if (rel != null) render();
    }

    private void load() {
        loading(true);
        io.execute(() -> {
            try {
                final JSONObject r = api.getRelease(owner, repo, releaseId);
                post(() -> {
                    loading(false);
                    rel = r;
                    render();
                });
            } catch (Exception e) {
                fail(e);
            }
        });
    }

    private void render() {
        if (rel == null) return;
        content.removeAllViews();
        String name = Fmt.s(rel, "name");
        final String tag = Fmt.s(rel, "tag_name");
        titleView.setText(name.isEmpty() ? tag : name);
        setSubtitle(tag);

        TextView t = Ui.body(this, name.isEmpty() ? tag : name, 18, R.color.text_primary);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(t);

        StringBuilder meta = new StringBuilder(tag);
        String target = Fmt.s(rel, "target_commitish");
        if (!target.isEmpty()) meta.append(" · ").append(target);
        JSONObject author = rel.optJSONObject("author");
        if (author != null) meta.append(" · ").append(author.optString("login"));
        String date = Fmt.date(Fmt.s(rel, rel.isNull("published_at") ? "created_at" : "published_at"));
        if (!date.isEmpty()) meta.append("\n").append(date);
        if (rel.optBoolean("draft")) meta.append("\n").append(getString(R.string.draft));
        else if (rel.optBoolean("prerelease")) meta.append("\n").append(getString(R.string.prerelease));
        content.addView(Ui.body(this, meta.toString(), 13, R.color.text_secondary));

        if (canWrite) {
            LinearLayout buttons = new LinearLayout(this);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), 0);
            if (rel.optBoolean("draft")) {
                Button publish = Ui.button(this, R.string.publish, true);
                publish.setOnClickListener(v -> patch("draft", false));
                buttons.addView(publish, weighted());
            }
            Button edit = Ui.button(this, R.string.edit, false);
            edit.setOnClickListener(v -> editDialog());
            buttons.addView(edit, weighted());
            content.addView(buttons);
        }

        String body = Fmt.s(rel, "body");
        content.addView(Ui.sectionTitle(this, getString(R.string.release_notes)));
        content.addView(Ui.body(this, body.isEmpty() ? getString(R.string.no_notes) : body, 14,
                body.isEmpty() ? R.color.text_hint : R.color.text_primary));

        JSONArray assets = rel.optJSONArray("assets");
        int n = assets == null ? 0 : assets.length();
        content.addView(Ui.sectionTitle(this, getString(R.string.assets_count, n)));
        for (int i = 0; i < n; i++) {
            final JSONObject a = assets.optJSONObject(i);
            if (a == null) continue;
            String sub = Fmt.size(a.optLong("size")) + " · " + getString(R.string.downloads_count, a.optInt("download_count"));
            content.addView(Ui.rowView(this, content,
                    new Row(R.drawable.ic_package, false, a.optString("name"), sub, false, true),
                    v -> assetMenu(a)));
        }
        if (canWrite) {
            LinearLayout up = new LinearLayout(this);
            up.setOrientation(LinearLayout.HORIZONTAL);
            up.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), 0);
            Button upload = Ui.button(this, R.string.upload_assets, true);
            upload.setOnClickListener(v -> pickFiles.launch(
                    new Intent(this, FileManagerActivity.class).putExtra("pick", "files")));
            up.addView(upload, weighted());
            content.addView(up);
        }

        content.addView(Ui.sectionTitle(this, getString(R.string.source_code)));
        content.addView(Ui.rowView(this, content,
                new Row(R.drawable.ic_download, false, "Source code (zip)", null, false, false),
                v -> saveAs(repo + "-" + tag.replace('/', '-') + ".zip", () -> api.openZipball(owner, repo, tag))));
        content.addView(Ui.rowView(this, content,
                new Row(R.drawable.ic_download, false, "Source code (tar.gz)", null, false, false),
                v -> saveAs(repo + "-" + tag.replace('/', '-') + ".tar.gz", () -> api.openTarball(owner, repo, tag))));

        if (canWrite && !rel.optBoolean("draft")) {
            content.addView(Ui.sectionTitle(this, getString(R.string.rollback_section)));
            content.addView(Ui.rowView(this, content,
                    new Row(R.drawable.ic_undo, true, getString(R.string.restore_to_release, tag),
                            getString(R.string.restore_to_release_sub, branch), false, false),
                    v -> restoreVersion(tag, tag, null, null)));
        }
    }

    private LinearLayout.LayoutParams weighted() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        return lp;
    }

    private void patch(final String key, final Object value) {
        if (!requireWrite()) return;
        bg(() -> {
            JSONObject b = new JSONObject();
            b.put(key, value);
            api.updateRelease(owner, repo, releaseId, b);
            post(() -> {
                toast(R.string.done_ok);
                load();
            });
        });
    }

    private void assetMenu(final JSONObject a) {
        final long id = a.optLong("id");
        final String name = a.optString("name");
        String[] items = canWrite
                ? new String[]{getString(R.string.download), getString(R.string.copy_link), getString(R.string.delete)}
                : new String[]{getString(R.string.download), getString(R.string.copy_link)};
        choose(name, items, (d, which) -> {
            if (which == 0) {
                saveAs(name, () -> api.openDownload(api.assetPath(owner, repo, id), "application/octet-stream"));
            } else if (which == 1) {
                copy("asset", a.optString("browser_download_url"));
            } else {
                if (!requireWrite()) return;
                confirm(getString(R.string.delete), getString(R.string.delete_msg, name), R.string.delete, () ->
                        bg(() -> {
                            api.deleteAsset(owner, repo, id);
                            post(this::load);
                        }));
            }
        });
    }

    private void editDialog() {
        if (!requireWrite()) return;
        LinearLayout box = Ui.box(this);
        final EditText tag = Ui.edit(this, getString(R.string.tag_name), Fmt.s(rel, "tag_name"));
        final EditText title = Ui.edit(this, getString(R.string.release_title), Fmt.s(rel, "name"));
        final EditText notes = Ui.editMulti(this, getString(R.string.release_notes), Fmt.s(rel, "body"), 4);
        final CheckBox draft = Ui.check(this, R.string.draft, rel.optBoolean("draft"));
        final CheckBox pre = Ui.check(this, R.string.prerelease, rel.optBoolean("prerelease"));
        final EditText prev = Ui.edit(this, getString(R.string.rel_prev_tag), null);
        Button gen = Ui.button(this, R.string.generate_notes, false);
        gen.setOnClickListener(v -> {
            final String t = tag.getText().toString().trim();
            if (t.isEmpty()) {
                toast(R.string.tag_required);
                return;
            }
            final String pt = prev.getText().toString().trim();
            final String tg = Fmt.s(rel, "target_commitish");
            bg(() -> {
                final JSONObject g = api.generateNotes(owner, repo, t, tg, pt);
                post(() -> notes.setText(g.optString("body")));
            });
        });
        box.addView(tag);
        box.addView(title);
        box.addView(notes);
        box.addView(prev);
        box.addView(gen);
        box.addView(draft);
        box.addView(pre);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new Dlg(this)
                .setTitle(R.string.edit)
                .setView(sv)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String t = tag.getText().toString().trim();
                    final String ti = title.getText().toString().trim();
                    final String no = notes.getText().toString();
                    final boolean isDraft = draft.isChecked();
                    final boolean isPre = pre.isChecked();
                    bg(() -> {
                        JSONObject b = new JSONObject();
                        if (!t.isEmpty()) b.put("tag_name", t);
                        b.put("name", ti);
                        b.put("body", no);
                        b.put("draft", isDraft);
                        b.put("prerelease", isPre);
                        api.updateRelease(owner, repo, releaseId, b);
                        post(() -> {
                            toast(R.string.done_ok);
                            load();
                        });
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void moreMenu() {
        String[] items = canWrite
                ? new String[]{getString(R.string.copy_link), getString(R.string.delete_release)}
                : new String[]{getString(R.string.copy_link)};
        choose(getString(R.string.more), items, (d, which) -> {
            if (which == 0) {
                if (rel != null) copy("release", Fmt.s(rel, "html_url"));
            } else if (rel != null) {
                deleteDialog();
            }
        });
    }

    private void deleteDialog() {
        if (!requireWrite()) return;
        final String tag = Fmt.s(rel, "tag_name");
        final String name = Fmt.s(rel, "name").isEmpty() ? tag : Fmt.s(rel, "name");
        LinearLayout box = Ui.box(this);
        TextView msg = Ui.label(this, getString(R.string.delete_msg, name));
        final CheckBox delTag = Ui.check(this, R.string.delete_tag_too, false);
        box.addView(msg);
        box.addView(delTag);
        new Dlg(this)
                .setTitle(R.string.delete_release)
                .setView(box)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    final boolean alsoTag = delTag.isChecked();
                    bg(() -> {
                        api.deleteRelease(owner, repo, releaseId);
                        if (alsoTag) {
                            try {
                                api.deleteTag(owner, repo, tag);
                            } catch (GitHubApi.ApiException ignored) {
                            }
                        }
                        post(this::finish);
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private final Transfers.Listener txListener = job -> {
        if (job.tag.equals("assets:" + owner + "/" + repo + "#" + releaseId)) load();
    };

    @Override
    protected void onResume() {
        super.onResume();
        Transfers.addListener(txListener);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Transfers.removeListener(txListener);
    }

    private void uploadFiles(final List<Uri> uris) {
        if (!requireWrite()) return;
        List<java.io.File> files = new ArrayList<>();
        for (Uri u : uris) {
            String path = u.getPath();
            if (path == null) continue;
            java.io.File f = new java.io.File(path);
            if (f.isFile()) files.add(f);
        }
        if (files.isEmpty()) return;
        Transfers.start(getApplicationContext(), getString(R.string.rel_upload_title, files.size()),
                "assets:" + owner + "/" + repo + "#" + releaseId,
                TransferUpload.uploadAssets(api, owner, repo, releaseId, files),
                (job, ok, msg) -> {
                    String first = msg == null ? "" : msg;
                    int nl = first.indexOf('\n');
                    if (nl > 0) first = first.substring(0, nl);
                    android.widget.Toast.makeText(job.app, ok ? first : job.app.getString(R.string.tr_failed) + ": " + first,
                            android.widget.Toast.LENGTH_LONG).show();
                });
        toast(R.string.tr_started_bg);
        startActivity(new Intent(this, TransfersActivity.class));
    }
}
