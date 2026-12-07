package com.ghmanager.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

final class PushClient {
    private PushClient() {
    }

    static final String UP_REGISTER = "org.unifiedpush.android.distributor.REGISTER";
    static final String UP_UNREGISTER = "org.unifiedpush.android.distributor.UNREGISTER";
    static final String UP_MESSAGE = "org.unifiedpush.android.connector.MESSAGE";
    static final String UP_ENDPOINT = "org.unifiedpush.android.connector.NEW_ENDPOINT";
    static final String UP_FAILED = "org.unifiedpush.android.connector.REGISTRATION_FAILED";
    static final String UP_UNREGISTERED = "org.unifiedpush.android.connector.UNREGISTERED";

    static final String K_ON = "push_on";
    static final String K_MODE = "push_mode";
    static final String K_PKG = "push_pkg";
    static final String K_TOKEN = "push_token";
    static final String K_ENDPOINT = "push_endpoint";
    static final String K_FCM = "push_fcm_token";
    static final String K_KEY = "push_key_enc";
    static final String K_ID = "push_id";
    static final String K_REPOS = "push_repos";
    static final String K_EVENTS = "push_events";
    static final String K_QON = "push_quiet_on";
    static final String K_QFROM = "push_quiet_from";
    static final String K_QTO = "push_quiet_to";
    static final String K_GROUP = "push_group";
    static final String K_WEAR = "push_wear";
    static final String K_SECRET = "push_secret_enc";
    static final String K_STATE = "push_state";

