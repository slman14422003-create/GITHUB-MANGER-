package com.ghmanager.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import androidx.appcompat.app.AlertDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Edit repository details, visibility, features, default branch and topics; delete the repository. */
public class RepoSettingsActivity extends BaseRepoActivity {
    private LinearLayout content;
    private JSONObject data;
    private String topicsOriginal = "";
    private final List<String> branchNames = new ArrayList<>();

    private EditText fName;
    private EditText fDesc;
    private EditText fHome;
    private EditText fTopics;
    private CheckBox cPrivate;
    private CheckBox cArchived;
    private CheckBox cIssues;
    private CheckBox cWiki;
    private Spinner spBranch;

    @Override
    protected void onAccessChanged() {
        if (data != null && !isFinishing()) render();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        bindHeader(getString(R.string.repo_settings), repo);
        content = findViewById(R.id.content);
        btnRefresh.setOnClickListener(v -> load());
        action(btnA1, R.drawable.ic_check, R.string.save, v -> save());
        load();
    }

    private void load() {
        loading(true);
        io.execute(() -> {
            try {
                final JSONObject r = api.getRepo(owner, repo);
                String topics = "";
                try {
                    JSONArray t = api.topics(owner, repo);
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; t != null && i < t.length(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(t.getString(i));
                    }
                    topics = sb.toString();
                } catch (Exception ignored) {
                }
                final List<String> names = new ArrayList<>();
                try {
                    JSONArray b = api.listBranches(owner, repo);
                    for (int i = 0; i < b.length(); i++) names.add(b.getJSONObject(i).optString("name"));
                } catch (Exception ignored) {
                }
                final String fTop = topics;
                post(() -> {
                    loading(false);
                    data = r;
                    topicsOriginal = fTop;
                    branchNames.clear();
                    branchNames.addAll(names);
                    render();
                });
            } catch (Exception e) {
                fail(e);
            }
        });
    }

    private void tool(int icon, int title, View.OnClickListener l) {
        content.addView(Ui.rowView(this, content, new Row(icon, true, getString(title), null, false, true), l));
    }

    private void toolSub(int icon, int title, int sub, View.OnClickListener l) {
        content.addView(Ui.rowView(this, content, new Row(icon, true, getString(title), getString(sub), false, true), l));
    }

    private void renderForm() {
        LinearLayout form = Ui.box(this);
        fName = Ui.edit(this, getString(R.string.repo_name), data.optString("name"));
        fDesc = Ui.editMulti(this, getString(R.string.description), Fmt.s(data, "description"), 2);
        fHome = Ui.edit(this, getString(R.string.homepage), Fmt.s(data, "homepage"));
        fTopics = Ui.edit(this, getString(R.string.topics_hint), topicsOriginal);
        cPrivate = Ui.check(this, R.string.private_repo, data.optBoolean("private"));
        cArchived = Ui.check(this, R.string.archived_repo, data.optBoolean("archived"));
        cIssues = Ui.check(this, R.string.enable_issues, data.optBoolean("has_issues", true));
        cWiki = Ui.check(this, R.string.enable_wiki, data.optBoolean("has_wiki", true));

        form.addView(Ui.label(this, getString(R.string.repo_name)));
        form.addView(fName);
        form.addView(Ui.label(this, getString(R.string.description)));
        form.addView(fDesc);
        form.addView(Ui.label(this, getString(R.string.homepage)));
        form.addView(fHome);
        form.addView(Ui.label(this, getString(R.string.topics)));
        form.addView(fTopics);
        if (!branchNames.isEmpty()) {
            form.addView(Ui.label(this, getString(R.string.default_branch)));
            int sel = Math.max(0, branchNames.indexOf(data.optString("default_branch")));
            spBranch = Ui.spinner(this, branchNames, sel);
            form.addView(spBranch);
        } else {
            spBranch = null;
        }
        form.addView(cPrivate);
        form.addView(cArchived);
        form.addView(cIssues);
        form.addView(cWiki);

        Button save = Ui.button(this, R.string.save, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 14);
        save.setLayoutParams(lp);
        save.setOnClickListener(v -> save());
        form.addView(save);
        content.addView(form);
    }

