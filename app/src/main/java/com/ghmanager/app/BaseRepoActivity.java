package com.ghmanager.app;

import java.util.List;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Shared plumbing for every repository screen: API client, threading, dialogs, downloads. */
public abstract class BaseRepoActivity extends AppCompatActivity {

    protected interface Job {
        void run() throws Exception;
    }

    protected interface Source {
        HttpURLConnection open() throws Exception;
    }

    protected GitHubApi api;
    protected String owner;
    protected String repo;
    protected String branch;

    protected final ExecutorService io = Executors.newFixedThreadPool(3);
    protected final Handler ui = new Handler(Looper.getMainLooper());

    protected AlertDialog progressDialog;
    protected IosSpinner progressSpinner;
    protected TextView progressText;
    protected boolean busy = false;
    private final RepoDispatch dispatch = new RepoDispatch(this);
    private final RepoRestore restore = new RepoRestore(this);
    final RepoApkInstall apkInstall = new RepoApkInstall(this);

    protected TextView titleView;
    protected TextView subtitleView;
    protected TextView statusView;
    protected TextView emptyView;
    protected ImageButton btnA1;
    protected ImageButton btnA2;
    protected ImageButton btnA3;
    protected ImageButton btnRefresh;
    protected View loadingBar;
    protected ListView listView;
    protected androidx.swiperefreshlayout.widget.SwipeRefreshLayout swipe;
    protected RowAdapter adapter;
    protected LinearLayout chipRow;
    protected View filterScroll;
    protected TextView stateSub;
    protected TextView stateRetry;
    protected long dataAt = 0;
    protected boolean canWrite = true;
    private boolean accessResolved = false;
    private boolean accessFailed = false;
    private boolean errorState = false;