    static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("gh", Context.MODE_PRIVATE);
    }

    static boolean on(Context c) {
        return sp(c).getBoolean(K_ON, false);
    }

    static String mode(Context c) {
        return sp(c).getString(K_MODE, "up");
    }

    static boolean fcmAvailable() {
        return BuildConfig.FCM_ENABLED;
    }

    private static String random(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x & 0xff));
        return s.toString();
    }

    static String deviceId(Context c) {
        String id = sp(c).getString(K_ID, "");
        if (id == null || id.length() < 16) {
            id = random(16);
            sp(c).edit().putString(K_ID, id).apply();
        }
        return id;
    }

    static String instanceToken(Context c) {
        String t = sp(c).getString(K_TOKEN, "");
        if (t == null || t.length() < 16) {
            t = random(16);
            sp(c).edit().putString(K_TOKEN, t).apply();
        }
        return t;
    }

    static byte[] key(Context c, boolean create) {
        String enc = sp(c).getString(K_KEY, "");
        String b64 = Store.decrypt(enc);
        if (!b64.isEmpty()) {
            try {
                byte[] k = PushCrypto.unb64(b64);
                if (k.length == 32) return k;
            } catch (Exception ignored) {
            }
        }
        if (!create) return null;
        byte[] k = PushCrypto.newKey();
        String stored = Store.encrypt(PushCrypto.b64url(k));
        if (stored.isEmpty()) return null;
        sp(c).edit().putString(K_KEY, stored).apply();
        return k;
    }

    static List<String> distributors(Context c) {
        List<String> out = new ArrayList<>();
        try {
            List<ResolveInfo> l = c.getPackageManager().queryBroadcastReceivers(new Intent(UP_REGISTER), PackageManager.MATCH_ALL);
            for (ResolveInfo r : l) {
                if (r.activityInfo != null && !out.contains(r.activityInfo.packageName)) out.add(r.activityInfo.packageName);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    static void setState(Context c, String s) {
        sp(c).edit().putString(K_STATE, s == null ? "" : s).apply();
    }

    static String state(Context c) {
        return sp(c).getString(K_STATE, "");
    }

    static void startUp(Context c, String pkg) {
        sp(c).edit().putBoolean(K_ON, true).putString(K_MODE, "up").putString(K_PKG, pkg).remove(K_ENDPOINT).apply();
        key(c, true);
        setState(c, "wait");
        Intent i = new Intent(UP_REGISTER).setPackage(pkg);
        i.putExtra("token", instanceToken(c));
        i.putExtra("application", c.getPackageName());
        c.sendBroadcast(i);
    }

    static void startFcm(Context c) {
        if (!fcmAvailable()) return;
        sp(c).edit().putBoolean(K_ON, true).putString(K_MODE, "fcm").apply();
        key(c, true);
        setState(c, "wait");
        try {
            Class<?> k = Class.forName("com.ghmanager.app.FcmBridge");
            k.getMethod("start", Context.class).invoke(null, c.getApplicationContext());
        } catch (Exception e) {
            setState(c, "fail:fcm");
        }
    }

    static void stop(Context c) {
        final Context app = c.getApplicationContext();
        String pkg = sp(app).getString(K_PKG, "");
        String mode = mode(app);
        if ("up".equals(mode) && !pkg.isEmpty()) {
            Intent i = new Intent(UP_UNREGISTER).setPackage(pkg);
            i.putExtra("token", instanceToken(app));
            app.sendBroadcast(i);
        }
        if ("fcm".equals(mode) && fcmAvailable()) {
            try {
                Class.forName("com.ghmanager.app.FcmBridge").getMethod("stop", Context.class).invoke(null, app);
            } catch (Exception ignored) {
            }
        }
        sp(app).edit().putBoolean(K_ON, false).remove(K_ENDPOINT).remove(K_FCM).apply();
        setState(app, "");
        new Thread(() -> post(app, "DELETE", new JSONObject())).start();
    }

    static void onEndpoint(Context c, String endpoint) {
        sp(c).edit().putString(K_ENDPOINT, endpoint).apply();
        syncAsync(c);
    }

    static void onFcmToken(Context c, String token) {
        if (!on(c) || !"fcm".equals(mode(c))) return;
        sp(c).edit().putString(K_FCM, token).apply();
        syncAsync(c);
    }

    static void syncAsync(final Context c) {
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            String err = sync(app);
            setState(app, err == null ? "ok" : "fail:" + err);
        }).start();
    }

    static String sync(Context c) {
        if (!on(c)) return null;
        String mode = mode(c);
        byte[] key = key(c, true);
        if (key == null) return "key";
        try {
            JSONObject b = new JSONObject();
            b.put("id", deviceId(c));
            b.put("type", mode);
            if ("up".equals(mode)) {
                String ep = sp(c).getString(K_ENDPOINT, "");
                if (ep == null || ep.isEmpty()) return "endpoint";
                b.put("endpoint", ep);
            } else {
                String tk = sp(c).getString(K_FCM, "");
                if (tk == null || tk.isEmpty()) return "token";
                b.put("token", tk);
            }
            b.put("key", Base64.encodeToString(key, Base64.NO_WRAP));
            JSONArray repos = new JSONArray();
            for (String r : PushRules.csv(sp(c).getString(K_REPOS, ""))) if (PushRules.validRepo(r)) repos.put(r);
            b.put("repos", repos);
            JSONArray ev = new JSONArray();
            for (String e : PushRules.csv(sp(c).getString(K_EVENTS, ""))) if (PushRules.validKind(e)) ev.put(e);
            b.put("events", ev);
            return post(c, "POST", b);
        } catch (Exception e) {
            return "error";
        }
    }

    private static String post(Context c, String method, JSONObject body) {
        String base = Mirror.clean(Store.mirrorUrl(c));
        String key = Store.mirrorKey(c);
        if (base.isEmpty() || key.isEmpty()) return "mirror";
        if ("DELETE".equals(method)) {
            try {
                body.put("id", deviceId(c));
                body.put("remove", true);
            } catch (Exception ignored) {
            }
        }
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(base + "/push/register").openConnection();
            h.setRequestMethod(method.equals("DELETE") ? "POST" : method);
            h.setConnectTimeout(15000);
            h.setReadTimeout(20000);
            h.setDoOutput(true);
            h.setRequestProperty("X-Mirror-Key", key);
            h.setRequestProperty("Content-Type", "application/json");
            byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream o = h.getOutputStream()) {
                o.write(data);
            }
            int code = h.getResponseCode();
            return code == 200 ? null : "http" + code;
        } catch (Exception e) {
            return "network";
        } finally {
            if (h != null) h.disconnect();
        }
    }
}
