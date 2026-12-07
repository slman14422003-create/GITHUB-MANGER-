package com.ghmanager.app;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WordDiff {
    private WordDiff() {
    }

    private static final Pattern TOKEN = Pattern.compile("\\s+|[\\p{L}\\p{N}_]+|[^\\p{L}\\p{N}_\\s]");
    private static final int MAX_CELLS = 120_000;

    public static final class Result {
        public final List<int[]> left = new ArrayList<>();
        public final List<int[]> right = new ArrayList<>();
    }

    static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        Matcher m = TOKEN.matcher(s);
        while (m.find()) out.add(m.group());
        return out;
    }

    private static void addRange(List<int[]> to, int from, int end) {
        if (end <= from) return;
        if (!to.isEmpty()) {
            int[] last = to.get(to.size() - 1);
            if (last[1] == from) {
                last[1] = end;
                return;
            }
        }
        to.add(new int[]{from, end});
    }

    public static Result diff(String a, String b) {
        Result r = new Result();
        if (a == null) a = "";
        if (b == null) b = "";
        if (a.equals(b)) return r;
        List<String> x = tokens(a);
        List<String> y = tokens(b);
        int n = x.size();
        int m = y.size();
        if ((long) (n + 1) * (m + 1) > MAX_CELLS) {
            addRange(r.left, 0, a.length());
            addRange(r.right, 0, b.length());
            return r;
        }
        int[][] dp = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                dp[i][j] = x.get(i).equals(y.get(j)) ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
            }
        }
        int i = 0;
        int j = 0;
        int ao = 0;
        int bo = 0;
        while (i < n || j < m) {
            if (i < n && j < m && x.get(i).equals(y.get(j))) {
                ao += x.get(i).length();
                bo += y.get(j).length();
                i++;
                j++;
            } else if (j >= m || (i < n && dp[i + 1][j] >= dp[i][j + 1])) {
                int len = x.get(i).length();
                if (!x.get(i).trim().isEmpty() || (i > 0 && i < n - 1)) addRange(r.left, ao, ao + len);
                ao += len;
                i++;
            } else {
                int len = y.get(j).length();
                if (!y.get(j).trim().isEmpty() || (j > 0 && j < m - 1)) addRange(r.right, bo, bo + len);
                bo += len;
                j++;
            }
        }
        return r;
    }
}