    private void render() {
        content.removeAllViews();
        btnA1.setVisibility(canWrite ? View.VISIBLE : View.GONE);
        if (canWrite) renderForm();
        else {
            fName = null;
            spBranch = null;
        }

        if (canWrite) {
            content.addView(Ui.sectionTitle(this, getString(R.string.set_tools)));
            toolSub(R.drawable.ic_lock, R.string.secrets, R.string.set_secrets_sub, v -> {
                Intent si = repoIntent(ActionsDataActivity.class);
                si.putExtra("mode", "secrets");
                startActivity(si);
            });
            toolSub(R.drawable.ic_edit, R.string.variables, R.string.set_vars_sub, v -> {
                Intent vi = repoIntent(ActionsDataActivity.class);
                vi.putExtra("mode", "variables");
                startActivity(vi);
            });
            toolSub(R.drawable.ic_settings, R.string.adv_title, R.string.set_adv_sub,
                    v -> startActivity(repoIntent(AdvancedSettingsActivity.class)));
            toolSub(R.drawable.ic_share, R.string.col_title, R.string.set_collab_sub,
                    v -> startActivity(repoIntent(CollaboratorsActivity.class)));
        }

        content.addView(Ui.sectionTitle(this, getString(R.string.rs_manage)));
        tool(R.drawable.ic_settings, R.string.x_repo_admin, v -> startActivity(repoIntent(RepoAdminActivity.class)));
        tool(R.drawable.ic_shield, R.string.x_rulesets, v -> startActivity(repoIntent(RulesetsActivity.class)));
        tool(R.drawable.ic_tag, R.string.x_labels, v -> startActivity(repoIntent(LabelsActivity.class)));
        tool(R.drawable.ic_target, R.string.x_milestones, v -> startActivity(repoIntent(MilestonesActivity.class)));
        tool(R.drawable.ic_package, R.string.x_environments, v -> startActivity(repoIntent(EnvironmentsActivity.class)));
        tool(R.drawable.ic_clock, R.string.dpl_title, v -> startActivity(repoIntent(DeploymentsActivity.class)));
        tool(R.drawable.ic_check_circle, R.string.hl_title, v -> startActivity(repoIntent(CommunityActivity.class)));
        tool(R.drawable.ic_run, R.string.x_runners, v -> startActivity(repoIntent(RunnersActivity.class)));
        tool(R.drawable.ic_bolt, R.string.x_webhooks, v -> startActivity(repoIntent(WebhooksActivity.class)));
        toolSub(R.drawable.ic_branch, R.string.fk_title, R.string.fk_sub, v -> startActivity(repoIntent(ForkActivity.class)));

        content.addView(Ui.sectionTitle(this, getString(R.string.rs_security)));
        tool(R.drawable.ic_shield, R.string.x_alerts_dependabot,
                v -> startActivity(repoIntent(AlertsActivity.class).putExtra("mode", "dependabot")));
        tool(R.drawable.ic_code, R.string.x_alerts_code,
                v -> startActivity(repoIntent(AlertsActivity.class).putExtra("mode", "code")));
        tool(R.drawable.ic_lock, R.string.x_alerts_secret,
                v -> startActivity(repoIntent(AlertsActivity.class).putExtra("mode", "secret")));
        tool(R.drawable.ic_user, R.string.x_account_security,
                v -> startActivity(repoIntent(AccountSecurityActivity.class)));
        tool(R.drawable.ic_shield, R.string.ky_verify,
                v -> startActivity(new Intent(this, KeysActivity.class).putExtra("target_owner", owner)
                        .putExtra("target_repo", repo).putExtra("target_branch", branch)));

        content.addView(Ui.sectionTitle(this, getString(R.string.rs_extras)));
        tool(R.drawable.ic_star, R.string.sl_add_to, v -> StarListPicker.show(this, owner, repo));
        tool(R.drawable.ic_bell, R.string.pu_repo_row, v -> startActivity(repoIntent(PushSettingsActivity.class)));
        tool(R.drawable.ic_code, R.string.x_gists, v -> startActivity(repoIntent(GistsActivity.class)));
        tool(R.drawable.ic_issue, R.string.x_discussions, v -> startActivity(repoIntent(DiscussionsActivity.class)));
        tool(R.drawable.ic_grid, R.string.x_projects, v -> startActivity(repoIntent(ProjectsActivity.class)));
        tool(R.drawable.ic_language, R.string.x_pages, v -> startActivity(repoIntent(PagesActivity.class)));
        tool(R.drawable.ic_file, R.string.x_wiki, v -> startActivity(repoIntent(WikiActivity.class)));
        toolSub(R.drawable.ic_clipboard, R.string.pr_title, R.string.pr_sub,
                v -> startActivity(repoIntent(PromptsActivity.class)));

        if (canWrite) {
            content.addView(Ui.sectionTitle(this, getString(R.string.danger_zone)));
            LinearLayout danger = Ui.box(this);
            Button del = Ui.button(this, R.string.delete_repo, false);
            del.setTextColor(Ui.color(this, R.color.bad));
            del.setOnClickListener(v -> deleteDialog());
            danger.addView(del);
            content.addView(danger);
        }
    }