    private ActivityResultLauncher<Intent> saveLauncher;
    private Source pendingSource;
    private boolean pendingExtractApk;
    private String pendingName;
    private boolean tokenDialogShown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Themes.apply(this);
        super.onCreate(savedInstanceState);
        // The save location is chosen in the app's OWN file manager (never the system picker).
        saveLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
            Source s = pendingSource;
            boolean extract = pendingExtractApk;
            String name = pendingName;
            pendingSource = null;
            pendingExtractApk = false;
            pendingName = null;
            Intent d = res.getData();
            if (res.getResultCode() != RESULT_OK || d == null || s == null || name == null) return;
            java.util.ArrayList<String> paths = d.getStringArrayListExtra("paths");
            if (paths == null || paths.isEmpty()) return;
            java.io.File dir = new java.io.File(paths.get(0));
            runDownload(FreeFile.reserve(dir, name), s, extract);
        });
        Intent i = getIntent();
        owner = i.getStringExtra("owner");
        repo = i.getStringExtra("repo");
        branch = i.getStringExtra("branch");
        if (branch == null || branch.isEmpty()) branch = "main";
        api = new GitHubApi(this);
        Perms.ensureNotifications(this);
        Boolean known = RepoAccess.known(owner, repo);
        if (known != null) {
            canWrite = known;
            accessResolved = true;
        } else if (i.hasExtra("canWrite")) {
            canWrite = i.getBooleanExtra("canWrite", false);
        }
        if (!accessResolved) resolveAccess();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Boolean k = RepoAccess.known(owner, repo);
        if (k != null) {
            if (k != canWrite || !accessResolved) applyAccess(k);
        } else if (accessFailed) {
            accessFailed = false;
            resolveAccess();
        }
    }

    private void resolveAccess() {
        if (owner == null || owner.isEmpty() || repo == null || repo.isEmpty()) return;
        io.execute(() -> {
            boolean w;
            boolean failed = false;
            try {
                w = RepoAccess.fromJson(api.getRepo(owner, repo));
            } catch (Exception e) {
                w = false;
                failed = true;
            }
            final boolean fw = w;
            final boolean ff = failed;
            post(() -> {
                applyAccess(fw);
                accessFailed = ff;
            });
        });
    }

    protected void retargetAccess(Intent i) {
        accessFailed = false;
        accessResolved = false;
        Boolean k = RepoAccess.known(owner, repo);
        if (k != null) {
            applyAccess(k);
            return;
        }
        if (i != null && i.hasExtra("canWrite")) canWrite = i.getBooleanExtra("canWrite", false);
        resolveAccess();
    }

    protected void adoptRepoJson(JSONObject r) {
        if (r == null) return;
        RepoAccess.recordJson(owner, repo, r);
        applyAccess(RepoAccess.fromJson(r));
    }

    protected void applyAccess(boolean w) {
        boolean first = !accessResolved;
        boolean changed = canWrite != w;
        accessResolved = true;
        accessFailed = false;
        canWrite = w;
        updateAccessBadge();
        if (changed || first) onAccessChanged();
    }

    protected void onAccessChanged() {
    }

    protected boolean requireWrite() {
        Boolean k = RepoAccess.known(owner, repo);
        if (canWrite && (k == null || k)) return true;
        toast(R.string.read_only_blocked);
        return false;
    }

    protected void updateAccessBadge() {
        View t = findViewById(R.id.title);
        if (t == null || !(t.getParent() instanceof LinearLayout)) return;
        LinearLayout col = (LinearLayout) t.getParent();
        View existing = col.findViewWithTag("ro_badge");
        boolean show = !canWrite && owner != null && !owner.isEmpty();
        if (!show) {
            if (existing != null) existing.setVisibility(View.GONE);
            return;
        }
        if (existing != null) {
            existing.setVisibility(View.VISIBLE);
            return;
        }
        TextView b = new TextView(this);
        b.setTag("ro_badge");
        b.setText(R.string.read_only_badge);
        b.setTextSize(11);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setSingleLine(true);
        int c = Ui.color(this, R.color.warn);
        b.setTextColor(c);
        b.setPadding(Ui.dp(this, 9), Ui.dp(this, 2), Ui.dp(this, 9), Ui.dp(this, 2));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.radius(this, R.dimen.radius_pill));
        g.setColor((c & 0x00FFFFFF) | 0x26000000);
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Ui.dp(this, 3);
        col.addView(b, lp);
    }

    // ------------------------------------------------------------------ header / list

    protected void bindHeader(String title, String subtitle) {
        titleView = findViewById(R.id.title);
        subtitleView = findViewById(R.id.subtitle);
        titleView.setText(title);
        setSubtitle(subtitle);
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        btnA1 = findViewById(R.id.btnA1);
        btnA2 = findViewById(R.id.btnA2);
        btnA3 = findViewById(R.id.btnA3);
        btnRefresh = findViewById(R.id.btnRefresh);
        Ui.press(this, findViewById(R.id.btnBack));
        Ui.press(this, btnA1);
        Ui.press(this, btnA2);
        Ui.press(this, btnA3);
        Ui.press(this, btnRefresh);
        loadingBar = findViewById(R.id.loading);
        if (loadingBar instanceof ProgressBar) Ui.tint(this, (ProgressBar) loadingBar);
        View rows = findViewById(R.id.content);
        if (rows instanceof android.view.ViewGroup) Ui.autoGroup(this, (android.view.ViewGroup) rows);
        updateAccessBadge();
    }

    // ------------------------------------------------------------------ fast navigation

    /** True when leaving to the repository root must first ask about unsaved work. */
    protected boolean confirmLeave(Runnable proceed) {
        proceed.run();
        return true;
    }

    protected void goRepoRoot() {
        confirmLeave(() -> {
            Intent i = repoIntent(RepoHomeActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        });
    }

    /** Adds the "root" icon right after the back button and makes a long press on back jump to the root too. */
    protected void wireRootNav() {
        View back = findViewById(R.id.btnBack);
        if (back == null) return;
        back.setOnLongClickListener(v -> {
            goRepoRoot();
            return true;
        });
        if (!(back.getParent() instanceof LinearLayout) || findViewById(R.id.btnRoot) != null) return;
        LinearLayout row = (LinearLayout) back.getParent();
        ImageButton root = new ImageButton(this, null, 0, R.style.IconButton);
        root.setId(R.id.btnRoot);
        root.setImageResource(R.drawable.ic_root);
        root.setContentDescription(getString(R.string.repo_root));
        LinearLayout.LayoutParams rootLp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        rootLp.setMarginStart(Ui.dp(this, 8));
        rootLp.setMarginEnd(Ui.dp(this, 4));
        root.setLayoutParams(rootLp);
        root.setOnClickListener(v -> goRepoRoot());
        Ui.press(this, root);
        row.addView(root, row.indexOfChild(back) + 1);
    }

    /** Path as tappable segments: repo > src > main. Each tap reports the folder path of that segment. */
    protected interface CrumbListener {
        void onCrumb(String path);
    }

    protected CharSequence crumbs(String path, final CrumbListener l) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        final int accent = Ui.color(this, R.color.accent_text);
        appendCrumb(sb, repo == null ? "/" : repo, "", accent, l);
        if (path != null && !path.isEmpty()) {
            String[] parts = path.split("/");
            StringBuilder acc = new StringBuilder();
            for (String part : parts) {
                if (part.isEmpty()) continue;
                if (acc.length() > 0) acc.append('/');
                acc.append(part);
                sb.append("  \u203A  ");
                appendCrumb(sb, part, acc.toString(), accent, l);
            }
        }
        return sb;
    }

    private void appendCrumb(android.text.SpannableStringBuilder sb, String label, final String target,
                             final int color, final CrumbListener l) {
        int start = sb.length();
        sb.append(label);
        sb.setSpan(new android.text.style.ClickableSpan() {
            @Override
            public void onClick(View widget) {
                l.onCrumb(target);
            }

            @Override
            public void updateDrawState(android.text.TextPaint ds) {
                ds.setColor(color);
                ds.setUnderlineText(false);
            }
        }, start, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    protected void setSubtitle(String s) {
        if (subtitleView == null) return;
        if (s == null || s.isEmpty()) {
            subtitleView.setVisibility(View.GONE);
        } else {
            subtitleView.setText(s);
            subtitleView.setVisibility(View.VISIBLE);
        }
    }

    protected void action(ImageButton b, int icon, int desc, View.OnClickListener l) {
        b.setImageResource(icon);
        b.setContentDescription(getString(desc));
        b.setVisibility(View.VISIBLE);
        b.setOnClickListener(l);
    }

    private View skeletonView;
    protected boolean customSkeleton = false;

    protected int skeletonKind() {
        return ShimmerView.ROWS;
    }

    protected boolean hasData() {
        return adapter != null && adapter.getCount() > 0;
    }

    private void skeleton(boolean on) {
        if (customSkeleton || swipe == null || listView == null) return;
        android.widget.ListAdapter shownAdapter = listView.getAdapter();
        if (shownAdapter instanceof android.widget.HeaderViewListAdapter)
            shownAdapter = ((android.widget.HeaderViewListAdapter) shownAdapter).getWrappedAdapter();
        if (shownAdapter == null) return;
        android.view.ViewParent pr = swipe.getParent();
        if (!(pr instanceof android.widget.FrameLayout)) return;
        android.widget.FrameLayout parent = (android.widget.FrameLayout) pr;
        if (on && shownAdapter.getCount() == 0) {
            if (skeletonView == null) {
                skeletonView = new ShimmerView(this, skeletonKind());
                parent.addView(skeletonView, parent.indexOfChild(swipe) + 1,
                        new android.widget.FrameLayout.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
            }
            skeletonView.setVisibility(View.VISIBLE);
            skeletonView.invalidate();
            if (emptyView != null) emptyView.setVisibility(View.GONE);
            if (stateRetry != null) stateRetry.setVisibility(View.GONE);
            if (stateSub != null) stateSub.setVisibility(View.GONE);
        } else if (skeletonView != null) {
            skeletonView.setVisibility(View.GONE);
        }
    }

    protected void loading(boolean on) {
        if (on && errorState) hideErrorState();
        skeleton(on);
        if (loadingBar != null) loadingBar.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        if (!on && swipe != null && swipe.isRefreshing()) swipe.setRefreshing(false);
    }

    protected void initList() {
        listView = findViewById(R.id.list);
        adapter = new RowAdapter(this);
        listView.setAdapter(adapter);
        initChrome();
    }

    protected void initChrome() {
        statusView = findViewById(R.id.status);
        emptyView = findViewById(R.id.empty);
        stateSub = findViewById(R.id.stateSub);
        stateRetry = findViewById(R.id.stateRetry);
        chipRow = findViewById(R.id.chipRow);
        filterScroll = findViewById(R.id.filterScroll);
        if (stateRetry != null) {
            stateRetry.setOnClickListener(v -> {
                hideErrorState();
                if (stateRetry != null) stateRetry.setVisibility(View.GONE);
                if (btnRefresh != null) btnRefresh.performClick();
            });
        }
        swipe = findViewById(R.id.swipe);
        if (swipe != null) {
            final androidx.swiperefreshlayout.widget.SwipeRefreshLayout sw = swipe;
            sw.setColorSchemeColors(Ui.color(this, R.color.accent));
            sw.setProgressBackgroundColorSchemeColor(Ui.color(this, R.color.surface_high));
            sw.setOnRefreshListener(() -> {
                // same action as the refresh button, so every screen keeps its own reload logic
                if (btnRefresh != null && btnRefresh.isEnabled()) btnRefresh.performClick();
                // safety net: a screen that never calls loading(false) must not leave the spinner running
                sw.postDelayed(() -> sw.setRefreshing(false), 10000);
            });
        }
    }

    protected void showStatus(String text) {
        if (statusView == null) return;
        if (errorBar != null) errorBar.setVisibility(View.GONE);
        if ((text == null || text.isEmpty()) && errorState) hideErrorState();
        if (text == null || text.isEmpty()) {
            statusView.setVisibility(View.GONE);
        } else {
            statusView.setText(text);
            statusView.setVisibility(View.VISIBLE);
        }
    }

    protected void showEmpty(boolean show, int textRes) {
        showEmpty(show, textRes, R.drawable.ic_inbox);
    }

    protected void showEmpty(boolean show, int textRes, int iconRes) {
        if (emptyView == null) return;
        boolean was = emptyView.getVisibility() == View.VISIBLE;
        errorState = false;
        emptyView.setText(textRes);
        Fx.emptyState(emptyView, iconRes);
        if (show && !was) Fx.reveal(emptyView);
        else emptyView.setVisibility(show ? View.VISIBLE : View.GONE);
        if (stateSub != null) stateSub.setVisibility(View.GONE);
        if (stateRetry != null) {
            boolean canRetry = show && btnRefresh != null && btnRefresh.isEnabled();
            stateRetry.setText(R.string.refresh);
            stateRetry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
        }
    }

    protected boolean isOffline(Exception e) {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            if (ni == null || !ni.isConnected()) return true;
        } catch (Exception ignored) {
        }
        return !(e instanceof GitHubApi.ApiException);
    }

    protected void showErrorState(Exception e, String msg) {
        if (emptyView == null) {
            showStatus(msg);
            showErrorBar(e, msg);
            return;
        }
        boolean offline = isOffline(e);
        errorState = true;
        emptyView.setText(offline ? getString(R.string.state_offline)
                : getString(R.string.state_error) + "\n" + msg);
        Fx.emptyState(emptyView, R.drawable.ic_cloud_off);
        Fx.reveal(emptyView);
        if (stateSub != null) {
            if (dataAt > 0) {
                stateSub.setText(getString(R.string.cache_saved, Fmt.agoMs(dataAt)));
                stateSub.setVisibility(View.VISIBLE);
            } else {
                stateSub.setVisibility(View.GONE);
            }
        }
        if (stateRetry != null) {
            stateRetry.setText(R.string.err_retry);
            stateRetry.setVisibility(View.VISIBLE);
        }
    }

    private void hideErrorState() {
        errorState = false;
        if (emptyView != null) emptyView.setVisibility(View.GONE);
        if (stateSub != null) stateSub.setVisibility(View.GONE);
        if (stateRetry != null) stateRetry.setVisibility(View.GONE);
    }

    // ------------------------------------------------------------------ threading

    /** Posts to the UI thread unless the screen is already gone. */
    protected void post(Runnable r) {
        ui.post(() -> {
            if (!isFinishing() && !isDestroyed()) r.run();
        });
    }

    protected void bg(Job job) {
        io.execute(() -> {
            try {
                job.run();
            } catch (Exception e) {
                showError(e, () -> bg(job));
            }
        });
    }

    protected void showError(Exception e) {
        showError(e, null);
    }

    protected void showError(final Exception e, final Runnable retry) {
        TextDrafts.failed();
        if (e instanceof GitHubApi.ApiException && ((GitHubApi.ApiException) e).code == 401) {
            post(this::relogin);
            return;
        }
        final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
        post(() -> {
            hideProgress();
            loading(false);
            Runnable again = retry;
            if (again == null && btnRefresh != null && btnRefresh.isEnabled()) {
                again = () -> btnRefresh.performClick();
            }
            Dlg.error(BaseRepoActivity.this, getString(R.string.error), msg, e, again);
        });
    }

    private LinearLayout errorBar;

    private void showErrorBar(final Exception e, final String msg) {
        if (statusView == null) return;
        android.view.ViewParent pr = statusView.getParent();
        if (!(pr instanceof LinearLayout)) return;
        LinearLayout parent = (LinearLayout) pr;
        if (errorBar == null) {
            errorBar = new LinearLayout(this);
            errorBar.setOrientation(LinearLayout.HORIZONTAL);
            errorBar.setPaddingRelative(Ui.dp(this, 22), 0, Ui.dp(this, 22), Ui.dp(this, 6));
            parent.addView(errorBar, parent.indexOfChild(statusView) + 1,
                    new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        errorBar.removeAllViews();
        TextView copy = Ui.chip(this, getString(R.string.err_copy), false);
        copy.setOnClickListener(v -> Dlg.copyDetails(this, getString(R.string.error), msg, e));
        TextView retry = Ui.chip(this, getString(R.string.err_retry), true);
        retry.setOnClickListener(v -> {
            showStatus(null);
            if (btnRefresh != null) btnRefresh.performClick();
        });
        errorBar.addView(copy);
        errorBar.addView(retry);
        errorBar.setVisibility(View.VISIBLE);
    }

    /** Inline error for list screens (keeps the screen usable). */
    protected void fail(Exception e) {
        TextDrafts.failed();
        if (e instanceof GitHubApi.ApiException && ((GitHubApi.ApiException) e).code == 401) {
            post(this::relogin);
            return;
        }
        if (statusView == null) {
            showError(e);
            return;
        }
        final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
        post(() -> {
            loading(false);
            hideProgress();
            if (hasData()) {
                if (dataAt > 0 && isOffline(e)) {
                    showStatus(getString(R.string.cache_offline, Fmt.agoMs(dataAt)));
                } else {
                    showStatus(msg);
                }
                showErrorBar(e, msg);
            } else {
                showStatus(null);
                showErrorState(e, msg);
            }
        });
    }

    /**
     * GitHub answered 401. The app NEVER signs the user out on its own: the token stays stored and
     * the user decides (the logout button is the only thing that clears it).
     */
    protected void relogin() {
        hideProgress();
        loading(false);
        if (isFinishing() || tokenDialogShown) return;
        tokenDialogShown = true;
        new Dlg(this)
                .setTitle(R.string.token_rejected_title)
                .setMessage(R.string.token_rejected_msg)
                .setPositiveButton(R.string.token_new, (d, w) -> {
                    Intent i = new Intent(this, LoginActivity.class);
                    i.putExtra("reauth", true);
                    startActivity(i);
                })
                .setNegativeButton(R.string.close, null)
                .setOnDismissListener(d -> tokenDialogShown = false)
                .show();
    }

    // ------------------------------------------------------------------ dialogs / helpers

    protected void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    protected void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    protected void confirm(String title, String msg, int positiveRes, Runnable onYes) {
        new Dlg(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton(positiveRes, (d, w) -> onYes.run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Deletes the given ids one by one with retry, shows a per-item result, then reloads the list. */
    protected void bulkDelete(final List<Long> ids, final BulkDelete.Op op, final BulkDelete.Label label, final Runnable reload) {
        if (busy) return;
        busy = true;
        showProgress(getString(R.string.working));
        bg(() -> bulkDeleteNow(ids, op, label, reload));
    }

    /** Same as bulkDelete but for a background thread that already shows the progress dialog. */
    protected void bulkDeleteNow(final List<Long> ids, final BulkDelete.Op op, final BulkDelete.Label label, final Runnable reload) {
        final BulkDelete.Result r = BulkDelete.run(ids, op,
                (i, total, id) -> post(() -> updateProgress(i, total, label == null ? ("#" + id) : label.of(id))));
        post(() -> {
            hideProgress();
            reload.run();
            if (r.failed.isEmpty()) {
                toast(getString(R.string.deleted_count, r.ok));
            } else {
                final List<Long> failedIds = r.failedIds();
                BulkDelete.show(this, r, label, () -> bulkDelete(failedIds, op, label, reload));
            }
        });
    }

    protected void choose(String title, String[] items, DialogInterface.OnClickListener l) {
        new Dlg(this).setTitle(title).setItems(items, l).show();
    }

    protected void info(String title, String msg) {
        new Dlg(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    protected void openUrl(String url) {
        if (!SafeUrl.https(url)) {
            toast(R.string.no_browser);
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            toast(R.string.no_browser);
        }
    }

    protected String webUrl(String suffix) {
        return "https://github.com/" + owner + "/" + repo + suffix;
    }

    protected void copy(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            ClipData clip = ClipData.newPlainText(label, Redact.text(text));
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                // keeps the copied text out of the clipboard preview that other apps and screenshots can see
                android.os.PersistableBundle pb = new android.os.PersistableBundle();
                pb.putBoolean("android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(pb);
            }
            cm.setPrimaryClip(clip);
            toast(R.string.copied);
        }
    }

    protected void shareText(String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(i, getString(R.string.share)));
    }

    protected Intent repoIntent(Class<?> cls) {
        Intent i = new Intent(this, cls);
        i.putExtra("owner", owner);
        i.putExtra("repo", repo);
        i.putExtra("branch", branch);
        if (accessResolved) i.putExtra("canWrite", canWrite);
        return i;
    }

    protected void setChipRow(String[] labels, int selected, final ChipListener l) {
        if (chipRow == null) return;
        chipRow.removeAllViews();
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView c = Ui.chip(this, labels[i], i == selected);
            c.setOnClickListener(v -> l.onChip(idx));
            chipRow.addView(c);
        }
        if (filterScroll != null) filterScroll.setVisibility(View.VISIBLE);
    }

    protected interface ChipListener {
        void onChip(int index);
    }

    // ------------------------------------------------------------------ workflow dispatch

    // ------------------------------------------------------------------ progress

    protected void showProgress(String text) {
        hideProgress();
        progressSpinner = new IosSpinner(this);
        progressText = new TextView(this);
        progressText.setText(text);
        LinearLayout box = Ui.busyBox(this, progressSpinner, progressText);
        progressDialog = new Dlg(this)
                .centered()
                .setTitle(R.string.working)
                .setView(box)
                .setCancelable(false)
                .create();
        progressDialog.show();
    }

    protected void updateProgress(int cur, int total, String text) {
        if (progressSpinner == null || progressText == null) return;
        progressText.setText((cur + 1) + "/" + total + "\n" + text);
    }

    protected void updateBytes(long done, long total) {
        if (progressSpinner == null || progressText == null) return;
        if (total > 0) {
            progressText.setText(Fmt.size(done) + " / " + Fmt.size(total) + "  ·  " + (done * 100 / total) + "%");
        } else {
            progressText.setText(Fmt.size(done));
        }
    }

    protected void hideProgress() {
        if (progressDialog != null) {
            try {
                progressDialog.dismiss();
            } catch (Exception ignored) {
            }
            progressDialog = null;
        }
        progressSpinner = null;
        progressText = null;
        busy = false;
    }

    // ------------------------------------------------------------------ downloads (save to a user-chosen location)

    protected void saveAs(String fileName, Source src) {
        saveAs(fileName, src, false);
    }

    /** When {@code extractApk} is true the source is a ZIP and only the .apk inside it is saved. */
    protected void saveAs(String fileName, Source src, boolean extractApk) {
        pendingSource = src;
        pendingExtractApk = extractApk;
        pendingName = DownloadNames.safe(fileName);
        // Default: straight into Download/GitHubManager/<repo> - no questions, always the same easy-to-find place.
        if (!Store.askSaveLocation(this) && Perms.hasAllFiles(this)) {
            java.io.File dir = TransferPaths.saveDir(repo);
            Source s = pendingSource;
            boolean extract = pendingExtractApk;
            String name = pendingName;
            pendingSource = null;
            pendingExtractApk = false;
            pendingName = null;
            runDownload(FreeFile.reserve(dir, name), s, extract);
            return;
        }
        if (!Store.askSaveLocation(this) && Perms.autoSaveBlocked(this)) {
            Perms.askAutoSave(this, this::launchSavePicker);
            return;
        }
        launchSavePicker();
    }

    private void launchSavePicker() {
        try {
            saveLauncher.launch(new Intent(this, FileManagerActivity.class)
                    .putExtra("pick", "save")
                    .putExtra("fileName", pendingName));
        } catch (Exception e) {
            pendingSource = null;
            pendingExtractApk = false;
            pendingName = null;
            toast(R.string.cannot_save);
        }
    }

    /** Runs the download in the background service: it goes on when the screen or the app is closed. */
    private void runDownload(final java.io.File dest, final Source src, final boolean extractApk) {
        final java.lang.ref.WeakReference<BaseRepoActivity> ref = new java.lang.ref.WeakReference<>(this);
        Transfers.start(getApplicationContext(), getString(R.string.tr_download_title, dest.getName()),
                "download:" + dest.getName(), TransferTasks.download(src::open, dest, extractApk),
                (job, ok, msg) -> {
                    BaseRepoActivity a = ref.get();
                    boolean visible = a != null && !a.isFinishing() && !a.isDestroyed()
                            && a.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED);
                    if (ok && extractApk && visible) {
                        a.apkInstall.offerInstall(dest);
                    } else {
                        String first = msg == null ? "" : msg;
                        int nl = first.indexOf('\n');
                        if (nl > 0) first = first.substring(0, nl);
                        Toast.makeText(job.app, ok ? first : job.app.getString(R.string.tr_failed) + ": " + first,
                                Toast.LENGTH_LONG).show();
                    }
                });
        toast(R.string.tr_started_bg);
    }

    // ------------------------------------------------------------------ artifacts (build outputs such as the APK)

    /** Menu for one Actions artifact: save the APK itself, save the raw ZIP, or delete it. */
    protected void artifactMenu(final JSONObject art, final Runnable onChanged) {
        final long id = art.optLong("id");
        final String name = art.optString("name");
        String[] items = canWrite
                ? new String[]{getString(R.string.artifact_apk), getString(R.string.artifact_zip), getString(R.string.delete)}
                : new String[]{getString(R.string.artifact_apk), getString(R.string.artifact_zip)};
        choose(name, items, (d, which) -> {
            if (which == 2) {
                if (!requireWrite()) return;
                confirm(getString(R.string.delete), getString(R.string.delete_msg, name), R.string.delete, () ->
                        bg(() -> {
                            api.deleteArtifact(owner, repo, id);
                            post(() -> {
                                if (onChanged != null) onChanged.run();
                            });
                        }));
                return;
            }
            if (art.optBoolean("expired")) {
                toast(R.string.artifact_expired);
                return;
            }
            Source src = () -> api.openDownload(api.artifactZipPath(owner, repo, id),
                    "application/vnd.github+json");
            if (which == 0) saveAs(name + ".apk", src, true);
            else saveAs(name + ".zip", src, false);
        });
    }

    // ------------------------------------------------------------------ previous versions / rollback

    protected void dispatchDialog(final long workflowId, final String workflowName, final Runnable after) {
        dispatch.dispatchDialog(workflowId, workflowName, after);
    }

    protected void downloadVersion(final String ref, String label) {
        restore.downloadVersion(ref, label);
    }

    protected void restoreVersion(String ref, String label, String detail, Runnable after) {
        restore.restoreVersion(ref, label, detail, after);
    }

    protected void restoreVersion(final String targetBranch, final String ref, final String label,
                                  final String detail, final Runnable after) {
        restore.restoreVersion(targetBranch, ref, label, detail, after);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }

    protected void explainRun(final long runId, final Runnable openLog) {
        loading(true);
        io.execute(() -> {
            try {
                final SemoExplain.Report r = SemoExplain.forRun(this, api, owner, repo, runId);
                post(() -> {
                    loading(false);
                    SemoExplain.show(this, r, openLog);
                });
            } catch (Exception e) {
                fail(e);
            }
        });
    }
}
