package com.ghmanager.app;

import java.util.ArrayList;
import java.util.List;

public final class SplitDiff {
    private SplitDiff() {
    }

    public static final class Row {
        public final PatchLines.Line left;
        public final PatchLines.Line right;
        public final String header;
        public final List<int[]> leftHi;
        public final List<int[]> rightHi;

        Row(PatchLines.Line left, PatchLines.Line right, String header, List<int[]> leftHi, List<int[]> rightHi) {
            this.left = left;
            this.right = right;
            this.header = header;
            this.leftHi = leftHi;
            this.rightHi = rightHi;
        }
    }

    public static List<Row> build(List<PatchLines.Line> ls) {
        List<Row> out = new ArrayList<>();
        int i = 0;
        int n = ls.size();
        while (i < n) {
            PatchLines.Line l = ls.get(i);
            if (l.type == '@') {
                out.add(new Row(null, null, l.text, null, null));
                i++;
            } else if (l.type == ' ') {
                out.add(new Row(l, l, null, null, null));
                i++;
            } else if (l.type == '-' || l.type == '+') {
                List<PatchLines.Line> del = new ArrayList<>();
                List<PatchLines.Line> add = new ArrayList<>();
                while (i < n && ls.get(i).type == '-') del.add(ls.get(i++));
                while (i < n && ls.get(i).type == '+') add.add(ls.get(i++));
                int k = Math.max(del.size(), add.size());
                for (int j = 0; j < k; j++) {
                    PatchLines.Line a = j < del.size() ? del.get(j) : null;
                    PatchLines.Line b = j < add.size() ? add.get(j) : null;
                    if (a != null && b != null) {
                        WordDiff.Result w = WordDiff.diff(a.text, b.text);
                        out.add(new Row(a, b, null, w.left, w.right));
                    } else {
                        out.add(new Row(a, b, null, null, null));
                    }
                }
            } else {
                i++;
            }
        }
        return out;
    }
}
