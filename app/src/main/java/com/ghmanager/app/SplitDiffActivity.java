package com.ghmanager.app;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.view.Gravity;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Side-by-side diff of one file patch with word-level highlighting inside changed lines. */
public class SplitDiffActivity extends HubScreen {
    /** Patch handed over by the caller (patches can be larger than an intent allows). */
    static String pendingPatch = "";
    static String pendingName = "";

    private String patch = "";

    @Override
    protected int titleRes() {
        return R.string.x_split_diff;
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        patch = pendingPatch == null ? "" : pendingPatch;
        super.onCreate(b);
        setSubtitle(pendingName);
    }

    @Override
    protected void reload() {
        content.removeAllViews();
        build();
    }

    @Override
    protected void fetchData() {
    }

    @Override
    protected void build() {
        if (patch.isEmpty()) {
            text(getString(R.string.nothing_here), 14, R.color.text_secondary);
            return;
        }
        List<SplitDiff.Row> rows = SplitDiff.build(PatchLines.parse(patch));
        int screen = getResources().getDisplayMetrics().widthPixels;
        final int col = Math.max(Ui.dp(this, 320), screen * 9 / 10);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(true);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int del = (Ui.color(this, R.color.bad) & 0x00FFFFFF) | 0x26000000;
        int add = (Ui.color(this, R.color.ok) & 0x00FFFFFF) | 0x26000000;
        int delStrong = (Ui.color(this, R.color.bad) & 0x00FFFFFF) | 0x66000000;
        int addStrong = (Ui.color(this, R.color.ok) & 0x00FFFFFF) | 0x66000000;
        for (SplitDiff.Row r : rows) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            if (r.header != null) {
                TextView h = cell(r.header, col * 2, Color.TRANSPARENT, Ui.color(this, R.color.info), null, 0);
                h.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                line.addView(h);
            } else {
                boolean changed = r.left != r.right;
                line.addView(cell(r.left == null ? "" : r.left.text, col,
                        changed && r.left != null ? del : Color.TRANSPARENT, Ui.color(this, R.color.text_primary),
                        r.leftHi, delStrong, r.left == null ? 0 : r.left.oldNo));
                line.addView(cell(r.right == null ? "" : r.right.text, col,
                        changed && r.right != null ? add : Color.TRANSPARENT, Ui.color(this, R.color.text_primary),
                        r.rightHi, addStrong, r.right == null ? 0 : r.right.newNo));
            }
            list.addView(line);
        }
        hs.addView(list);
        content.addView(hs);
    }

    private TextView cell(String s, int width, int bg, int fg, List<int[]> hi, int strong, int no) {
        TextView t = cell(s, width, bg, fg, hi, strong);
        if (no > 0) t.setText(withNo(t.getText(), no));
        return t;
    }

    private CharSequence withNo(CharSequence body, int no) {
        String prefix = String.format(java.util.Locale.ROOT, "%4d ", no);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(prefix);
        sb.setSpan(new android.text.style.ForegroundColorSpan(Ui.color(this, R.color.text_secondary)), 0, prefix.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(body);
        return sb;
    }

    private TextView cell(String s, int width, int bg, int fg, List<int[]> hi, int strong) {
        TextView t = new TextView(this);
        SpannableString sp = new SpannableString(s.isEmpty() ? " " : s);
        if (hi != null) {
            for (int[] h : hi) {
                int a = Math.max(0, Math.min(sp.length(), h[0]));
                int e = Math.max(a, Math.min(sp.length(), h[1]));
                if (e > a) sp.setSpan(new BackgroundColorSpan(strong), a, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        t.setText(sp);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextSize(12);
        t.setTextColor(fg);
        t.setBackgroundColor(bg);
        t.setGravity(Gravity.TOP);
        t.setPadding(Ui.dp(this, 6), Ui.dp(this, 1), Ui.dp(this, 6), Ui.dp(this, 1));
        t.setLayoutParams(new LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.MATCH_PARENT));
        return t;
    }
}
