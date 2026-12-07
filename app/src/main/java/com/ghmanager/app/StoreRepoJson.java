package com.ghmanager.app;

import org.json.JSONObject;

final class StoreRepoJson {
    private StoreRepoJson() {
    }

    static final String[] SLIM = {"id", "name", "full_name", "description", "html_url", "clone_url",
            "default_branch", "language", "stargazers_count", "forks_count", "pushed_at", "updated_at",
            "created_at", "archived", "fork"};

    static JSONObject slim(JSONObject o) {
        JSONObject r = new JSONObject();
        try {
            for (String k : SLIM) if (o.has(k) && !o.isNull(k)) r.put(k, o.get(k));
            JSONObject own = o.optJSONObject("owner");
            if (own != null) r.put("owner", new JSONObject().put("login", own.optString("login")));
        } catch (Exception ignored) {
        }
        return r;
    }

    static String fullName(JSONObject o) {
        return o.optString("full_name", o.optString("name"));
    }

    static String safeUrl(JSONObject o, String fn) {
        String url = o.optString("html_url", "");
        return SafeUrl.https(url) ? url : "https://github.com/" + fn;
    }

    static long sortValue(JSONObject o, int key) {
        if (key == 0) return o.optLong("stargazers_count");
        if (key == 1) return o.optLong("forks_count");
        return Fmt.parse(Fmt.s(o, "updated_at"));
    }
}
