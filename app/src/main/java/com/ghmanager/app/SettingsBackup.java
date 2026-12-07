package com.ghmanager.app;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class SettingsBackup {
    private SettingsBackup() {
    }

    static final int BOOL = 0;
    static final int INT = 1;
    static final int STR = 2;

    static final class Spec {
        final int type;
        final int min;
        final int max;
        final Set<String> values;

        Spec(int type, int min, int max, String... values) {
            this.type = type;
            this.min = min;
            this.max = max;
            this.values = values.length == 0 ? null : new HashSet<>(Arrays.asList(values));
        }
    }

    static final String HEADER = "ghm-settings 1";
    private static final Map<String, Spec> ALLOW = new LinkedHashMap<>();

    static {
        ALLOW.put("upd_auto", new Spec(BOOL, 0, 0));
        ALLOW.put("upd_pre", new Spec(BOOL, 0, 0));
        ALLOW.put("semo_ai_on", new Spec(BOOL, 0, 0));
        ALLOW.put("upd_lang", new Spec(STR, 0, 0, "system", "ar", "en"));
        ALLOW.put("upd_ask_save", new Spec(BOOL, 0, 0));
        ALLOW.put("dl_direct", new Spec(BOOL, 0, 0));
        ALLOW.put("upd_repo_sort", new Spec(INT, 0, 9));
        ALLOW.put("upd_wifi_only", new Spec(BOOL, 0, 0));
        ALLOW.put("upd_theme", new Spec(INT, 0, 9));
        ALLOW.put("upd_run_notify", new Spec(BOOL, 0, 0));
        ALLOW.put("upd_file_sort", new Spec(INT, 0, 9));
        ALLOW.put("upd_file_grid", new Spec(BOOL, 0, 0));
        ALLOW.put("block_shots", new Spec(BOOL, 0, 0));
        ALLOW.put("upd_syntax", new Spec(BOOL, 0, 0));
        ALLOW.put("push_quiet_on", new Spec(BOOL, 0, 0));
        ALLOW.put("push_quiet_from", new Spec(INT, 0, 1439));
        ALLOW.put("push_quiet_to", new Spec(INT, 0, 1439));
        ALLOW.put("push_group", new Spec(BOOL, 0, 0));
        ALLOW.put("push_wear", new Spec(BOOL, 0, 0));
        ALLOW.put("push_events", new Spec(STR, 0, 200));
    }

    static Set<String> allowedKeys() {
        return java.util.Collections.unmodifiableSet(ALLOW.keySet());
    }

    static boolean allowed(String key) {
        return key != null && ALLOW.containsKey(key);
    }

    static boolean valid(String key, Object v) {
        Spec s = ALLOW.get(key);
        if (s == null || v == null) return false;
        switch (s.type) {
            case BOOL:
                return v instanceof Boolean;
            case INT:
                if (!(v instanceof Integer)) return false;
                int i = (Integer) v;
                return i >= s.min && i <= s.max;
            default:
                if (!(v instanceof String)) return false;
                String t = (String) v;
                if (s.values != null) return s.values.contains(t);
                if (t.length() > s.max) return false;
                for (int k = 0; k < t.length(); k++) {
                    char c = t.charAt(k);
                    if (!(c >= 'a' && c <= 'z') && !(c >= 'A' && c <= 'Z') && !(c >= '0' && c <= '9') && c != ',' && c != '_' && c != '-' && c != ':')
                        return false;
                }
                return true;
        }
    }

    static String serialize(Map<String, ?> prefs) {
        StringBuilder b = new StringBuilder(HEADER).append('\n');
        for (String k : ALLOW.keySet()) {
            Object v = prefs.get(k);
            if (!valid(k, v)) continue;
            Spec s = ALLOW.get(k);
            b.append(s.type == BOOL ? 'b' : s.type == INT ? 'i' : 's').append('|').append(k).append('|');
            if (s.type == STR) {
                try {
                    b.append(URLEncoder.encode((String) v, "UTF-8"));
                } catch (UnsupportedEncodingException e) {
                    return "";
                }
            } else b.append(v);
            b.append('\n');
        }
        return b.toString();
    }

    static Map<String, Object> parse(String text) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (text == null) return out;
        String[] lines = text.split("\n");
        if (lines.length == 0 || !lines[0].equals(HEADER)) return out;
        for (int n = 1; n < lines.length && n < 500; n++) {
            String[] p = lines[n].split("\\|", 3);
            if (p.length != 3 || p[0].length() != 1 || !allowed(p[1]) || out.containsKey(p[1])) continue;
            Spec s = ALLOW.get(p[1]);
            Object v = null;
            try {
                if (s.type == BOOL && p[0].equals("b")) {
                    if (p[2].equals("true")) v = Boolean.TRUE;
                    else if (p[2].equals("false")) v = Boolean.FALSE;
                } else if (s.type == INT && p[0].equals("i")) {
                    if (p[2].length() <= 9) v = Integer.valueOf(p[2]);
                } else if (s.type == STR && p[0].equals("s")) {
                    v = URLDecoder.decode(p[2], "UTF-8");
                }
            } catch (Exception e) {
                v = null;
            }
            if (valid(p[1], v)) out.put(p[1], v);
        }
        return out;
    }
}