    private static List<String> parseTopics(String text) {
        List<String> out = new ArrayList<>();
        for (String p : text.split("[,\\s]+")) {
            String t = p.trim().toLowerCase(Locale.ROOT);
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    private void save() {
        if (!requireWrite()) return;
        if (data == null || fName == null) return;
        final String newName = fName.getText().toString().trim();
        if (newName.isEmpty()) return;
        final String desc = fDesc.getText().toString().trim();
        final String home = fHome.getText().toString().trim();
        final String topicsText = fTopics.getText().toString();
        final boolean priv = cPrivate.isChecked();
        final boolean arch = cArchived.isChecked();
        final boolean issues = cIssues.isChecked();
        final boolean wiki = cWiki.isChecked();
        final String defBranch = spBranch == null ? null : branchNames.get(spBranch.getSelectedItemPosition());
        final boolean renamed = !newName.equals(repo);
        bg(() -> {
            JSONObject b = new JSONObject();
            if (renamed) b.put("name", newName);
            b.put("description", desc);
            b.put("homepage", home);
            b.put("private", priv);
            b.put("archived", arch);
            b.put("has_issues", issues);
            b.put("has_wiki", wiki);
            if (defBranch != null && !defBranch.equals(data.optString("default_branch"))) {
                b.put("default_branch", defBranch);
            }
            api.updateRepo(owner, repo, b);
            String targetRepo = renamed ? newName : repo;
            List<String> wanted = parseTopics(topicsText);
            if (!wanted.equals(parseTopics(topicsOriginal))) {
                try {
                    api.setTopics(owner, targetRepo, wanted);
                } catch (GitHubApi.ApiException e) {
                    showError(e);
                }
            }
            post(() -> {
                toast(R.string.saved);
                if (renamed) {
                    Intent i = new Intent(this, ReposActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(i);
                    finish();
                } else {
                    load();
                }
            });
        });
    }

    private void deleteDialog() {
        if (!requireWrite()) return;
        LinearLayout box = Ui.box(this);
        box.addView(Ui.label(this, getString(R.string.delete_repo_msg, repo)));
        final EditText confirmText = Ui.edit(this, repo, null);
        box.addView(confirmText);
        new Dlg(this)
                .setTitle(R.string.delete_repo)
                .setView(box)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    if (!confirmText.getText().toString().trim().equals(repo)) {
                        toast(R.string.name_mismatch);
                        Dlg.stay(d);
                        return;
                    }
                    bg(() -> {
                        api.deleteRepo(owner, repo);
                        post(() -> {
                            Intent i = new Intent(this, ReposActivity.class);
                            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            startActivity(i);
                            finish();
                        });
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
