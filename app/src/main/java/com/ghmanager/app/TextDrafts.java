package com.ghmanager.app;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class TextDrafts {
    private TextDrafts() {
    }

    private static final String PREFS = "gh_textdrafts";
    private static final int MAX_CHARS = 200000;
    private static final int MAX_KEEP = 200;
    private static final long MAX_AGE = 30L * 24 * 3600 * 1000;
    private static final long SENT_GRACE = 60000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<Object[]> SENT = new ArrayList<>();

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String get(Context c, String key) {
        try {
            String enc = sp(c).getString("d_" + key, null);
            if (enc == null) return null;
            return Store.decrypt(enc);
        } catch (Exception e) {
            return null;
        }
    }

    static void put(Context c, String key, String text) {
        try {
            if (text == null || text.trim().isEmpty()) {
                clear(c, key);
                return;
            }
            if (text.length() > MAX_CHARS) text = text.substring(0, MAX_CHARS);
            String enc = Store.encrypt(text);
            if (enc == null || enc.isEmpty()) return;
            sp(c).edit().putString("d_" + key, enc).putLong("t_" + key, System.currentTimeMillis()).apply();
        } catch (Exception ignored) {
        }
    }

    static void clear(Context c, String key) {
        sp(c).edit().remove("d_" + key).remove("t_" + key).apply();
    }

    static void clearAll(Context c) {
        sp(c).edit().clear().apply();
    }

    static void prune(Context c) {
        try {
            SharedPreferences p = sp(c);
            Map<String, ?> all = p.getAll();
            SharedPreferences.Editor e = p.edit();
            long now = System.currentTimeMillis();
            int live = 0;
            for (Map.Entry<String, ?> en : all.entrySet()) {
                if (!en.getKey().startsWith("t_") || !(en.getValue() instanceof Long)) continue;
                String k = en.getKey().substring(2);
                if (now - (Long) en.getValue() > MAX_AGE || ++live > MAX_KEEP) {
                    e.remove("d_" + k).remove("t_" + k);
                }
            }
            e.apply();
        } catch (Exception ignored) {
        }
    }

    static void failed() {
        synchronized (SENT) {
            SENT.clear();
        }
    }

    private static void sent(final Context c, final List<String> keys) {
        final Object[] entry = {keys};
        synchronized (SENT) {
            SENT.add(entry);
        }
        MAIN.postDelayed(() -> {
            boolean still;
            synchronized (SENT) {
                still = SENT.remove(entry);
            }
            if (still) for (String k : keys) clear(c, k);
        }, SENT_GRACE);
    }

    private static Activity activity(Context c) {
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    private static void collect(View v, List<EditText> out) {
        if (v instanceof EditText) {
            out.add((EditText) v);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private static boolean eligible(Context c, EditText e) {
        if (Boolean.TRUE.equals(e.getTag(R.id.tag_nodraft))) return false;
        int type = e.getInputType();
        int variation = type & InputType.TYPE_MASK_VARIATION;
        if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                || (type & InputType.TYPE_CLASS_NUMBER) != 0) return false;
        if (Boolean.TRUE.equals(e.getTag(R.id.tag_draft))) return true;
        if ((type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) return true;
        CharSequence h = e.getHint();
        if (h == null) return false;
        return h.toString().contentEquals(c.getString(R.string.issue_title))
                || h.toString().contentEquals(c.getString(R.string.commit_message));
    }

    static final class Session {
        private final Context ctx;
        private final List<String> keys = new ArrayList<>();

        Session(Context ctx) {
            this.ctx = ctx;
        }

        void commit() {
            if (!keys.isEmpty()) sent(ctx.getApplicationContext(), new ArrayList<>(keys));
        }
    }

    static Session open(final Context c, CharSequence title, View root) {
        if (root == null) return null;
        try {
            List<EditText> fields = new ArrayList<>();
            collect(root, fields);
            if (fields.isEmpty()) return null;
            Activity a = activity(c);
            String acc = Accounts.activeId(c);
            String scope = "";
            if (a != null) {
                android.content.Intent i = a.getIntent();
                scope = a.getClass().getSimpleName();
                if (i != null) {
                    scope += "|" + i.getStringExtra("owner") + "/" + i.getStringExtra("repo")
                            + "#" + i.getLongExtra("number", 0) + "@" + i.getStringExtra("path");
                }
            }
            final Session s = new Session(c);
            boolean restored = false;
            int idx = 0;
            for (final EditText e : fields) {
                int n = idx++;
                if (!eligible(c, e)) continue;
                final String key = GitSha.sha1(acc + "|" + scope + "|" + title + "|" + n);
                s.keys.add(key);
                if (e.getText().length() == 0) {
                    String d = get(c, key);
                    if (d != null && !d.isEmpty()) {
                        e.setText(d);
                        e.setSelection(d.length());
                        restored = true;
                    }
                }
                final Runnable[] pending = new Runnable[1];
                e.addTextChangedListener(new TextWatcher() {
                    @Override
                    public void beforeTextChanged(CharSequence x, int a1, int b, int c1) {
                    }

                    @Override
                    public void onTextChanged(CharSequence x, int a1, int b, int c1) {
                    }

                    @Override
                    public void afterTextChanged(final Editable ed) {
                        if (pending[0] != null) MAIN.removeCallbacks(pending[0]);
                        pending[0] = () -> put(c, key, ed.toString());
                        MAIN.postDelayed(pending[0], 500);
                    }
                });
            }
            if (s.keys.isEmpty()) return null;
            if (restored) Toast.makeText(c, R.string.dr2_restored, Toast.LENGTH_SHORT).show();
            return s;
        } catch (Exception e) {
            return null;
        }
    }
}
