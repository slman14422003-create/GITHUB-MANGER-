package com.ghmanager.app;

import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;

/** Repository rulesets: list, create, enable or disable, delete, and tag protection. */
public class RulesetsActivity extends ListScreen {
    @Override
    protected int titleRes() {
        return R.string.x_rulesets;
    }

    @Override
    protected boolean canAdd() {
        return true;
    }

    @Override
    protected void extraActions() {
        action(btnA2, R.drawable.ic_lock, R.string.x_protect_tags, v -> protectTags());
    }

    @Override
    protected String cacheKey() {
        return "rulesets:" + owner + "/" + repo;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().rulesets(owner, repo);
    }

    @Override
    protected Row row(JSONObject o) {
        String enf = o.optString("enforcement");
        int col = Ui.color(this, "active".equals(enf) ? R.color.ok : "evaluate".equals(enf) ? R.color.warn
                : R.color.text_secondary);
        String src = o.optString("source_type");
        String sub = o.optString("target") + (src.isEmpty() ? "" : " · " + src);
        return new Row(R.drawable.ic_shield, false, o.optString("name"), sub, false, true).tint(col)
                .badge(enf, col);
    }

    @Override
    protected void onItem(final JSONObject o) {
        final long id = o.optLong("id");
        final boolean own = "Repository".equals(o.optString("source_type", "Repository"));
        final boolean active = "active".equals(o.optString("enforcement"));
        if (!own) {
            info(o.optString("name"), o.optString("source_type") + " · " + o.optString("source"));
            return;
        }
        String[] items = {getString(active ? R.string.disable : R.string.enable), getString(R.string.delete),
                getString(R.string.open_in_github)};
        choose(o.optString("name"), items, (d, which) -> {
            if (which == 2) {
                openUrl(webUrl("/rules/" + id));
                return;
            }
            if (!requireWrite()) return;
            if (which == 0) {
                write(() -> api.feat().updateRuleset(owner, repo, id,
                        new JSONObject().put("enforcement", active ? "disabled" : "active")));
            } else {
                confirm(o.optString("name"), getString(R.string.x_delete_ruleset_msg), R.string.delete,
                        () -> write(() -> api.feat().deleteRuleset(owner, repo, id)));
            }
        });
    }

    @Override
    protected void onAdd() {
        if (!requireWrite()) return;
        LinearLayout box = Ui.box(this);
        final EditText name = Ui.edit(this, getString(R.string.x_ruleset_name), null);
        final Spinner target = Ui.spinner(this, Arrays.asList(getString(R.string.x_target_branch),
                getString(R.string.x_target_tag)), 0);
        final EditText pattern = Ui.edit(this, getString(R.string.x_ref_pattern), "~DEFAULT_BRANCH");
        final CheckBox noDelete = Ui.check(this, R.string.x_rule_deletion, true);
        final CheckBox noForce = Ui.check(this, R.string.x_rule_force, true);
        final CheckBox linear = Ui.check(this, R.string.x_rule_linear, false);
        final CheckBox pr = Ui.check(this, R.string.x_rule_pr, false);
        box.addView(name);
        box.addView(target);
        box.addView(pattern);
        box.addView(noDelete);
        box.addView(noForce);
        box.addView(linear);
        box.addView(pr);
        new Dlg(this).setTitle(R.string.x_new_ruleset).setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String n = name.getText().toString().trim();
                    final String p = pattern.getText().toString().trim();
                    if (n.isEmpty() || p.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    final boolean tag = target.getSelectedItemPosition() == 1;
                    write(() -> {
                        JSONArray rules = new JSONArray();
                        if (noDelete.isChecked()) rules.put(new JSONObject().put("type", "deletion"));
                        if (noForce.isChecked()) rules.put(new JSONObject().put("type", "non_fast_forward"));
                        if (linear.isChecked()) rules.put(new JSONObject().put("type", "required_linear_history"));
                        if (pr.isChecked() && !tag) {
                            rules.put(new JSONObject().put("type", "pull_request").put("parameters", new JSONObject()
                                    .put("required_approving_review_count", 1)
                                    .put("dismiss_stale_reviews_on_push", false)
                                    .put("require_code_owner_review", false)
                                    .put("require_last_push_approval", false)
                                    .put("required_review_thread_resolution", false)));
                        }
                        String ref = p.startsWith("~") || p.startsWith("refs/") ? p
                                : (tag ? "refs/tags/" : "refs/heads/") + p;
                        JSONObject cond = new JSONObject().put("ref_name", new JSONObject()
                                .put("include", new JSONArray().put(ref)).put("exclude", new JSONArray()));
                        api.feat().createRuleset(owner, repo, new JSONObject().put("name", n)
                                .put("target", tag ? "tag" : "branch").put("enforcement", "active")
                                .put("conditions", cond).put("rules", rules));
                    });
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void protectTags() {
        if (!requireWrite()) return;
        LinearLayout box = Ui.box(this);
        final EditText pattern = Ui.edit(this, getString(R.string.x_tag_pattern), "v*");
        final CheckBox block = Ui.check(this, R.string.x_block_create, false);
        box.addView(pattern);
        box.addView(block);
        new Dlg(this).setTitle(R.string.x_protect_tags).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String p = pattern.getText().toString().trim();
                    if (p.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    write(() -> api.feat().createTagRuleset(owner, repo, p, block.isChecked()));
                })
                .setNegativeButton(R.string.cancel, null).show();
    }
}
