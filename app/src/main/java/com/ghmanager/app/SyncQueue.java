package com.ghmanager.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.ghmanager.app.GitHubApi.ApiException;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

final class SyncQueue {
    private SyncQueue() {
    }

    static final class Item {
        String id = "";
        String acc = "";
        String method = "";
        String path = "";
        String label = "";
        String state = "pending";
        String error = "";
        JSONObject body;
        long at;
        int tries;
    }

    static final class Outcome {
        int done;
        int retry;
        int failed;
        boolean unauthorized;
    }

    private static final ThreadLocal<Boolean> REPLAY = new ThreadLocal<>();
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern ISSUES = Pattern.compile("^/repos/[^/]+/[^/]+/issues$");
    private static final Pattern COMMENT = Pattern.compile("^/repos/[^/]+/[^/]+/issues/\\d+/comments$");
    private static final Pattern ISSUE = Pattern.compile("^/repos/[^/]+/[^/]+/issues/\\d+$");
    private static final Pattern STAR = Pattern.compile("^/user/starred/[^/]+/[^/]+$");
    private static final Pattern FOLLOW = Pattern.compile("^/user/following/[^/]+$");
    private static final Pattern THREAD = Pattern.compile("^/notifications/threads/[^/]+(/subscription)?$");

    static boolean replaying() {
        return Boolean.TRUE.equals(REPLAY.get());
    }

    static void listen(Runnable r) {
        if (r != null && !LISTENERS.contains(r)) LISTENERS.add(r);
    }

    static void unlisten(Runnable r) {
        LISTENERS.remove(r);
    }

    static void changed() {
        MAIN.post(() -> {
            for (Runnable r : LISTENERS) {
                try {
                    r.run();
                } catch (Exception ignored) {
                }
            }
        });
    }

    static boolean queueable(String method, String path) {
        String p = path;
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        switch (method) {
            case "POST":
                return ISSUES.matcher(p).matches() || COMMENT.matcher(p).matches();
            case "PATCH":
                return ISSUE.matcher(p).matches() || THREAD.matcher(p).matches();
            case "PUT":
                return STAR.matcher(p).matches() || FOLLOW.matcher(p).matches() || THREAD.matcher(p).matches()
                        || p.equals("/notifications");
            case "DELETE":
                return STAR.matcher(p).matches() || FOLLOW.matcher(p).matches() || THREAD.matcher(p).matches();
            default:
                return false;
        }
    }

    static String describe(String method, String path) {
        String p = path.replaceFirst("^/repos/", "");
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        return method + " " + p;
    }

    private static File dir(Context c) {
        File d = new File(c.getApplicationContext().getFilesDir(), "syncq");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    private static void save(Context c, Item it) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", it.id);
        o.put("acc", it.acc);
        o.put("method", it.method);
        o.put("path", it.path);
        o.put("label", it.label);
        o.put("state", it.state);
        o.put("error", it.error);
        o.put("at", it.at);
        o.put("tries", it.tries);
        if (it.body != null) o.put("body", it.body);
        Drafts.writeAtomic(new File(dir(c), it.id + ".json"), o.toString());
    }

    static synchronized Item offer(Context c, String acc, String method, String path, JSONObject body) {
        Item it = new Item();
        it.id = UUID.randomUUID().toString().replace("-", "");
        it.acc = acc;
        it.method = method;
        it.path = path;
        it.body = body;
        it.label = describe(method, path);
        it.at = System.currentTimeMillis();
        try {
            save(c, it);
        } catch (Exception e) {
            return null;
        }
        SyncQueueJob.schedule(c);
        changed();
        return it;
    }

    static synchronized List<Item> list(Context c) {
        List<Item> out = new ArrayList<>();
        File[] fs = dir(c).listFiles();
        if (fs == null) return out;
        for (File f : fs) {
            if (!f.getName().endsWith(".json")) continue;
            try {
                JSONObject o = new JSONObject(Drafts.readAll(f));
                Item it = new Item();
                it.id = o.optString("id");
                it.acc = o.optString("acc");
                it.method = o.optString("method");
                it.path = o.optString("path");
                it.label = o.optString("label");
                it.state = o.optString("state", "pending");
                it.error = o.optString("error");
                it.at = o.optLong("at");
                it.tries = o.optInt("tries");
                it.body = o.optJSONObject("body");
                if (!it.id.isEmpty()) out.add(it);
            } catch (Exception ignored) {
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(a.at, b.at));
        return out;
    }

    static int count(Context c) {
        return list(c).size();
    }

    static int pendingCount(Context c) {
        int n = 0;
        for (Item it : list(c)) if ("pending".equals(it.state)) n++;
        return n;
    }

    static synchronized void remove(Context c, String id) {
        new File(dir(c), id + ".json").delete();
        changed();
    }

    static synchronized void retry(Context c, Item it) {
        it.state = "pending";
        it.error = "";
        try {
            save(c, it);
        } catch (Exception ignored) {
        }
        SyncQueueJob.schedule(c);
        changed();
    }

    static void clearAll(Context c) {
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) f.delete();
        SyncQueueJob.cancel(c);
        changed();
    }

    static Outcome run(Context c) {
        Outcome o = new Outcome();
        Accounts.Acc act = Accounts.active(c);
        if (act == null) return o;
        ApiCore core = new ApiCore(c);
        for (Item it : list(c)) {
            if (!"pending".equals(it.state) || !act.id.equals(it.acc)) continue;
            REPLAY.set(Boolean.TRUE);
            try {
                core.request(it.method, it.path, it.body);
                remove(c, it.id);
                o.done++;
            } catch (ApiException e) {
                if (e.code == 401) {
                    o.unauthorized = true;
                    break;
                }
                if (e.code == 429 || e.code >= 500 || (e.code == 403 && e.waitMs > 0)) {
                    o.retry++;
                    break;
                }
                it.state = "failed";
                it.error = e.getMessage() == null ? String.valueOf(e.code) : e.getMessage();
                it.tries++;
                try {
                    save(c, it);
                } catch (Exception ignored) {
                }
                o.failed++;
            } catch (IOException e) {
                o.retry++;
                break;
            } finally {
                REPLAY.remove();
            }
        }
        changed();
        return o;
    }
}
