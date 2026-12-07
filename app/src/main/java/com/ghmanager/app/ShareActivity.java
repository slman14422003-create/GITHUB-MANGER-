package com.ghmanager.app;

import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class ShareActivity extends BaseRepoActivity {
    private static final long MAX_FILE = 20L * 1024 * 1024;
    private static final int MAX_FILES = 50;
    private static final int MAX_TEXT = 500000;
    private final List<Uri> uris = new ArrayList<>();
    private String text = "";
    private String subject = "";
    private LinearLayout content;

    private interface RepoPick {
        void picked(String owner, String repo, String branch);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Accounts.active(this) == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_detail);
        bindHeader(getString(R.string.sh_title), null);
        content = findViewById(R.id.content);
        readIntent(getIntent());
        render();
    }

    @SuppressWarnings("deprecation")
    private void readIntent(Intent in) {
        uris.clear();
        text = "";
        subject = "";
        if (in == null) return;
        String t = in.getStringExtra(Intent.EXTRA_TEXT);
        if (t == null) {
            CharSequence cs = in.getCharSequenceExtra(Intent.EXTRA_TEXT);
            t = cs == null ? null : cs.toString();
        }
        if (t != null) text = t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
        String s = in.getStringExtra(Intent.EXTRA_SUBJECT);
        if (s != null) subject = s;
        if (Intent.ACTION_SEND.equals(in.getAction())) {
            Uri u = in.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(in.getAction())) {
            ArrayList<Uri> l = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (l != null) for (Uri u : l) if (u != null && uris.size() < MAX_FILES) uris.add(u);
        }
    }

    private void addRow(Row r, android.view.View.OnClickListener l) {
        content.addView(Ui.rowView(this, content, r, l));
    }

    private void render() {
        content.removeAllViews();
        if (uris.isEmpty() && text.isEmpty()) {
            addRow(new Row(R.drawable.ic_info, false, getString(R.string.sh_nothing), null, false, false), null);
            return;
        }
        String what = uris.isEmpty() ? getString(R.string.sh_text) : getString(R.string.sh_files, String.valueOf(uris.size()));
        String preview = text.isEmpty() ? "" : text.length() > 120 ? text.substring(0, 120) + "…" : text;
        addRow(new Row(R.drawable.ic_share, true, what, preview.isEmpty() ? null : preview, false, false), null);
        addRow(new Row(R.drawable.ic_upload, true, getString(R.string.sh_upload), getString(R.string.sh_upload_sub), false, true), v -> startUpload());
        addRow(new Row(R.drawable.ic_code, true, getString(R.string.sh_gist), null, false, true), v -> startGist());
        addRow(new Row(R.drawable.ic_issue, true, getString(R.string.sh_issue), null, false, true), v -> startIssue());
    }

    private void pickRepo(final RepoPick cb) {
        loading(true);
        bg(() -> {
            final JSONArray arr = api.listRepos();
            post(() -> {
                loading(false);
                final int n = Math.min(arr.length(), 100);
                if (n == 0) {
                    toast(R.string.sh_no_repos);
                    return;
                }
                final String[] names = new String[n];
                for (int i = 0; i < n; i++) names[i] = arr.optJSONObject(i) == null ? "" : arr.optJSONObject(i).optString("full_name");
                choose(getString(R.string.sh_pick_repo), names, (d, w) -> {
                    JSONObject r = arr.optJSONObject(w);
                    if (r == null) return;
                    JSONObject ow = r.optJSONObject("owner");
                    cb.picked(ow == null ? "" : ow.optString("login"), r.optString("name"), r.optString("default_branch", "main"));
                });
            });
        });
    }

    private String nameOf(Uri u, int index) {
        String n = null;
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) n = c.getString(0);
        } catch (Exception ignored) {
        }
        if (n == null || n.isEmpty()) {
            String p = u.getLastPathSegment();
            n = p == null || p.isEmpty() ? "shared-" + (index + 1) : p;
        }
        int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        if (slash >= 0) n = n.substring(slash + 1);
        if (n.isEmpty() || n.equals(".") || n.equals("..")) n = "shared-" + (index + 1);
        return n;
    }

    private static byte[] read(ContentResolver cr, Uri u) throws Exception {
        try (InputStream in = cr.openInputStream(u)) {
            if (in == null) throw new java.io.IOException("open");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[32768];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_FILE) throw new java.io.IOException("big");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private void startUpload() {
        if (uris.isEmpty() && text.isEmpty()) return;
        pickRepo((o, r, br) -> uploadDialog(o, r, br));
    }

    private void uploadDialog(final String o, final String r, String br) {
        LinearLayout box = Ui.box(this);
        final EditText folder = Ui.edit(this, getString(R.string.sh_folder), null);
        final EditText branchEt = Ui.edit(this, getString(R.string.sh_branch), br);
        final EditText msg = Ui.edit(this, getString(R.string.sh_message), null);
        final EditText single = Ui.edit(this, getString(R.string.sh_filename), "shared.txt");
        box.addView(folder);
        box.addView(branchEt);
        if (uris.isEmpty()) box.addView(single);
        box.addView(msg);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new Dlg(this).setTitle(o + "/" + r).setView(sv)
                .setPositiveButton(R.string.sh_upload, (d, w) -> {
                    String f = folder.getText().toString().trim().replace('\\', '/');
                    while (f.startsWith("/")) f = f.substring(1);
                    while (f.endsWith("/")) f = f.substring(0, f.length() - 1);
                    if (f.contains("..")) {
                        Dlg.stay(d);
                        return;
                    }
                    String b = branchEt.getText().toString().trim();
                    String m = msg.getText().toString().trim();
                    String sn = single.getText().toString().trim();
                    if (uris.isEmpty() && (sn.isEmpty() || sn.contains("/"))) {
                        Dlg.stay(d);
                        return;
                    }
                    runUpload(o, r, b, f, m, sn);
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void runUpload(final String o, final String r, final String branchName, final String folder, final String message, final String singleName) {
        final List<Uri> list = new ArrayList<>(uris);
        final String body = text;
        final ContentResolver cr = getContentResolver();
        final List<String> names = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) names.add(nameOf(list.get(i), i));
        final android.content.Context app = getApplicationContext();
        final GitHubApi a = new GitHubApi(app);
        Transfers.start(app, app.getString(R.string.sh_uploading), "share", job -> {
            int count = list.isEmpty() ? 1 : list.size();
            job.total = count;
            for (int i = 0; i < count; i++) {
                if (job.cancelled) return;
                String name = list.isEmpty() ? singleName : names.get(i);
                job.text = name;
                byte[] data;
                if (list.isEmpty()) data = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                else {
                    try {
                        data = read(cr, list.get(i));
                    } catch (Exception e) {
                        throw new Exception("big".equals(e.getMessage()) ? app.getString(R.string.sh_too_big, name) : app.getString(R.string.sh_unreadable, name));
                    }
                }
                String path = folder.isEmpty() ? name : folder + "/" + name;
                a.ext().putFile(o, r, branchName, path, data, message.isEmpty() ? app.getString(R.string.sh_msg_default, name) : message);
                job.done = i + 1;
            }
        }, (job, ok, msg) -> {
        });
        finish();
    }

    private String firstText() {
        if (!text.isEmpty()) return text;
        for (Uri u : uris) {
            try {
                byte[] d = read(getContentResolver(), u);
                if (d.length > 0 && d.length <= MAX_TEXT) return new String(d, java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    private void startGist() {
        final String body = firstText();
        if (body.isEmpty()) {
            toast(R.string.sh_text_needed);
            return;
        }
        String guess = uris.isEmpty() ? "shared.txt" : nameOf(uris.get(0), 0);
        LinearLayout box = Ui.box(this);
        final EditText desc = Ui.edit(this, getString(R.string.sl_desc), subject);
        final EditText name = Ui.edit(this, getString(R.string.sh_filename), guess);
        final CheckBox pub = Ui.check(this, R.string.sh_public, false);
        box.addView(desc);
        box.addView(name);
        box.addView(pub);
        new Dlg(this).setTitle(R.string.sh_gist).setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String n = name.getText().toString().trim();
                    if (n.isEmpty() || n.contains("/")) {
                        Dlg.stay(d);
                        return;
                    }
                    final String ds = desc.getText().toString().trim();
                    final boolean p = pub.isChecked();
                    SecretGuard.check(this, n, body, () -> bg(() -> {
                        final JSONObject g = api.ext().createGist(n, body, p, ds);
                        post(() -> {
                            toast(R.string.sh_gist_done);
                            String url = g.optString("html_url");
                            if (!url.isEmpty()) openUrl(url);
                            finish();
                        });
                    }));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void startIssue() {
        final String body = firstText();
        if (body.isEmpty() && subject.isEmpty()) {
            toast(R.string.sh_text_needed);
            return;
        }
        pickRepo((o, r, br) -> issueDialog(o, r, body));
    }

    private void issueDialog(final String o, final String r, String body) {
        String t = subject;
        if (t.isEmpty()) {
            int nl = body.indexOf('\n');
            t = (nl < 0 ? body : body.substring(0, nl)).trim();
            if (t.length() > 120) t = t.substring(0, 120);
        }
        LinearLayout box = Ui.box(this);
        final EditText title = Ui.edit(this, getString(R.string.sh_issue_title), t);
        final EditText desc = Ui.editMulti(this, getString(R.string.sh_issue_body), body, 6);
        box.addView(title);
        box.addView(desc);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new Dlg(this).setTitle(o + "/" + r).setView(sv)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String tt = title.getText().toString().trim();
                    final String bb = desc.getText().toString();
                    if (tt.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    SecretGuard.check(this, tt, bb, () -> bg(() -> {
                        final JSONObject created = api.createIssue(o, r, tt, bb);
                        final long number = created == null ? 0 : created.optLong("number");
                        post(() -> {
                            toast(R.string.sh_issue_done);
                            if (number > 0) {
                                Intent i = new Intent(this, IssueDetailActivity.class);
                                i.putExtra("owner", o);
                                i.putExtra("repo", r);
                                i.putExtra("number", number);
                                startActivity(i);
                            }
                            finish();
                        });
                    }));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
