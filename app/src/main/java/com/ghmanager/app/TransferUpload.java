package com.ghmanager.app;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.nio.channels.Channels;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class TransferUpload {
    private TransferUpload() {
    }

    static final int BATCH_FILES = 300;
    static final long BATCH_BYTES = 100L * 1024 * 1024;
    static final int INLINE_FILE_MAX = 256 * 1024;
    static final long INLINE_BATCH_MAX = 3L * 1024 * 1024;
    static final long BIG = 1024 * 1024;


    static Transfers.Task uploadAssets(final GitHubApi api, final String owner, final String repo,
                                              final long releaseId, final List<File> files) {
        return job -> {
            final Context app = job.app;
            long totalBytes = 0;
            for (File f : files) totalBytes += f.length();
            final long grand = totalBytes;
            long doneBefore = 0;
            int okCount = 0;
            List<String> errors = new ArrayList<>();
            for (int i = 0; i < files.size(); i++) {
                job.check();
                final File f = files.get(i);
                final int idx = i;
                final long base = doneBefore;
                final long size = f.length();
                job.progressFiles(f.getName(), idx, files.size(), base, grand);
                java.io.FileInputStream in = new java.io.FileInputStream(f);
                try {
                    String type = "application/octet-stream";
                    String guess = java.net.URLConnection.guessContentTypeFromName(f.getName());
                    if (guess != null) type = guess;
                    api.uploadAsset(owner, repo, releaseId, f.getName(), type, in, size, (d, t) -> {
                        if (job.cancelled()) throw new Transfers.Cancelled();
                        job.progressFiles(f.getName(), idx, files.size(), base + d, grand);
                    });
                    okCount++;
                } catch (Transfers.Cancelled c) {
                    throw c;
                } catch (Exception e) {
                    errors.add(f.getName() + ": " + e.getMessage());
                } finally {
                    try {
                        in.close();
                    } catch (Exception ignored) {
                    }
                }
                doneBefore += size;
            }
            StringBuilder sb = new StringBuilder(app.getString(R.string.uploaded_count, okCount));
            for (String e : errors) sb.append('\n').append(e);
            job.message = sb.toString();
            if (okCount == 0 && !errors.isEmpty()) throw new IOException(errors.get(0));
        };
    }

    // ------------------------------------------------------------------ upload (batched commits, skips what is already there)

    static Transfers.Task upload(final GitHubApi api, final String owner, final String repo,
                                        final String branch, final String base, final String message,
                                        final List<File> roots, final boolean includeRoot,
                                        final boolean skipJunk) {
        return upload(api, owner, repo, branch, base, message, roots, includeRoot, skipJunk, false);
    }

    static Transfers.Task upload(final GitHubApi api, final String owner, final String repo,
                                        final String branch, final String base, final String message,
                                        final List<File> roots, final boolean includeRoot,
                                        final boolean skipJunk, final boolean force) {
        return job -> {
            final Context app = job.app;
            final ContentResolver cr = app.getContentResolver();
            job.progress(app.getString(R.string.tr_scanning), 0, 0);
            List<FileScanner.Item> all = new ArrayList<>();
            FileScanner.scanFiles(roots, includeRoot, skipJunk, all);
            if (all.isEmpty()) {
                job.message = app.getString(R.string.no_files);
                return;
            }
            job.check();

            boolean empty = false;
            try {
                api.getBranchSha(owner, repo, branch);
            } catch (GitHubApi.ApiException e) {
                if (e.code == 404 || e.code == 409) empty = true;
                else throw e;
            }

            final int total = all.size();
            final String[] shas = new String[total];
            final boolean[] skipped = new boolean[total];
            final boolean[] same = new boolean[total];
            final long[] sizes = new long[total];
            final List<String> skippedNames = new ArrayList<>();
            int first = 0;
            if (empty) {
                for (; first < total; first++) {
                    FileScanner.Item it = all.get(first);
                    byte[] data = readBytes(cr, it.uri, -1);
                    if (data == null) {
                        skipped[first] = true;
                        skippedNames.add(it.path);
                        continue;
                    }
                    api.putFile(owner, repo, base.isEmpty() ? it.path : base + "/" + it.path, data,
                            total > 1 ? message + " [skip ci]" : message);
                    shas[first] = "";
                    first++;
                    break;
                }
            }

            final Map<String, String> existing = new HashMap<>();
            if ((!empty || first > 0) && !force) {
                try {
                    existing.putAll(api.blobShaMap(owner, repo, branch));
                } catch (Exception ignored) {
                }
            }

            final String[] texts = new String[total];
            final AtomicInteger doneCount = new AtomicInteger(first);
            final AtomicLong coolUntil = new AtomicLong(0);
            final Semaphore bigGate = new Semaphore(1);
            final ExecutorService ex = Executors.newFixedThreadPool(TransferTasks.PARALLEL);
            final String startHead = first < total ? api.getBranchSha(owner, repo, branch) : null;
            final String[] chain = {startHead};
            boolean published = false;
            int batchNo = 0;
            try {
                int idx = first;
                while (idx < total) {
                    job.check();
                    final int from = idx;
                    final AtomicLong inlineBytes = new AtomicLong(0);
                    int to = from;
                    long acc = 0;
                    while (to < total && to - from < BATCH_FILES && (acc < BATCH_BYTES || to == from)) {
                        long sz = FileScanner.size(cr, all.get(to).uri);
                        sizes[to] = sz;
                        if (sz > 0) acc += Math.min(sz, TransferTasks.MAX_FILE_BYTES);
                        to++;
                    }
                    final int end = to;
                    final AtomicReference<Throwable> error = new AtomicReference<>();
                    List<Future<?>> futures = new ArrayList<>();
                    for (int i = from; i < end; i++) {
                        final int k = i;
                        final FileScanner.Item it = all.get(i);
                        final long size = sizes[i];
                        futures.add(ex.submit(() -> {
                            if (error.get() != null || job.cancelled()) return;
                            try {
                                String dest = base.isEmpty() ? it.path : base + "/" + it.path;
                                if (size > TransferTasks.MAX_FILE_BYTES) {
                                    skipped[k] = true;
                                } else {
                                    boolean big = size < 0 || size > BIG;
                                    if (big) bigGate.acquire();
                                    try {
                                        String local = size >= 0 ? TransferHash.gitSha(cr, it.uri, size) : null;
                                        if (local != null && local.equals(existing.get(dest))) {
                                            same[k] = true;
                                        } else {
                                            byte[] data = readBytes(cr, it.uri, size);
                                            if (data == null) {
                                                skipped[k] = true;
                                            } else {
                                                String text = inlineText(data, inlineBytes);
                                                if (text != null) texts[k] = text;
                                                else shas[k] = blob(api, owner, repo, data, coolUntil, job);
                                            }
                                        }
                                    } finally {
                                        if (big) bigGate.release();
                                    }
                                }
                                int n = doneCount.incrementAndGet();
                                job.progress(n + "/" + total + "  " + it.path, n, total);
                            } catch (Throwable t) {
                                error.compareAndSet(null, t);
                            }
                        }));
                    }
                    for (Future<?> f : futures) f.get();
                    Throwable err = error.get();
                    if (err instanceof Exception) throw (Exception) err;
                    if (err != null) throw new IOException(String.valueOf(err));
                    job.check();

                    List<GitHubApi.TreeEntry> entries = new ArrayList<>();
                    for (int i = from; i < end; i++) {
                        FileScanner.Item it = all.get(i);
                        String dest = base.isEmpty() ? it.path : base + "/" + it.path;
                        if (skipped[i]) {
                            skippedNames.add(it.path);
                        } else if (same[i]) {
                            continue;
                        } else if (texts[i] != null) {
                            entries.add(GitHubApi.TreeEntry.inline(dest, texts[i]));
                        } else if (shas[i] != null && !shas[i].isEmpty()) {
                            entries.add(new GitHubApi.TreeEntry(dest, shas[i]));
                        }
                    }
                    if (!entries.isEmpty()) {
                        batchNo++;
                        job.progress(app.getString(R.string.committing), doneCount.get(), total);
                        String msgN = end < total || batchNo > 1 ? message + " (" + batchNo + ")" : message;
                        chain[0] = stage(api, owner, repo, chain[0], entries, msgN, job, coolUntil);
                    }
                    for (int i = from; i < end; i++) texts[i] = null;
                    idx = end;
                }
                if (chain[0] != null && !chain[0].equals(startHead)) {
                    job.progress(app.getString(R.string.upload_publishing), total, total);
                    publish(api, owner, repo, branch, chain[0], message);
                }
                published = true;
            } finally {
                ex.shutdownNow();
                if (!published && chain[0] != null && !chain[0].equals(startHead)) {
                    try {
                        publish(api, owner, repo, branch, chain[0], message);
                    } catch (Exception ignored) {
                    }
                }
                RepoTree.invalidate(app, owner, repo, branch);
            }

            StringBuilder sb = new StringBuilder(app.getString(R.string.upload_summary, total - skippedNames.size()));
            if (!skippedNames.isEmpty()) {
                StringBuilder names = new StringBuilder();
                for (int i = 0; i < Math.min(skippedNames.size(), 10); i++) names.append(skippedNames.get(i)).append('\n');
                sb.append("\n\n").append(app.getString(R.string.skipped_summary, skippedNames.size(), names.toString()));
            }
            job.message = sb.toString();
        };
    }

    static String inlineText(byte[] data, AtomicLong budget) {
        int len = data.length;
        if (len == 0 || len > INLINE_FILE_MAX) return null;
        if (len >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) return null;
        for (byte b : data) if (b == 0) return null;
        String text;
        try {
            text = java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(data)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            return null;
        }
        if (budget.addAndGet(len) > INLINE_BATCH_MAX) {
            budget.addAndGet(-len);
            return null;
        }
        return text;
    }

    static String stage(GitHubApi api, String owner, String repo, String parent,
                                List<GitHubApi.TreeEntry> entries, String message, Transfers.Job job,
                                AtomicLong coolUntil) throws Exception {
        for (int attempt = 0; ; attempt++) {
            long wait = coolUntil.get() - System.currentTimeMillis();
            if (wait > 0) Thread.sleep(Math.min(wait, 90000L));
            job.check();
            try {
                return api.commitTree(owner, repo, parent, entries, message);
            } catch (GitHubApi.ApiException e) {
                boolean rate = e.code == 403 || e.code == 429;
                if (!(rate || e.code >= 500) || attempt >= 5) throw e;
                if (rate) {
                    final long until = System.currentTimeMillis() + Math.min(Math.max(e.waitMs, 3000L), 90000L);
                    coolUntil.updateAndGet(v -> Math.max(v, until));
                }
            } catch (IOException e) {
                if (attempt >= 5) throw e;
            }
            Thread.sleep(Math.min(30000L, 1500L << attempt));
        }
    }

    static void publish(GitHubApi api, String owner, String repo, String branch, String head,
                                String message) throws Exception {
        try {
            api.moveBranch(owner, repo, branch, head, false);
        } catch (GitHubApi.ApiException e) {
            if (e.code != 422 && e.code != 409) throw e;
            api.mergeBranches(owner, repo, branch, head, message);
        }
    }

    static UploadPreview preview(GitHubApi api, ContentResolver cr, String owner, String repo, String branch,
                                  String base, List<File> roots, boolean includeRoot, boolean skipJunk,
                                  UploadStop stop) throws Exception {
        UploadPreview p = new UploadPreview();
        List<FileScanner.Item> all = new ArrayList<>();
        FileScanner.scanFiles(roots, includeRoot, skipJunk, all);
        if (skipJunk) {
            List<FileScanner.Item> raw = new ArrayList<>();
            FileScanner.scanFiles(roots, includeRoot, false, raw);
            p.ignored = Math.max(0, raw.size() - all.size());
        }
        boolean empty = false;
        Map<String, String> existing = new HashMap<>();
        try {
            api.getBranchSha(owner, repo, branch);
            existing.putAll(api.blobShaMap(owner, repo, branch));
        } catch (GitHubApi.ApiException e) {
            if (e.code == 404 || e.code == 409) empty = true;
            else throw e;
        }
        for (FileScanner.Item it : all) {
            if (stop.now()) throw new Transfers.Cancelled();
            long size = FileScanner.size(cr, it.uri);
            if (size > TransferTasks.MAX_FILE_BYTES) {
                p.tooBig++;
                continue;
            }
            p.files++;
            if (size > 0) p.bytes += size;
            String dest = base.isEmpty() ? it.path : base + "/" + it.path;
            String remote = empty ? null : existing.get(dest);
            if (remote == null) {
                p.fresh++;
                if (size > 0) p.uploadBytes += size;
            } else {
                String local = size >= 0 ? TransferHash.gitSha(cr, it.uri, size) : null;
                if (remote.equals(local)) {
                    p.same++;
                } else {
                    p.changed++;
                    if (size > 0) p.uploadBytes += size;
                }
            }
        }
        return p;
    }

    /** createBlob that backs off (shared by every worker) when GitHub rate limits or hiccups. */
    static String blob(GitHubApi api, String owner, String repo, byte[] data, AtomicLong coolUntil,
                               Transfers.Job job) throws Exception {
        for (int attempt = 0; ; attempt++) {
            long wait = coolUntil.get() - System.currentTimeMillis();
            if (wait > 0) Thread.sleep(Math.min(wait, 90000L));
            job.check();
            long ms = Math.min(30000L, 1500L << attempt);
            try {
                return api.createBlob(owner, repo, data);
            } catch (GitHubApi.ApiException e) {
                boolean rate = e.code == 403 || e.code == 429;
                if (!(rate || e.code >= 500) || attempt >= 6) throw e;
                if (rate) {
                    final long until = System.currentTimeMillis() + Math.max(ms, Math.min(e.waitMs, 90000L));
                    coolUntil.updateAndGet(v -> Math.max(v, until));
                }
            } catch (IOException e) {
                if (attempt >= 6) throw e;
            }
            Thread.sleep(ms);
        }
    }

    static List<SecretScan.Finding> scanRoots(ContentResolver cr, List<File> roots, boolean includeRoot,
                                              boolean skipJunk) throws IOException {
        List<FileScanner.Item> all = new ArrayList<>();
        FileScanner.scanFiles(roots, includeRoot, skipJunk, all);
        List<SecretScan.Finding> out = new ArrayList<>();
        int scanned = 0;
        for (FileScanner.Item it : all) {
            if (out.size() >= 25 || scanned++ > 3000) break;
            long size = -1;
            try {
                size = new File(it.uri.getPath()).length();
            } catch (Exception ignored) {
            }
            if (size > 512 * 1024) {
                SecretScan.Finding nf = SecretScan.nameFinding(it.path);
                if (nf != null) out.add(nf);
                continue;
            }
            byte[] data = readBytes(cr, it.uri, size);
            if (data == null) {
                SecretScan.Finding nf = SecretScan.nameFinding(it.path);
                if (nf != null) out.add(nf);
                continue;
            }
            boolean binary = false;
            for (int i = 0; i < Math.min(data.length, 4096); i++) {
                if (data[i] == 0) {
                    binary = true;
                    break;
                }
            }
            if (binary) {
                SecretScan.Finding nf = SecretScan.nameFinding(it.path);
                if (nf != null) out.add(nf);
            } else {
                out.addAll(SecretScan.scan(it.path, new String(data, java.nio.charset.StandardCharsets.UTF_8)));
            }
        }
        return out;
    }

    static byte[] readBytes(ContentResolver cr, Uri u, long hint) throws IOException {
        InputStream is;
        try {
            is = cr.openInputStream(u);
        } catch (java.io.FileNotFoundException e) {
            return null;
        }
        if (is == null) return null;
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream(hint > 0 && hint <= TransferTasks.MAX_FILE_BYTES ? (int) hint + 16 : 16384);
            byte[] buf = new byte[32768];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
                if (bos.size() > TransferTasks.MAX_FILE_BYTES) return null;
            }
            return bos.toByteArray();
        } finally {
            is.close();
        }
    }
}
