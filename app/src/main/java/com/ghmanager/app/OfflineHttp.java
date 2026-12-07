package com.ghmanager.app;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Comparator;

final class OfflineHttp {
    private OfflineHttp() {
    }

    static final class Hit {
        final String body;
        final long at;

        Hit(String body, long at) {
            this.body = body;
            this.at = at;
        }
    }

    private static final long MAX_TOTAL = 48L * 1024 * 1024;
    private static final int MAX_ENTRY = 3 * 1024 * 1024;
    private static int puts = 0;
    static volatile long servedAt = 0;
    static volatile long servedDataAt = 0;

    static boolean isOffline(java.io.IOException e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        if (m.startsWith("Blocked") || m.startsWith("Response too large") || m.equals("Interrupted")) return false;
        return m.equals("No internet connection") || e instanceof UnknownHostException
                || e instanceof SocketTimeoutException || e instanceof ConnectException
                || e instanceof NoRouteToHostException;
    }

    static boolean cacheable(String method, String path, JSONObject body) {
        if ("POST".equals(method) && "/graphql".equals(path)) {
            String q = body == null ? "" : body.optString("query").trim();
            return q.startsWith("query") || q.startsWith("{");
        }
        if (!"GET".equals(method)) return false;
        return rawCacheable(path);
    }

    static boolean rawCacheable(String path) {
        String p = path;
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        if (p.contains("/logs") || p.contains("/zipball") || p.contains("/tarball") || p.contains("/artifacts")
                || p.contains("/secrets") || p.contains("/personal-access-tokens")) return false;
        return p.equals("/user") || p.startsWith("/user/") || p.startsWith("/users/") || p.startsWith("/orgs/")
                || p.startsWith("/notifications") || p.startsWith("/repos/") || p.startsWith("/gists");
    }

    private static File dir(Context c) {
        File d = new File(c.getApplicationContext().getFilesDir(), "offline_http");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    static String key(String acc, String method, String path, JSONObject body) {
        String extra = "POST".equals(method) && body != null ? body.toString() : "";
        return GitSha.sha1(acc + "\n" + method + "\n" + path + "\n" + extra);
    }

    static void put(Context c, String acc, String method, String path, JSONObject body, String resp) {
        if (resp == null || resp.length() > MAX_ENTRY) return;
        try {
            File f = new File(dir(c), key(acc, method, path, body));
            Drafts.writeAtomic(f, System.currentTimeMillis() + "\n" + resp);
            if (++puts % 25 == 0) prune(c);
        } catch (Exception ignored) {
        }
    }

    static Hit get(Context c, String acc, String method, String path, JSONObject body) {
        try {
            File f = new File(dir(c), key(acc, method, path, body));
            if (!f.isFile()) return null;
            String s = Drafts.readAll(f);
            int nl = s.indexOf('\n');
            if (nl <= 0) return null;
            long at = Long.parseLong(s.substring(0, nl));
            f.setLastModified(System.currentTimeMillis());
            return new Hit(s.substring(nl + 1), at);
        } catch (Exception e) {
            return null;
        }
    }

    static void served(long dataAt) {
        servedAt = System.currentTimeMillis();
        servedDataAt = dataAt;
    }

    static void prune(Context c) {
        try {
            File[] fs = dir(c).listFiles();
            if (fs == null) return;
            long total = 0;
            for (File f : fs) total += f.length();
            if (total <= MAX_TOTAL) return;
            Arrays.sort(fs, Comparator.comparingLong(File::lastModified));
            for (File f : fs) {
                if (total <= MAX_TOTAL * 3 / 4) break;
                total -= f.length();
                f.delete();
            }
        } catch (Exception ignored) {
        }
    }

    static void clearAll(Context c) {
        try {
            File[] fs = dir(c).listFiles();
            if (fs != null) for (File f : fs) f.delete();
        } catch (Exception ignored) {
        }
    }
}
