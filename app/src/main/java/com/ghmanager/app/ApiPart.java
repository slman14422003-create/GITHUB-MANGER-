package com.ghmanager.app;

import com.ghmanager.app.GitHubApi.ApiException;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.HttpURLConnection;

abstract class ApiPart {
    final ApiCore core;

    ApiPart(ApiCore core) {
        this.core = core;
    }

    final String request(String method, String path, JSONObject body) throws IOException, ApiException {
        return core.request(method, path, body);
    }

    final JSONObject obj(String path) throws Exception {
        return core.obj(path);
    }

    final JSONArray arr(String path) throws Exception {
        return core.arr(path);
    }

    final JSONObject gql(String query, JSONObject vars) throws Exception {
        JSONObject b = new JSONObject();
        b.put("query", query);
        if (vars != null) b.put("variables", vars);
        JSONObject res = new JSONObject(request("POST", "/graphql", b));
        JSONArray errs = res.optJSONArray("errors");
        if (errs != null && errs.length() > 0 && res.optJSONObject("data") == null) {
            throw ApiParse.graphqlError(errs);
        }
        JSONObject d = res.optJSONObject("data");
        return d == null ? new JSONObject() : d;
    }

    final JSONObject optObj(String path) throws Exception {
        try {
            return core.obj(path);
        } catch (ApiException e) {
            if (e.code == 404) return null;
            throw e;
        }
    }

    final String text(String path, String accept) throws Exception {
        final android.content.Context lc = core.context();
        final String acc = core.auth.accId();
        final String method = "RAW " + accept;
        try {
            java.net.HttpURLConnection c = core.openDownload(path, accept);
            try {
                String s = ApiCore.readAll(c.getInputStream());
                if (lc != null && s.length() <= 1024 * 1024 && OfflineHttp.rawCacheable(path)) {
                    OfflineHttp.put(lc, acc, method, path, null, s);
                }
                return s;
            } finally {
                c.disconnect();
            }
        } catch (IOException e) {
            if (lc != null && OfflineHttp.isOffline(e)) {
                OfflineHttp.Hit h = OfflineHttp.get(lc, acc, method, path, null);
                if (h != null) {
                    OfflineHttp.served(h.at);
                    return h.body;
                }
            }
            throw e;
        }
    }

    final HttpURLConnection open(String method, String url, String accept, boolean api) throws IOException {
        return core.open(method, url, accept, api);
    }

    final HttpURLConnection openDownload(String path, String accept) throws Exception {
        return core.openDownload(path, accept);
    }
}
