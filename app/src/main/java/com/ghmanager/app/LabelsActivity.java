package com.ghmanager.app;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

/** Create, edit and delete repository labels with colors. */
public class LabelsActivity extends ListScreen {
    private static final String[] PRESETS = {"d73a4a", "0075ca", "cfd3d7", "a2eeef", "7057ff", "008672", "e4e669",
            "d876e3", "ffffff", "fbca04", "ff7b00", "1d76db"};

    @Override
    protected int titleRes() {
        return R.string.x_labels;
    }

    @Override
    protected boolean canAdd() {
        return true;
    }

    @Override
    protected void onAccessChanged() {
        if (btnA1 != null) btnA1.setVisibility(canWrite ? View.VISIBLE : View.GONE);
    }

    @Override
    protected String cacheKey() {
        return "labels:" + owner + "/" + repo;
    }

    @Override
    protected JSONArray fetch() throws Exception {
        return api.feat().listLabels(owner, repo);
    }

    static int parseColor(String hex, int fallback) {
        try {
            return Color.parseColor("#" + hex.replace("#", ""));
        } catch (Exception e) {
            return fallback;
        }
    }

    @Override
    protected Row row(JSONObject o) {
        int c = parseColor(o.optString("color"), Color.GRAY);
        return new Row(R.drawable.ic_tag, false, o.optString("name"), o.optString("description"), false, canWrite)
                .tint(c);
    }

    @Override
    protected void onItem(JSONObject o) {
        if (canWrite) dialog(o);
    }

    @Override
    protected void onAdd() {
        dialog(null);
    }

    private void dialog(final JSONObject existing) {
        if (!requireWrite()) return;
        LinearLayout box = Ui.box(this);
        final EditText name = Ui.edit(this, getString(R.string.x_label_name), existing == null ? null : existing.optString("name"));
        final EditText desc = Ui.edit(this, getString(R.string.x_label_desc), existing == null ? null : existing.optString("description"));
        final EditText color = Ui.edit(this, getString(R.string.x_label_color), existing == null ? "0075ca" : existing.optString("color"));
        final View swatch = new View(this);
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.dp(this, 8));
        swatch.setBackground(g);
        box.addView(name);
        box.addView(desc);
        box.addView(color);
        box.addView(swatch, new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 28)));
        final Runnable paint = () -> g.setColor(parseColor(color.getText().toString().trim(), Color.GRAY));
        color.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                paint.run();
            }
        });
        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        for (final String p : PRESETS) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(parseColor(p, Color.GRAY));
            d.setStroke(Ui.dp(this, 1), Ui.color(this, R.color.text_secondary));
            dot.setBackground(d);
            dot.setOnClickListener(v -> color.setText(p));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22));
            lp.setMargins(Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2), 0);
            presets.addView(dot, lp);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(presets);
        box.addView(hs);
        paint.run();
        Dlg dlg = new Dlg(this);
        dlg.setTitle(existing == null ? R.string.x_new_label : R.string.edit).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String n = name.getText().toString().trim();
                    final String c = color.getText().toString().trim().replace("#", "");
                    if (n.isEmpty() || !c.matches("[0-9a-fA-F]{6}")) {
                        Dlg.stay(d);
                        return;
                    }
                    final String ds = desc.getText().toString().trim();
                    write(() -> {
                        if (existing == null) api.feat().createLabel(owner, repo, n, c, ds);
                        else api.feat().updateLabel(owner, repo, existing.optString("name"), n, c, ds);
                    });
                })
                .setNegativeButton(R.string.cancel, null);
        if (existing != null) {
            dlg.setNeutralButton(R.string.delete, (d, w) -> confirm(existing.optString("name"),
                    getString(R.string.x_delete_label_msg), R.string.delete,
                    () -> write(() -> api.feat().deleteLabel(owner, repo, existing.optString("name")))));
        }
        dlg.show();
    }
}
