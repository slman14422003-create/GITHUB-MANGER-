package com.ghmanager.app;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

final class StoreText {
    private StoreText() {
    }

    static final int README_MAX = 2500;

    static String compact(long n) {
        if (n < 1000) return String.valueOf(n);
        if (n < 999950) return trim(String.format(Locale.US, "%.1f", n / 1000.0)) + "k";
        return trim(String.format(Locale.US, "%.1f", n / 1000000.0)) + "M";
    }

    static String trim(String s) {
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    static String trimReadme(String md) {
        if (md == null || md.isEmpty()) return "";
        String t = md.replaceAll("(?m)^\\s*(\\[!\\[|!\\[).*$", "").replaceAll("<[^>]+>", "")
                .replaceAll("\\n{3,}", "\n\n").trim();
        if (t.length() > README_MAX) {
            t = t.substring(0, README_MAX);
            int cut = t.lastIndexOf('\n');
            if (cut > README_MAX / 2) t = t.substring(0, cut);
            t = t.trim() + "\n\u2026";
        }
        return t;
    }

    static String languagesText(JSONObject l) {
        if (l == null) return "";
        List<String> names = new ArrayList<>();
        long sum = 0;
        Iterator<String> it = l.keys();
        while (it.hasNext()) {
            String k = it.next();
            names.add(k);
            sum += l.optLong(k);
        }
        if (sum <= 0) return "";
        final JSONObject src = l;
        Collections.sort(names, (x, y) -> Long.compare(src.optLong(y), src.optLong(x)));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.size() && i < 5; i++) {
            if (sb.length() > 0) sb.append(" \u00B7 ");
            sb.append(names.get(i)).append(' ').append(Math.round(100f * src.optLong(names.get(i)) / sum)).append('%');
        }
        return sb.toString();
    }
}
