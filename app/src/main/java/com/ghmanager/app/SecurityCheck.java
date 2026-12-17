package com.ghmanager.app;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class SecurityCheck {
    static final long DAY = 86400000L;
    static final long OLD_DAYS = 365;
    private static final String[] RISKY = {
            "delete_repo", "admin:org", "admin:enterprise", "admin:org_hook", "admin:repo_hook",
            "admin:public_key", "admin:gpg_key", "admin:ssh_signing_key", "delete:packages"
    };

    private SecurityCheck() {
    }

    static List<String> riskyScopes(String scopes) {
        List<String> out = new ArrayList<>();
        if (scopes == null) return out;
        for (String part : scopes.split(",")) {
            String s = part.trim();
            if (s.isEmpty() || out.contains(s)) continue;
            for (String r : RISKY) {
                if (r.equals(s)) {
                    out.add(s);
                    break;
                }
            }
        }
        return out;
    }

    static long ageDays(long createdMs, long nowMs) {
        if (createdMs <= 0 || nowMs <= 0) return -1;
        return Math.max(0, (nowMs - createdMs) / DAY);
    }

    static boolean isOld(long days) {
        return days >= OLD_DAYS;
    }

    static boolean expired(long expiresMs, long nowMs) {
        return expiresMs > 0 && expiresMs <= nowMs;
    }

    static String encode(Set<String> ids) {
        StringBuilder b = new StringBuilder();
        for (String id : ids) {
            if (id == null || id.isEmpty() || id.indexOf(',') >= 0) continue;
            if (b.length() > 0) b.append(',');
            b.append(id);
        }
        return b.toString();
    }

    static Set<String> decode(String s) {
        Set<String> out = new LinkedHashSet<>();
        if (s == null) return out;
        for (String p : s.split(",")) {
            String t = p.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    static boolean isNew(boolean hasBaseline, Set<String> baseline, String id) {
        return hasBaseline && !baseline.contains(id);
    }
}
