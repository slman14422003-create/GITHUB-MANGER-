package com.ghmanager.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class PushRules {
    private PushRules() {
    }

    static final String[] KINDS = {"run_ok", "run_fail", "pr_opened", "pr_review", "pr_merged", "issue_opened", "issue_comment", "release"};

    static boolean validKind(String k) {
        return k != null && Arrays.asList(KINDS).contains(k);
    }

    static List<String> csv(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String p : s.split(",")) {
            String t = p.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    static String join(List<String> l) {
        StringBuilder b = new StringBuilder();
        for (String s : l) {
            if (b.length() > 0) b.append(',');
            b.append(s);
        }
        return b.toString();
    }

    static boolean inQuiet(boolean on, int fromMin, int toMin, int nowMin) {
        if (!on || fromMin == toMin) return false;
        if (fromMin < toMin) return nowMin >= fromMin && nowMin < toMin;
        return nowMin >= fromMin || nowMin < toMin;
    }

    static boolean wanted(String kind, String eventsCsv, String repo, String reposCsv) {
        if (!validKind(kind) || repo == null || repo.isEmpty()) return false;
        List<String> events = csv(eventsCsv);
        if (!events.isEmpty() && !events.contains(kind)) return false;
        List<String> repos = csv(reposCsv);
        if (repos.isEmpty()) return true;
        String r = repo.toLowerCase(Locale.ROOT);
        for (String s : repos) if (s.toLowerCase(Locale.ROOT).equals(r)) return true;
        return false;
    }

    static boolean validRepo(String full) {
        if (full == null) return false;
        int cut = full.indexOf('/');
        if (cut <= 0 || cut == full.length() - 1 || full.indexOf('/', cut + 1) >= 0) return false;
        return full.matches("[A-Za-z0-9._-]{1,100}/[A-Za-z0-9._-]{1,100}");
    }

    static boolean needsApp(String action, boolean verifyEnabled, boolean categoryCovered) {
        if (!verifyEnabled) return false;
        if ("approve".equals(action)) return true;
        if ("merge".equals(action) || "rerun".equals(action)) return categoryCovered;
        return false;
    }
}
