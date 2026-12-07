package com.ghmanager.app;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.TextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.LinearLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class EditorDialogs {
    private final EditorActivity h;

    EditorDialogs(EditorActivity host) {
        this.h = host;
    }

    String suggestBranch(String fileName) {
        String base = fileName.replaceAll("[^A-Za-z0-9._-]", "-");
        return "edit/" + base + "-" + (System.currentTimeMillis() / 1000 % 100000);
    }

    void showDiff(String name, LineDiff.Result diff) {
        LinearLayout inner = new LinearLayout(h);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(Ui.dp(h, 8), Ui.dp(h, 4), Ui.dp(h, 8), Ui.dp(h, 8));
        List<CharSequence> chunks = LineDiff.chunks(h, diff, 3);
        if (chunks.isEmpty()) {
            TextView none = Ui.body(h, h.getString(R.string.ed_no_changes), 14, R.color.text_hint);
            inner.addView(none);
        }
        for (CharSequence cs : chunks) {
            TextView tv = new TextView(h);
            tv.setText(cs);
            tv.setTypeface(android.graphics.Typeface.MONOSPACE);
            tv.setTextSize(12);
            tv.setLineSpacing(Ui.dp(h, 2), 1f);
            tv.setTextColor(Ui.color(h, R.color.text_primary));
            tv.setTextDirection(View.TEXT_DIRECTION_LTR);
            tv.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            tv.setHorizontallyScrolling(true);
            inner.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        HorizontalScrollView hs = new HorizontalScrollView(h);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(inner);
        ScrollView sv = new ScrollView(h);
        sv.addView(hs);
        new Dlg(h).sheet()
                .setTitle(name + "  +" + diff.added + " \u2212" + diff.removed)
                .setView(sv)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    void prDialog(final String baseBranch, final String head, String suggested) {
        LinearLayout box = Ui.box(h);
        final EditText title = Ui.edit(h, h.getString(R.string.issue_title), suggested);
        final EditText body = Ui.editMulti(h, h.getString(R.string.issue_body), null, 3);
        box.addView(title);
        box.addView(body);
        new Dlg(h)
                .setTitle(R.string.df_create_pr)
                .setView(box)
                .setPositiveButton(R.string.create, (d, w) -> {
                    final String ti = title.getText().toString().trim();
                    if (ti.isEmpty()) {
                        Dlg.stay(d);
                        return;
                    }
                    final String bo = body.getText().toString();
                    h.bg(() -> {
                        final JSONObject pr = h.api.createPull(h.owner, h.repo, ti, bo, head, baseBranch, false);
                        h.post(() -> {
                            h.toast(R.string.df_pr_created);
                            Intent i = h.repoIntent(IssueDetailActivity.class);
                            i.putExtra("number", pr.optLong("number"));
                            h.startActivity(i);
                        });
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
