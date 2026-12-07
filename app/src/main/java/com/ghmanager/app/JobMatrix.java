package com.ghmanager.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class JobMatrix {
    private JobMatrix() {
    }

    private static final Pattern NAME = Pattern.compile("^(.*?) \\((.+)\\)$");

    public static final class Entry {
        public final String label;
        public final JSONObject job;

        Entry(String label, JSONObject job) {
            this.label = label;
            this.job = job;
        }
    }

    public static final class Group {
        public final String name;
        public final List<Entry> entries = new ArrayList<>();

        Group(String name) {
            this.name = name;
        }

        public boolean isMatrix() {
            return entries.size() > 1 || (entries.size() == 1 && !entries.get(0).label.isEmpty());
        }

        public int[] counts() {
            int ok = 0;
            int fail = 0;
            int pending = 0;
            for (Entry e : entries) {
                int s = ChecksSummary.runState(e.job);
                if (s == ChecksSummary.OK) ok++;
                else if (s == ChecksSummary.FAIL) fail++;
                else pending++;
            }
            return new int[]{ok, fail, pending};
        }
    }

    public static List<Group> group(JSONArray jobs) {
        Map<String, Group> map = new LinkedHashMap<>();
        for (int i = 0; jobs != null && i < jobs.length(); i++) {
            JSONObject j = jobs.optJSONObject(i);
            if (j == null) continue;
            String name = j.optString("name");
            String base = name;
            String label = "";
            Matcher m = NAME.matcher(name);
            if (m.matches()) {
                base = m.group(1);
                label = m.group(2);
            }
            Group g = map.get(base);
            if (g == null) {
                g = new Group(base);
                map.put(base, g);
            }
            g.entries.add(new Entry(label, j));
        }
        return new ArrayList<>(map.values());
    }
}
