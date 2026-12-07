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

/** The actual work of the background transfers (see {@link Transfers}). Nothing here touches an Activity. */
public final class TransferTasks {
    private TransferTasks() {
    }

    static final int MAX_FILE_BYTES = 25 * 1024 * 1024;
    static final int PARALLEL = 4;
    private static final int RETRIES = 5;
    // ------------------------------------------------------------------ where downloads go

    // ------------------------------------------------------------------ download

    /**
     * Reserves the whole file on disk BEFORE the first byte arrives: the storage is checked up front
     * (a clear "not enough space" instead of a failure at 90%), and writing into an already sized
     * file is faster because the file system does not have to grow it chunk by chunk.
     */
    static void reserve(Transfers.Job job, File dest, RandomAccessFile raf, long size) throws IOException {
        if (size <= 0) return;
        job.progress(job.app.getString(R.string.tr_reserving, Fmt.size(size)), 0, 0);
        File dir = dest.getParentFile();
        if (dir != null) {
            long free = dir.getUsableSpace();
            if (free > 0 && free < size + 8L * 1024 * 1024) {
                throw new IOException(job.app.getString(R.string.tr_no_space, Fmt.size(size)));
            }
        }
        try {
            android.system.Os.posix_fallocate(raf.getFD(), 0, size);
        } catch (Exception unsupported) {
            // some file systems cannot pre-allocate: a sized (sparse) file is still reserved
            raf.setLength(size);
        }
        job.check();
        job.progressBytes(dest.getName(), 0, size);
    }

