package com.ghmanager.app;

import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.BaseAdapter;
import android.view.ViewGroup;
import android.view.LayoutInflater;
import android.text.Editable;
import android.text.TextWatcher;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public class BrowserActivity extends BaseRepoActivity {

    private static final int MAX_FILE_BYTES = 25 * 1024 * 1024;

    String path = "";

    final List<JSONObject> items = new ArrayList<>();
    private final List<JSONObject> allItems = new ArrayList<>();
    private String query = "";
    private int sortMode = 0;
    private boolean gridMode = false;
    private ListView list;
    private GridView grid;
    private EditText searchBox;
    private TextView chipSort;
    private TextView chipView;
    private TextView chipSearch;
    private final AtomicInteger dateGen = new AtomicInteger();
    private TextView pathView;
    private android.widget.HorizontalScrollView crumbScroll;
    private Spinner spinner;
    private List<String> branches = new ArrayList<>();
    private boolean needsReload = false;

    // ---- select mode (delete one / several / all repository files in a single commit)
    private boolean selecting = false;
    final Set<String> selected = new LinkedHashSet<>();
    private final Set<String> entered = new java.util.HashSet<>();
    private View hintRow, selBar, uploadBar, deleteBar;
    private TextView selCount, selAll, chipSelect;
    private Button btnDeleteSel;
    private Button btnDownloadSel;
    private android.widget.ImageButton btnNew;

    private ActivityResultLauncher<Intent> pickLauncher;
    List<java.io.File> pickedRoots;
    boolean pickedFolder;
    private final BrowserUpload upload = new BrowserUpload(this);
    private final BrowserDelete deleter = new BrowserDelete(this);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browser);

        ((TextView) findViewById(R.id.title)).setText(repo);

        spinner = findViewById(R.id.branchSpinner);
        pathView = findViewById(R.id.crumbBar);
        crumbScroll = findViewById(R.id.crumbScroll);
        View headerSub = findViewById(R.id.subtitle);
        if (headerSub != null) headerSub.setVisibility(View.GONE);
        pathView.setTextDirection(View.TEXT_DIRECTION_LTR);
        pathView.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        pathView.setHighlightColor(android.graphics.Color.TRANSPARENT);
        wireRootNav();
        path = Store.lastFolder(this, owner, repo);
        loadingBar = findViewById(R.id.loading);
        btnNew = findViewById(R.id.btnA1);
        btnNew.setImageResource(R.drawable.ic_add);
        btnNew.setContentDescription(getString(R.string.new_item));
        btnNew.setVisibility(View.VISIBLE);
        Ui.press(this, btnNew);
        Ui.press(this, findViewById(R.id.btnBack));
        Ui.press(this, findViewById(R.id.btnRefresh));
        list = findViewById(R.id.list);
        grid = findViewById(R.id.grid);
        searchBox = findViewById(R.id.searchBox);
        sortMode = Store.fileSort(this);
        gridMode = Store.fileGrid(this);
        Button btnFolder = findViewById(R.id.btnFolder);
        Button btnFiles = findViewById(R.id.btnFiles);

        emptyView = findViewById(R.id.empty);
        adapter = new RowAdapter(this);
        list.setAdapter(adapter);
        grid.setAdapter(gridAdapter);
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        findViewById(R.id.btnRefresh).setOnClickListener(v -> reloadFresh());
        btnNew.setOnClickListener(v -> newMenu());
        findViewById(R.id.branchBox).setOnClickListener(v -> spinner.performClick());

        hintRow = findViewById(R.id.hintRow);
        selBar = findViewById(R.id.selBar);
        uploadBar = findViewById(R.id.uploadBar);
        deleteBar = findViewById(R.id.deleteBar);
        selCount = findViewById(R.id.selCount);
        selAll = findViewById(R.id.selAll);
        btnDeleteSel = findViewById(R.id.btnDeleteSel);
        btnDownloadSel = findViewById(R.id.btnDownloadSel);
        Ui.press(this, btnDownloadSel);
        btnDownloadSel.setOnClickListener(v -> downloadSelected());
        chipSelect = Ui.chip(this, getString(R.string.sel_mode), false);
        ((LinearLayout.LayoutParams) chipSelect.getLayoutParams()).setMarginEnd(0);
        ((LinearLayout) hintRow).addView(chipSelect);
        Ui.press(this, selAll);
        Ui.press(this, btnDeleteSel);
        chipSelect.setOnClickListener(v -> {
            if (!items.isEmpty()) enterSelect(null);
        });
        findViewById(R.id.selClose).setOnClickListener(v -> exitSelect());
        selAll.setOnClickListener(v -> toggleAll());
        btnDeleteSel.setOnClickListener(v -> deleter.confirmDeleteSelected());

        list.setOnItemClickListener((p, v, pos, id) -> onItemTap(pos));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            onItemLong(pos);
            return true;
        });
        grid.setOnItemClickListener((p, v, pos, id) -> onItemTap(pos));
        grid.setOnItemLongClickListener((p, v, pos, id) -> {
            onItemLong(pos);
            return true;
        });
        buildTools();
        applyViewMode(false);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                query = e.toString();
                buildItems();
                rebuildRows();
                updateEmpty();
            }
        });

        pickLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
            Intent d = res.getData();
            if (res.getResultCode() != RESULT_OK || d == null) return;
            List<String> paths = d.getStringArrayListExtra("paths");
            if (paths == null || paths.isEmpty()) return;
            List<java.io.File> roots = new ArrayList<>();
            for (String s : paths) roots.add(new java.io.File(s));
            pickedRoots = roots;
            pickedFolder = d.getBooleanExtra("folder", false);
            upload.askUploadOptions(null, null);
        });
        // Both buttons open the app's own file manager in "pick" mode.
        btnFolder.setOnClickListener(v -> pickLauncher.launch(
                new Intent(this, FileManagerActivity.class).putExtra("pick", "folder")));
        btnFiles.setOnClickListener(v -> pickLauncher.launch(
                new Intent(this, FileManagerActivity.class).putExtra("pick", "files")));

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (selecting) {
                    exitSelect();
                } else if (searchBox.getVisibility() == View.VISIBLE) {
                    closeSearch();
                } else if (!path.isEmpty()) {
                    goUp();
                } else {
                    setEnabled(false);
                    BrowserActivity.this.getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        applyWriteUi();
        loadBranches();
        load();
    }

    @Override
    protected void onAccessChanged() {
        applyWriteUi();
    }

    private void applyWriteUi() {
        if (uploadBar == null || btnNew == null || btnDeleteSel == null) return;
        uploadBar.setVisibility(canWrite && !selecting ? View.VISIBLE : View.GONE);
        btnNew.setVisibility(!canWrite ? View.GONE : selecting ? View.INVISIBLE : View.VISIBLE);
        btnDeleteSel.setVisibility(canWrite ? View.VISIBLE : View.GONE);
        updateAccessBadge();
    }

    private int seenFinished = -1;
    private final Transfers.Listener txListener = job -> {
        if (job.tag.startsWith("upload:" + owner + "/" + repo)) {
            seenFinished = Transfers.finishedCount();
            load();
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        Transfers.addListener(txListener);
        if (needsReload) {
            needsReload = false;
            reloadFresh();
        } else if (seenFinished >= 0 && seenFinished != Transfers.finishedCount()) {
            // an upload may have finished while this screen was in the background
            load();
        }
        seenFinished = Transfers.finishedCount();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Transfers.removeListener(txListener);
        seenFinished = Transfers.finishedCount();
    }

    /** After a change made by this screen: drop the cached tree so the next listing is the real one. */
    void reloadFresh() {
        RepoTree.invalidate(getApplicationContext(), owner, repo, branch);
        load(true);
    }

    private TextView toolChip(int icon, String text, View.OnClickListener l) {
        TextView c = Ui.chip(this, text, false);
        c.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        c.setCompoundDrawablePadding(Ui.dp(this, 7));
        c.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.color(this, R.color.text_secondary)));
        android.graphics.drawable.Drawable[] d = c.getCompoundDrawablesRelative();
        if (d[0] != null) {
            int sz = Ui.dp(this, 16);
            d[0].setBounds(0, 0, sz, sz);
            c.setCompoundDrawablesRelative(d[0], null, null, null);
        }
        c.setOnClickListener(l);
        return c;
    }

    private String sortName() {
        return getString(sortMode == 1 ? R.string.bs_sort_date : sortMode == 2 ? R.string.bs_sort_size
                : R.string.bs_sort_name);
    }

    private void buildTools() {
        LinearLayout row = findViewById(R.id.toolsRow);
        row.removeAllViews();
        chipSearch = toolChip(R.drawable.ic_search, getString(R.string.bs_search), v -> toggleSearch());
        chipSort = toolChip(R.drawable.ic_sort, getString(R.string.bs_sort, sortName()), v -> pickSort());
        chipView = toolChip(gridMode ? R.drawable.ic_list : R.drawable.ic_grid,
                getString(gridMode ? R.string.bs_view_list : R.string.bs_view_grid), v -> {
                    gridMode = !gridMode;
                    Store.setFileGrid(this, gridMode);
                    chipView.setText(gridMode ? R.string.bs_view_list : R.string.bs_view_grid);
                    chipView.setCompoundDrawablesRelativeWithIntrinsicBounds(gridMode ? R.drawable.ic_list
                            : R.drawable.ic_grid, 0, 0, 0);
                    chipView.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.color(this, R.color.text_secondary)));
                    applyViewMode(true);
                });
        row.addView(chipSearch);
        row.addView(chipSort);
        row.addView(chipView);
        row.addView(toolChip(R.drawable.ic_star_fill, getString(R.string.bs_favorites), v -> marksSheet(true)));
        row.addView(toolChip(R.drawable.ic_history, getString(R.string.bs_recent), v -> marksSheet(false)));
    }

    private void applyViewMode(boolean animate) {
        View show = gridMode ? grid : list;
        View hide = gridMode ? list : grid;
        if (animate) Fx.crossfade(hide, show);
        else {
            hide.setVisibility(View.GONE);
            show.setVisibility(View.VISIBLE);
        }
    }

    private void toggleSearch() {
        boolean show = searchBox.getVisibility() != View.VISIBLE;
        if (show) {
            Fx.slideIn(searchBox);
            searchBox.requestFocus();
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(searchBox, 0);
        } else {
            closeSearch();
        }
    }

    private void closeSearch() {
        searchBox.setText("");
        query = "";
        Fx.slideOut(searchBox, View.GONE);
        buildItems();
        rebuildRows();
        updateEmpty();
    }

    private void pickSort() {
        String[] names = {getString(R.string.bs_sort_name), getString(R.string.bs_sort_date),
                getString(R.string.bs_sort_size)};
        choose(getString(R.string.bs_sort_title), names, (d, which) -> {
            sortMode = which;
            Store.setFileSort(this, which);
            chipSort.setText(getString(R.string.bs_sort, sortName()));
            buildItems();
            rebuildRows();
            ensureDates();
        });
    }

    private boolean isDir(JSONObject o) {
        return "dir".equals(o.optString("type"));
    }

    private void buildItems() {
        items.clear();
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            items.addAll(allItems);
        } else {
            Set<String> seen = new HashSet<>();
            for (JSONObject o : allItems) {
                if (o.optString("name").toLowerCase(Locale.ROOT).contains(q)) {
                    items.add(o);
                    seen.add(o.optString("path"));
                }
            }
            RepoTree.Snapshot snap = RepoTree.memory(getApplicationContext(), owner, repo, branch);
            if (snap != null) {
                for (JSONObject o : snap.search(path, q, 120)) {
                    if (seen.add(o.optString("path"))) items.add(o);
                }
            }
        }
        Collections.sort(items, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject x, JSONObject y) {
                boolean dx = isDir(x);
                boolean dy = isDir(y);
                if (dx != dy) return dx ? -1 : 1;
                if (sortMode == 1) {
                    long a = FileDates.cached(owner, repo, branch, x.optString("path"));
                    long b = FileDates.cached(owner, repo, branch, y.optString("path"));
                    if (a != b) return a > b ? -1 : 1;
                } else if (sortMode == 2 && !dx) {
                    long a = x.optLong("size");
                    long b = y.optLong("size");
                    if (a != b) return a > b ? -1 : 1;
                }
                return x.optString("name").compareToIgnoreCase(y.optString("name"));
            }
        });
    }

    private void ensureDates() {
        if (sortMode != 1) return;
        final List<String> need = new ArrayList<>();
        for (JSONObject o : items) {
            String p = o.optString("path");
            if (need.size() < 60 && FileDates.cached(owner, repo, branch, p) == 0) need.add(p);
        }
        if (need.isEmpty()) return;
        final int gen = dateGen.incrementAndGet();
        loading(true);
        FileDates.load(api, owner, repo, branch, need, new FileDates.Listener() {
            @Override
            public void onDate(String p, long millis) {
            }

            @Override
            public void onDone() {
                post(() -> {
                    if (gen != dateGen.get()) return;
                    loading(false);
                    buildItems();
                    rebuildRows();
                });
            }

            @Override
            public boolean cancelled() {
                return gen != dateGen.get() || sortMode != 1;
            }
        });
    }

    private void updateEmpty() {
        boolean none = items.isEmpty();
        emptyView.setText(query.trim().isEmpty() ? R.string.empty_folder : R.string.bs_no_results);
        Fx.emptyState(emptyView, query.trim().isEmpty() ? R.drawable.ic_folder : R.drawable.ic_search);
        if (none && emptyView.getVisibility() != View.VISIBLE) Fx.reveal(emptyView);
        else emptyView.setVisibility(none ? View.VISIBLE : View.GONE);
    }

    private void marksSheet(final boolean favorites) {
        final List<String> paths = favorites ? FileMarks.favorites(this, owner, repo)
                : FileMarks.recents(this, owner, repo);
        if (paths.isEmpty()) {
            toast(favorites ? R.string.bs_no_favorites : R.string.bs_no_recent);
            return;
        }
        String[] labels = new String[paths.size()];
        for (int i = 0; i < labels.length; i++) {
            String p = paths.get(i);
            int slash = p.lastIndexOf('/');
            labels[i] = slash < 0 ? p : p.substring(slash + 1) + "   \u00B7   " + p.substring(0, slash);
        }
        choose(getString(favorites ? R.string.bs_favorites : R.string.bs_recent), labels, (d, which) ->
                openMark(paths.get(which)));
    }

    private void openMark(String p) {
        RepoTree.Snapshot snap = RepoTree.memory(getApplicationContext(), owner, repo, branch);
        if (snap != null && snap.isDir(p)) {
            exitSelect();
            path = p;
            load();
        } else {
            openFile(p);
        }
    }

    private void onItemTap(int pos) {
        if (pos < 0 || pos >= items.size()) return;
        JSONObject o = items.get(pos);
        if (selecting) {
            toggle(o.optString("path"));
            return;
        }
        if (isDir(o)) {
            if (searchBox.getVisibility() == View.VISIBLE) closeSearch();
            path = o.optString("path");
            load();
        } else {
            openFile(o.optString("path"));
        }
    }

    private void onItemLong(int pos) {
        if (pos < 0 || pos >= items.size()) return;
        JSONObject o = items.get(pos);
        if (selecting) toggle(o.optString("path"));
        else itemMenu(o);
    }

    private final BaseAdapter gridAdapter = new BaseAdapter() {
        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int i) {
            return items.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int pos, View v, ViewGroup parent) {
            if (v == null) v = LayoutInflater.from(BrowserActivity.this).inflate(R.layout.item_file_grid, parent, false);
            final JSONObject o = items.get(pos);
            boolean dir = isDir(o);
            String name = o.optString("name");
            String p = o.optString("path");
            int color = Ui.color(BrowserActivity.this, dir ? R.color.accent_text : FileKinds.fileTint(name));
            ImageView icon = v.findViewById(R.id.icon);
            icon.setImageResource(dir ? R.drawable.ic_folder : FileKinds.isImage(name) ? R.drawable.ic_image : R.drawable.ic_file);
            icon.setImageTintList(ColorStateList.valueOf(color));
            GradientDrawable tile = new GradientDrawable();
            tile.setCornerRadius(Ui.radius(BrowserActivity.this, R.dimen.radius_s));
            tile.setColor((color & 0x00FFFFFF) | 0x22000000);
            icon.setBackground(tile);
            ((TextView) v.findViewById(R.id.title)).setText(name);
            TextView sub = v.findViewById(R.id.sub);
            String sb = dir ? "" : Fmt.size(o.optLong("size"));
            long when = sortMode == 1 ? FileDates.cached(owner, repo, branch, p) : 0;
            if (when > 0) sb = (sb.isEmpty() ? "" : sb + " \u00B7 ") + Fmt.agoMs(when);
            sub.setText(sb);
            v.findViewById(R.id.badge).setVisibility(View.GONE);
            v.findViewById(R.id.fav).setVisibility(FileMarks.isFavorite(BrowserActivity.this, owner, repo, p)
                    ? View.VISIBLE : View.GONE);
            v.findViewById(R.id.check).setVisibility(selecting && selected.contains(p) ? View.VISIBLE : View.GONE);
            View more = v.findViewById(R.id.more);
            more.setVisibility(selecting ? View.GONE : View.VISIBLE);
            more.setOnClickListener(x -> itemMenu(o));
            View card = v.findViewById(R.id.card);
            card.setAlpha(selecting && !selected.contains(p) ? 0.7f : 1f);
            if (pos < 10 && entered.add(p)) {
                Ui.enter(v, pos);
            } else {
                v.animate().cancel();
                Fx.settle(v);
            }
            return v;
        }
    };

    // ---------- helpers ----------

    private String join(String base, String name) {
        String n = RepoPaths.normalize(name);
        return base.isEmpty() ? n : base + "/" + n;
    }

    private void goUp() {
        if (path.isEmpty()) return;
        int i = path.lastIndexOf('/');
        path = i < 0 ? "" : path.substring(0, i);
        load();
    }

    private void openFile(String filePath) {
        FileMarks.touch(this, owner, repo, filePath);
        needsReload = true;
        EditorActivity.launch(this, filePath, false);
    }

    // ---------- browsing ----------

    private void loadBranches() {
        io.execute(() -> {
            try {
                JSONArray arr = api.listBranches(owner, repo);
                final List<String> names = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) names.add(arr.getJSONObject(i).optString("name"));
                if (names.isEmpty()) names.add(branch);
                post(() -> setupSpinner(names));
            } catch (Exception e) {
                final List<String> names = new ArrayList<>();
                names.add(branch);
                post(() -> setupSpinner(names));
            }
        });
    }

    private void setupSpinner(List<String> names) {
        branches = names;
        ArrayAdapter<String> a = new ArrayAdapter<>(this, R.layout.spinner_item, names);
        a.setDropDownViewResource(R.layout.spinner_dropdown_item);
        spinner.setAdapter(a);
        int idx = names.indexOf(branch);
        if (idx >= 0) spinner.setSelection(idx);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String b = branches.get(position);
                if (!b.equals(branch)) {
                    exitSelect();
                    branch = b;
                    path = "";
                    load();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private int loadGen = 0;

    private void load() {
        load(false);
    }

    /**
     * Shows the folder instantly from the cached tree, then checks quietly (one tiny conditional
     * request) whether the repository changed. {@code force} skips the cache.
     */
    private void load(final boolean force) {
        final int gen = ++loadGen;
        loading(true);
        pathView.setText(crumbs(path, target -> {
            if (target.equals(path)) return;
            exitSelect();
            path = target;
            load();
        }));
        crumbScroll.post(() -> crumbScroll.fullScroll(View.FOCUS_RIGHT));
        Store.setLastFolder(this, owner, repo, path);
        final String p = path;
        final String b = branch;
        final android.content.Context app = getApplicationContext();
        io.execute(() -> {
            RepoTree.Snapshot have = null;
            try {
                have = force ? null : RepoTree.cached(app, owner, repo, b);
                if (have != null) {
                    final List<JSONObject> l = have.list(p);
                    post(() -> {
                        if (gen == loadGen) show(l);
                    });
                    try {
                        RepoTree.Snapshot fresh = RepoTree.fetch(app, api, owner, repo, b, have);
                        if (fresh != have && !fresh.truncated) {
                            final List<JSONObject> l2 = fresh.list(p);
                            if (!RepoTree.same(l, l2)) post(() -> {
                                if (gen == loadGen) show(l2);
                            });
                        }
                    } catch (GitHubApi.ApiException e) {
                        if (e.code == 401) showError(e);
                    } catch (Exception ignored) {
                        // offline or flaky: the cached listing stays on screen
                    }
                    return;
                }
                RepoTree.Snapshot s = RepoTree.fetch(app, api, owner, repo, b, null);
                if (!s.truncated) {
                    final List<JSONObject> l = s.list(p);
                    post(() -> {
                        if (gen == loadGen) show(l);
                    });
                    return;
                }
                loadViaContents(p, b, gen);
            } catch (GitHubApi.ApiException e) {
                if (e.code == 404 || e.code == 409) {
                    post(() -> {
                        if (gen == loadGen) show(new ArrayList<JSONObject>());
                    });
                } else if (e.code == 401) {
                    showError(e);
                } else {
                    loadViaContents(p, b, gen);
                }
            } catch (Exception e) {
                loadViaContents(p, b, gen);
            }
        });
    }

    /** Fallback for huge repositories (the single tree answer is cut off) or if the tree call fails. */
    private void loadViaContents(final String p, final String b, final int gen) {
        try {
            JSONArray arr = api.listContents(owner, repo, p, b);
            final List<JSONObject> tmp = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) tmp.add(arr.getJSONObject(i));
            Collections.sort(tmp, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject x, JSONObject y) {
                    boolean dx = "dir".equals(x.optString("type"));
                    boolean dy = "dir".equals(y.optString("type"));
                    if (dx != dy) return dx ? -1 : 1;
                    return x.optString("name").compareToIgnoreCase(y.optString("name"));
                }
            });
            post(() -> {
                if (gen == loadGen) show(tmp);
            });
        } catch (GitHubApi.ApiException e) {
            if (e.code == 404) {
                post(() -> {
                    if (gen == loadGen) show(new ArrayList<JSONObject>());
                });
            } else {
                showError(e);
            }
        } catch (Exception e) {
            showError(e);
        }
    }

    private void show(List<JSONObject> list) {
        allItems.clear();
        allItems.addAll(list);
        buildItems();
        // drop selections that no longer exist (renamed, deleted, other folder)
        Set<String> alive = new HashSet<>();
        for (JSONObject o : list) alive.add(o.optString("path"));
        selected.retainAll(alive);
        if (list.isEmpty()) selecting = false;
        loading(false);
        rebuildRows();
        applySelectUi();
        chipSelect.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
        updateEmpty();
        ensureDates();
    }

    private void rebuildRows() {
        List<Row> rows = new ArrayList<>();
        for (JSONObject o : items) {
            boolean dir = isDir(o);
            String name = o.optString("name");
            String p = o.optString("path");
            boolean on = selected.contains(p);
            int slash = p.lastIndexOf('/');
            String parent = slash < 0 ? "" : p.substring(0, slash);
            boolean deep = !parent.equals(path);
            StringBuilder sub = new StringBuilder();
            if (deep) sub.append(parent.isEmpty() ? "/" : parent);
            if (!dir) {
                if (sub.length() > 0) sub.append(" \u00B7 ");
                sub.append(Fmt.size(o.optLong("size")));
            }
            long when = sortMode == 1 ? FileDates.cached(owner, repo, branch, p) : 0;
            if (when > 0) {
                if (sub.length() > 0) sub.append(" \u00B7 ");
                sub.append(Fmt.agoMs(when));
            }
            Row r = new Row(dir ? R.drawable.ic_folder : FileKinds.isImage(name) ? R.drawable.ic_image : R.drawable.ic_file, dir,
                    name, sub.length() == 0 ? null : sub.toString(), false, dir && !selecting);
            r.tint(Ui.color(this, dir ? R.color.accent_text : FileKinds.fileTint(name)));
            r.select(selecting, on);
            if (FileMarks.isFavorite(this, owner, repo, p)) r.badge("\u2605", Ui.color(this, R.color.warn));
            rows.add(r);
        }
        adapter.setRows(rows);
        gridAdapter.notifyDataSetChanged();
    }

    // ---------- select mode ----------

    private void enterSelect(String firstPath) {
        selecting = true;
        selected.clear();
        if (firstPath != null) selected.add(firstPath);
        rebuildRows();
        applySelectUi();
    }

    void exitSelect() {
        if (!selecting && selected.isEmpty()) return;
        selecting = false;
        selected.clear();
        rebuildRows();
        applySelectUi();
    }

    private void toggle(String p) {
        if (!selected.remove(p)) selected.add(p);
        rebuildRows();
        applySelectUi();
    }

    private void toggleAll() {
        boolean all = !items.isEmpty() && selected.size() == items.size();
        selected.clear();
        if (!all) for (JSONObject o : items) selected.add(o.optString("path"));
        rebuildRows();
        applySelectUi();
    }

    private void applySelectUi() {
        hintRow.setVisibility(selecting ? View.GONE : View.VISIBLE);
        Fx.show(selBar, selecting);
        Fx.show(deleteBar, selecting);
        applyWriteUi();
        if (!selecting) return;
        int n = selected.size();
        selCount.setText(n == 0 ? getString(R.string.sel_hint)
                : getString(R.string.sel_count, n, items.size()));
        selAll.setText(n > 0 && n == items.size() ? R.string.deselect_all : R.string.select_all);
        btnDownloadSel.setText(getString(R.string.dl_sel_btn, n));
        btnDownloadSel.setEnabled(n > 0);
        btnDownloadSel.setAlpha(n > 0 ? 1f : 0.45f);
        btnDeleteSel.setText(getString(R.string.sel_delete_btn, n));
        btnDeleteSel.setEnabled(n > 0);
        btnDeleteSel.setAlpha(n > 0 ? 1f : 0.45f);
    }

    // ---------- item actions ----------

    private void itemMenu(final JSONObject o) {
        final boolean dir = "dir".equals(o.optString("type"));
        final String name = o.optString("name");
        final String p = o.optString("path");
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.sel_mode));
        if (!dir) labels.add(getString(canWrite ? R.string.view_edit : R.string.view_only));
        final boolean fav = FileMarks.isFavorite(this, owner, repo, p);
        labels.add(getString(fav ? R.string.bs_fav_remove : R.string.bs_fav_add));
        if (!dir) labels.add(getString(R.string.df_history));
        if (!dir) labels.add(getString(R.string.x_blame));
        if (!dir) labels.add(getString(R.string.download));
        if (dir) labels.add(getString(R.string.dl_folder));
        if (canWrite) labels.add(getString(R.string.rename_move));
        labels.add(getString(R.string.copy_path));
        labels.add(getString(R.string.copy_link));
        if (canWrite) labels.add(getString(R.string.delete));
        final String[] arr = labels.toArray(new String[0]);
        choose(name, arr, (d, which) -> {
            String chosen = arr[which];
            if (chosen.equals(getString(R.string.sel_mode))) {
                enterSelect(p);
            } else if (chosen.equals(getString(R.string.view_edit)) || chosen.equals(getString(R.string.view_only))) {
                openFile(p);
            } else if (chosen.equals(getString(R.string.bs_fav_add)) || chosen.equals(getString(R.string.bs_fav_remove))) {
                FileMarks.setFavorite(this, owner, repo, p, !fav);
                rebuildRows();
            } else if (chosen.equals(getString(R.string.df_history))) {
                Intent hi = repoIntent(CommitsActivity.class);
                hi.putExtra("path", p);
                startActivity(hi);
            } else if (chosen.equals(getString(R.string.x_blame))) {
                Intent bi = repoIntent(BlameActivity.class);
                bi.putExtra("path", p);
                bi.putExtra("ref", branch);
                startActivity(bi);
            } else if (chosen.equals(getString(R.string.download))) {
                saveAs(name, () -> api.openDownload(api.contentRawPath(owner, repo, p, branch),
                        "application/vnd.github.raw"));
            } else if (chosen.equals(getString(R.string.dl_folder))) {
                downloadPaths(java.util.Collections.singletonList(p), name);
            } else if (chosen.equals(getString(R.string.rename_move))) {
                if (requireWrite()) renameDialog(o);
            } else if (chosen.equals(getString(R.string.copy_path))) {
                copy("path", p);
            } else if (chosen.equals(getString(R.string.copy_link))) {
                copy("link", webUrl((dir ? "/tree/" : "/blob/") + branch + "/" + p));
            } else {
                if (requireWrite()) deleter.confirmDelete(o);
            }
        });
    }

    private void newMenu() {
        if (!requireWrite()) return;
        String[] opts = {getString(R.string.new_file), getString(R.string.new_folder)};
        choose(getString(R.string.new_item), opts, (d, which) -> {
            LinearLayout box = Ui.box(this);
            final EditText name = Ui.edit(this, getString(which == 0 ? R.string.file_name : R.string.folder_name), null);
            box.addView(name);
            new Dlg(this)
                    .setTitle(which == 0 ? R.string.new_file : R.string.new_folder)
                    .setView(box)
                    .setPositiveButton(R.string.create, (dd, w) -> {
                        final String n = RepoPaths.normalize(name.getText().toString());
                        if (n.isEmpty()) { Dlg.stay(dd); return; }
                        final String full = join(path, n);
                        if (which == 0) {
                            needsReload = true;
                            EditorActivity.launch(BrowserActivity.this, full, true);
                        } else {
                            showProgress(getString(R.string.working));
                            bg(() -> {
                                api.putFileContent(owner, repo, full + "/.gitkeep", new byte[0],
                                        "Create folder " + n, branch, null);
                                post(() -> {
                                    hideProgress();
                                    reloadFresh();
                                });
                            });
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }

    private void renameDialog(final JSONObject o) {
        if (!requireWrite()) return;
        final String oldPath = o.optString("path");
        final boolean dir = "dir".equals(o.optString("type"));
        final String blobSha = o.optString("sha");
        LinearLayout box = Ui.box(this);
        final EditText target = Ui.edit(this, getString(R.string.new_path), oldPath);
        box.addView(target);
        new Dlg(this)
                .setTitle(R.string.rename_move)
                .setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    final String newPath = RepoPaths.normalize(target.getText().toString());
                    if (newPath.isEmpty() || newPath.equals(oldPath)) { Dlg.stay(d); return; }
                    if (busy) return;
                    busy = true;
                    showProgress(getString(R.string.working));
                    final String b = branch;
                    bg(() -> {
                        List<GitHubApi.TreeEntry> entries = new ArrayList<>();
                        if (dir) {
                            for (GitHubApi.TreeEntry t : api.listBlobsUnder(owner, repo, b, oldPath)) {
                                String rel = t.path.substring(oldPath.length());
                                entries.add(new GitHubApi.TreeEntry(newPath + rel, t.sha, t.mode));
                                entries.add(new GitHubApi.TreeEntry(t.path, null));
                            }
                        } else {
                            entries.add(new GitHubApi.TreeEntry(newPath, blobSha));
                            entries.add(new GitHubApi.TreeEntry(oldPath, null));
                        }
                        if (!entries.isEmpty()) {
                            api.commitEntries(owner, repo, b, entries, "Move " + oldPath + " to " + newPath);
                        }
                        post(() -> {
                            hideProgress();
                            reloadFresh();
                        });
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void downloadSelected() {
        final List<String> chosen = new ArrayList<>();
        for (JSONObject o : items) if (selected.contains(o.optString("path"))) chosen.add(o.optString("path"));
        if (chosen.isEmpty()) {
            toast(R.string.sel_nothing);
            return;
        }
        downloadPaths(chosen, chosen.size() == 1 ? chosen.get(0).substring(chosen.get(0).lastIndexOf('/') + 1) : repo);
        exitSelect();
    }

    private void downloadPaths(final List<String> paths, String label) {
        String safe = label.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (safe.isEmpty()) safe = repo;
        final java.io.File dest = new java.io.File(TransferPaths.saveDir(repo), safe);
        final String b = branch;
        Transfers.start(getApplicationContext(), getString(R.string.dl_job_title, safe),
                "download:" + owner + "/" + repo,
                TransferTasks.downloadRepoPaths(api, owner, repo, b, new ArrayList<>(paths), dest),
                (job, ok, msg) -> {
                    String first = msg == null ? "" : msg;
                    int nl = first.indexOf('\n');
                    if (nl > 0) first = first.substring(0, nl);
                    Toast.makeText(job.app, ok ? first : job.app.getString(R.string.tr_failed) + ": " + first,
                            Toast.LENGTH_LONG).show();
                });
        Toast.makeText(this, R.string.tr_started_bg, Toast.LENGTH_LONG).show();
    }

    // ---------- upload ----------

    // ---------- delete ----------

    // ---------- delete several / all (one commit) ----------

}