    private static Transfers.Task downloadExtract(final Transfers.Src src, final File dest, final boolean extractApk) {
        return job -> {
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists())
                parent.mkdirs();
            job.progress(job.app.getString(R.string.tr_connecting), 0, 0);
            boolean ok = false;
            try {
                HttpURLConnection c = src.open();
                try {
                    long total = c.getContentLengthLong();
                    InputStream in = c.getInputStream();
                    RandomAccessFile raf;
                    try {
                        raf = new RandomAccessFile(dest, "rw");
                    } catch (IOException openFail) {
                        in.close();
                        throw new IOException(job.app.getString(R.string.save_failed, dest.getParent()), openFail);
                    }
                    try {
                        OutputStream out = Channels.newOutputStream(raf.getChannel());
                        GitHubApi.Progress prog = (done, tot) -> {
                            job.progressBytes(dest.getName(), done, tot);
                            job.check();
                        };
                        long written = 0;
                        if (extractApk) {
                            ZipInputStream zin = new ZipInputStream(in);
                            ZipEntry e;
                            boolean found = false;
                            while ((e = zin.getNextEntry()) != null) {
                                if (!e.isDirectory() && e.getName().toLowerCase(Locale.US).endsWith(".apk")) {
                                    reserve(job, dest, raf, e.getSize());
                                    written = GitHubApi.copy(zin, out, e.getSize(), prog);
                                    found = true;
                                    break;
                                }
                            }
                            if (!found) throw new IOException(job.app.getString(R.string.no_apk_in_artifact));
                        } else {
                            reserve(job, dest, raf, total);
                            written = GitHubApi.copy(in, out, total, prog);
                        }
                        // drop whatever is left of the reserved size (compressed or unknown-length sources)
                        raf.setLength(written);
                        ok = true;
                    } finally {
                        try {
                            raf.close();
                        } catch (Exception ignored) {
                        }
                        try {
                            in.close();
                        } catch (Exception ignored) {
                        }
                    }
                } finally {
                    c.disconnect();
                }
            } finally {
                // never leave a half-written or empty file behind
                if (!ok)
                    dest.delete();
            }
            job.message = job.app.getString(R.string.tr_saved_to, dest.getAbsolutePath());
            if (extractApk) {
                job.openIntent = TransferUpdate.installIntent(job.app, dest);
                job.message = job.message + "\n" + job.app.getString(R.string.tr_tap_install);
            } else {
                job.openIntent = new Intent(job.app, FileManagerActivity.class)
                        .putExtra("path", dest.getParent());
            }
        };
    }

    private static long[] contentRange(String h) {
        if (h == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)").matcher(h.trim());
        if (!m.find()) return null;
        try {
            long total = "*".equals(m.group(3)) ? -1 : Long.parseLong(m.group(3));
            return new long[]{Long.parseLong(m.group(1)), total};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long readInfo(File info) {
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(info))) {
            String l = br.readLine();
            return l == null ? -1 : Long.parseLong(l.trim());
        } catch (Exception e) {
            return -1;
        }
    }

    private static void writeInfo(File info, long total) {
        try (FileOutputStream o = new FileOutputStream(info)) {
            o.write(String.valueOf(total).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    private static void moveInto(File from, File to) throws IOException {
        if (to.exists() && !to.delete()) throw new IOException(to.getName());
        if (from.renameTo(to)) return;
        try (InputStream in = new java.io.FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
        from.delete();
    }

    public static Transfers.Task download(final Transfers.Src src, final File dest, final boolean extractApk) {
        if (extractApk) return downloadExtract(src, dest, true);
        return job -> {
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists())
                parent.mkdirs();
            final File part = new File(dest.getPath() + ".part");
            final File info = new File(dest.getPath() + ".part.info");
            boolean finished = false;
            int attempt = 0;
            boolean noResume = false;
            try {
                for (; ; ) {
                    job.check();
                    long have = part.isFile() ? part.length() : 0;
                    if (have > 0 && !info.isFile()) {
                        part.delete();
                        have = 0;
                    }
                    job.progress(job.app.getString(R.string.tr_connecting), 0, 0);
                    try {
                        HttpURLConnection c;
                        try {
                            GitHubApi.rangeFrom(have);
                            try {
                                c = src.open();
                            } finally {
                                GitHubApi.rangeFrom(0);
                            }
                        } catch (GitHubApi.ApiException e) {
                            if (e.code == 416 && have > 0) {
                                part.delete();
                                info.delete();
                                continue;
                            }
                            throw e;
                        }
                        try {
                            int code = c.getResponseCode();
                            long start;
                            long total;
                            if (have > 0 && code == 206) {
                                long[] cr = contentRange(c.getHeaderField("Content-Range"));
                                long saved = readInfo(info);
                                if (cr == null || cr[0] != have || (cr[1] > 0 && saved > 0 && cr[1] != saved)) {
                                    part.delete();
                                    info.delete();
                                    throw new TransferRestart();
                                }
                                start = have;
                                total = cr[1];
                            } else {
                                if (have > 0) {
                                    noResume = true;
                                    job.progress(job.app.getString(R.string.tr_no_resume), 0, 0);
                                }
                                start = 0;
                                total = c.getContentLengthLong();
                                writeInfo(info, total);
                            }
                            long need = total > 0 ? total - start : 0;
                            if (need > 0 && parent != null) {
                                long free = parent.getUsableSpace();
                                if (free > 0 && free < need + 8L * 1024 * 1024) {
                                    throw new TransferNoSpace(job.app.getString(R.string.tr_no_space, Fmt.size(need)));
                                }
                            }
                            final long base = start;
                            final long tot = total;
                            try (InputStream in = c.getInputStream();
                                 RandomAccessFile raf = new RandomAccessFile(part, "rw")) {
                                raf.setLength(start);
                                raf.seek(start);
                                OutputStream out = Channels.newOutputStream(raf.getChannel());
                                long written = GitHubApi.copy(in, out, tot, (d, t) -> {
                                    job.progressBytes(dest.getName(), base + d, tot > 0 ? tot : 0);
                                    job.check();
                                });
                                if (tot > 0 && start + written != tot) throw new IOException("Incomplete download");
                            }
                        } finally {
                            c.disconnect();
                        }
                        moveInto(part, dest);
                        info.delete();
                        finished = true;
                        break;
                    } catch (TransferRestart r) {
                        continue;
                    } catch (Transfers.Cancelled | TransferNoSpace e) {
                        throw e;
                    } catch (GitHubApi.ApiException e) {
                        boolean transientErr = e.code >= 500 || e.code == 429;
                        if (!transientErr || ++attempt > RETRIES) throw e;
                        job.progress(job.app.getString(noResume ? R.string.tr_retry_start : R.string.tr_retry_resume,
                                attempt, RETRIES), 0, 0);
                        Thread.sleep(Math.min(20000L, 1500L << attempt));
                    } catch (IOException e) {
                        if (++attempt > (noResume ? 2 : RETRIES)) throw e;
                        job.progress(job.app.getString(noResume ? R.string.tr_retry_start : R.string.tr_retry_resume,
                                attempt, noResume ? 2 : RETRIES), 0, 0);
                        Thread.sleep(Math.min(20000L, 1500L << attempt));
                    }
                }
            } catch (Transfers.Cancelled c) {
                part.delete();
                info.delete();
                throw c;
            } finally {
                if (!finished && dest.isFile() && dest.length() == 0)
                    dest.delete();
            }
            job.message = job.app.getString(R.string.tr_saved_to, dest.getAbsolutePath());
            job.openIntent = new Intent(job.app, FileManagerActivity.class).putExtra("path", dest.getParent());
        };
    }

    public static void cleanParts() {
        try {
            long limit = System.currentTimeMillis() - 7L * 24 * 3600 * 1000;
            cleanDir(TransferPaths.rootDir(), 0, limit);
        } catch (Throwable ignored) {
        }
    }

    private static void cleanDir(File d, int depth, long limit) {
        File[] kids = d.listFiles();
        if (kids == null || depth > 3) return;
        for (File k : kids) {
            if (k.isDirectory()) {
                cleanDir(k, depth + 1, limit);
            } else {
                String n = k.getName();
                if ((n.endsWith(".part") || n.endsWith(".part.info")) && k.lastModified() < limit)
                    k.delete();
            }
        }
    }

    // ------------------------------------------------------------------ repository downloads

    private static final long MAX_WAIT_MS = 45_000L;
    private static final long GIVE_UP_MS = 120_000L;
    private static final int MAX_ATTEMPTS = 4;

    private static long backoff(GitHubApi.ApiException e, int attempt) {
        long w = e.waitMs > 0 ? e.waitMs : (1500L << Math.min(attempt, 4));
        return Math.min(w, MAX_WAIT_MS) + (long) (Math.random() * 400);
    }

    private static boolean isRate(GitHubApi.ApiException e) {
        return e.code == 429 || (e.code == 403 && e.waitMs > 0);
    }

    private static String covering(String p, List<String> sel) {
        for (String s : sel) if (p.equals(s) || p.startsWith(s + "/")) return s;
        return null;
    }

    private static File safeOut(File destDir, String root, String rel) throws IOException {
        if (rel.isEmpty() || rel.contains("..")) return null;
        File out = new File(destDir, rel);
        return out.getCanonicalPath().startsWith(root) ? out : null;
    }

    /** One file: resumes a .part with Range, retries with capped back-off, checks the git blob sha. */
    private static void fetchFile(final Transfers.Job job, GitHubApi api, String owner, String repo, String branch,
                                  TransferItem it, File out, TransferGate gate, AtomicBoolean direct, TransferMeter meter) throws Exception {
        File dir = out.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        File tmp = new File(out.getPath() + ".part");
        int attempt = 0;
        for (; ; ) {
            job.check();
            gate.await(job);
            long from = tmp.isFile() ? tmp.length() : 0;
            if (it.size > 0 && from >= it.size) {
                tmp.delete();
                from = 0;
            }
            long counted = 0;
            HttpURLConnection c = null;
            try {
                GitHubApi.directDownload(direct.get());
                GitHubApi.rangeFrom(from);
                try {
                    c = api.openDownload(api.contentRawPath(owner, repo, it.path, branch), "application/vnd.github.raw");
                } finally {
                    GitHubApi.rangeFrom(0);
                    GitHubApi.directDownload(false);
                }
                boolean ranged = from > 0 && c.getResponseCode() == 206;
                if (!ranged) from = 0;
                meter.bytes.addAndGet(from);
                counted = from;
                try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(tmp, ranged)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        os.write(buf, 0, n);
                        meter.bytes.addAndGet(n);
                        counted += n;
                        meter.report(it.path, false);
                        job.check();
                    }
                }
                moveInto(tmp, out);
                if (!it.sha.isEmpty() && !it.sha.equals(TransferHash.gitSha(out))) {
                    meter.bytes.addAndGet(-counted);
                    counted = 0;
                    out.delete();
                    throw new IOException(job.app.getString(R.string.dl_checksum, it.path));
                }
                return;
            } catch (Transfers.Cancelled e) {
                meter.bytes.addAndGet(-counted);
                throw e;
            } catch (GitHubApi.ApiException e) {
                meter.bytes.addAndGet(-counted);
                if (isRate(e)) {
                    if (e.waitMs > GIVE_UP_MS) {
                        GitHubApi.ApiException give = new GitHubApi.ApiException(e.code,
                                job.app.getString(R.string.dl_rate_limited, (int) (e.waitMs / 1000L)));
                        give.waitMs = e.waitMs;
                        throw give;
                    }
                    gate.hit(backoff(e, attempt));
                } else if (e.code < 500) {
                    tmp.delete();
                    throw e;
                } else {
                    Thread.sleep(backoff(e, attempt));
                }
                if (++attempt >= MAX_ATTEMPTS) throw e;
            } catch (IOException e) {
                meter.bytes.addAndGet(-counted);
                if (direct.get() && Mirror.active() && (e instanceof java.net.ConnectException
                        || e instanceof java.net.UnknownHostException
                        || e instanceof java.net.SocketTimeoutException)) {
                    direct.set(false);
                }
                if (++attempt >= MAX_ATTEMPTS) throw e;
                Thread.sleep(1500L << Math.min(attempt, 4));
            } finally {
                if (c != null) c.disconnect();
            }
        }
    }

    private static List<String> downloadParallel(final Transfers.Job job, final GitHubApi api, final String owner,
                                                 final String repo, final String branch, List<TransferItem> items,
                                                 final File destDir, final String root, final TransferMeter meter,
                                                 final AtomicInteger skipped, final AtomicBoolean direct) throws Exception {
        final TransferGate gate = new TransferGate();
        final java.util.concurrent.ConcurrentLinkedQueue<String> failed = new java.util.concurrent.ConcurrentLinkedQueue<>();
        final AtomicReference<Exception> fatal = new AtomicReference<>();
        int workers = Math.min(items.size(), items.size() >= 24 ? 6 : PARALLEL);
        if (workers < 1) return new ArrayList<>();
        ExecutorService ex = Executors.newFixedThreadPool(workers);
        List<Future<Object>> fs = new ArrayList<>();
        try {
            for (final TransferItem it : items) {
                fs.add(ex.submit(() -> {
                    if (fatal.get() != null) return null;
                    try {
                        File out = safeOut(destDir, root, it.rel);
                        if (out == null) {
                            failed.add(it.path);
                            return null;
                        }
                        if (out.isFile() && !it.sha.isEmpty() && it.sha.equals(TransferHash.gitSha(out))) {
                            meter.bytes.addAndGet(it.size);
                            skipped.incrementAndGet();
                        } else {
                            fetchFile(job, api, owner, repo, branch, it, out, gate, direct, meter);
                        }
                        meter.files.incrementAndGet();
                        meter.report(it.path, true);
                    } catch (Transfers.Cancelled e) {
                        fatal.compareAndSet(null, e);
                    } catch (GitHubApi.ApiException e) {
                        if (isRate(e)) {
                            fatal.compareAndSet(null, e);
                        } else {
                            failed.add(it.path);
                        }
                    } catch (Exception e) {
                        failed.add(it.path);
                    }
                    return null;
                }));
            }
            for (Future<Object> f : fs) f.get();
        } finally {
            ex.shutdownNow();
        }
        Exception fe = fatal.get();
        if (fe != null) throw fe;
        return new ArrayList<>(failed);
    }

    /** One zipball stream; only the selected paths are written. Returns the paths that are now on disk. */
    private static java.util.Set<String> downloadZip(final Transfers.Job job, GitHubApi api, String owner, String repo,
                                                     String branch, List<String> sel, Map<String, TransferItem> known,
                                                     File destDir, String root, TransferMeter meter, AtomicInteger skipped,
                                                     AtomicBoolean direct) throws Exception {
        final java.util.Set<String> done = new java.util.HashSet<>();
        HttpURLConnection c;
        try {
            GitHubApi.directDownload(direct.get());
            c = api.openZipball(owner, repo, branch);
        } finally {
            GitHubApi.directDownload(false);
        }
        try (ZipInputStream zin = new ZipInputStream(new java.io.BufferedInputStream(c.getInputStream(), 65536))) {
            byte[] buf = new byte[65536];
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                job.check();
                if (e.isDirectory()) continue;
                String name = e.getName();
                int slash = name.indexOf('/');
                if (slash < 0) continue;
                String p = name.substring(slash + 1);
                String base = covering(p, sel);
                if (base == null) continue;
                File out = safeOut(destDir, root, p.substring(base.lastIndexOf('/') + 1));
                if (out == null) continue;
                TransferItem it = known.get(p);
                if (it != null && out.isFile() && !it.sha.isEmpty() && it.sha.equals(TransferHash.gitSha(out))) {
                    meter.bytes.addAndGet(it.size);
                    skipped.incrementAndGet();
                    meter.files.incrementAndGet();
                    done.add(p);
                    meter.report(p, false);
                    continue;
                }
                File dir = out.getParentFile();
                if (dir != null && !dir.exists()) dir.mkdirs();
                File tmp = new File(out.getPath() + ".part");
                try (OutputStream os = new FileOutputStream(tmp)) {
                    int n;
                    while ((n = zin.read(buf)) != -1) {
                        os.write(buf, 0, n);
                        meter.bytes.addAndGet(n);
                        meter.report(p, false);
                        job.check();
                    }
                } catch (RuntimeException | IOException ex) {
                    tmp.delete();
                    throw ex;
                }
                moveInto(tmp, out);
                meter.files.incrementAndGet();
                done.add(p);
                meter.report(p, true);
            }
        } finally {
            c.disconnect();
        }
        return done;
    }

    public static Transfers.Task downloadRepoPaths(final GitHubApi api, final String owner, final String repo,
                                                   final String branch, final List<String> paths,
                                                   final File destDir) {
        return job -> {
            job.progress(job.app.getString(R.string.tr_connecting), 0, 0);
            final AtomicBoolean direct = new AtomicBoolean(Store.directDownloads(job.app));

            // 1) what to download: from the cached tree (no extra requests); huge repos fall back to per-folder trees
            RepoTree.Snapshot snap = RepoTree.cached(job.app, owner, repo, branch);
            if (snap == null) snap = RepoTree.fetch(job.app, api, owner, repo, branch, null);
            final List<TransferItem> items = new ArrayList<>();
            long repoBytes = 0;
            if (snap.truncated) {
                for (GitHubApi.BlobInfo b : api.listBlobsForPaths(owner, repo, branch, paths)) {
                    String cov = covering(b.path, paths);
                    if (cov == null) continue;
                    items.add(new TransferItem(b.path, b.path.substring(cov.lastIndexOf('/') + 1), b.size, b.sha));
                }
            } else {
                for (int i = 0; i < snap.raw.length(); i++) {
                    org.json.JSONArray e = snap.raw.getJSONArray(i);
                    if (!"blob".equals(e.getString(1))) continue;
                    String p = e.getString(0);
                    long size = e.optLong(3, 0);
                    repoBytes += size;
                    String cov = covering(p, paths);
                    if (cov == null) continue;
                    items.add(new TransferItem(p, p.substring(cov.lastIndexOf('/') + 1), size, e.optString(2, "")));
                }
            }
            if (items.isEmpty()) {
                job.message = job.app.getString(R.string.no_files);
                return;
            }
            long totalBytes = 0;
            for (TransferItem it : items) totalBytes += it.size;
            if (!destDir.exists() && !destDir.mkdirs()) throw new IOException(destDir.getAbsolutePath());
            long free = destDir.getUsableSpace();
            if (free > 0 && free < totalBytes + 8L * 1024 * 1024) {
                throw new TransferNoSpace(job.app.getString(R.string.tr_no_space, Fmt.size(totalBytes)));
            }
            final String root = destDir.getCanonicalPath() + File.separator;
            final TransferMeter meter = new TransferMeter(job, totalBytes, items.size());
            final AtomicInteger skipped = new AtomicInteger();
            meter.report("", true);

            // 2) one zipball stream for folders / big selections, parallel workers for a few single files
            boolean useZip = items.size() > 1 && (items.size() >= 60
                    || (repoBytes > 0 && totalBytes * 4 >= repoBytes));
            List<TransferItem> todo = items;
            if (useZip) {
                Map<String, TransferItem> known = new HashMap<>();
                for (TransferItem it : items) known.put(it.path, it);
                java.util.Set<String> got = null;
                try {
                    got = downloadZip(job, api, owner, repo, branch, paths, known, destDir, root, meter, skipped, direct);
                } catch (Transfers.Cancelled e) {
                    throw e;
                } catch (Exception e) {
                    // the stream broke or the zipball is not reachable: finish the rest file by file
                    got = new java.util.HashSet<>();
                    for (TransferItem it : items) {
                        File o = safeOut(destDir, root, it.rel);
                        if (o != null && o.isFile() && !it.sha.isEmpty() && it.sha.equals(TransferHash.gitSha(o))) got.add(it.path);
                    }
                    meter.files.set(got.size());
                }
                todo = new ArrayList<>();
                for (TransferItem it : items) if (!got.contains(it.path)) todo.add(it);
            }
            List<String> failed = downloadParallel(job, api, owner, repo, branch, todo, destDir, root, meter,
                    skipped, direct);

            if (!failed.isEmpty()) {
                StringBuilder sb = new StringBuilder(job.app.getString(R.string.tr_partial_failed, failed.size()));
                for (int i = 0; i < Math.min(5, failed.size()); i++) sb.append('\n').append(failed.get(i));
                throw new IOException(sb.toString());
            }
            int total = meter.files.get();
            job.message = job.app.getString(R.string.tr_saved_to, destDir.getAbsolutePath())
                    + "\n" + job.app.getString(R.string.tr_files_skipped_n, total - skipped.get(), skipped.get());
            job.openIntent = new Intent(job.app, FileManagerActivity.class).putExtra("path", destDir.getAbsolutePath());
        };
    }

    // ------------------------------------------------------------------ app update

}
