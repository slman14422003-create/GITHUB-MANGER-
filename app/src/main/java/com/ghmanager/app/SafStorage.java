package com.ghmanager.app;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Storage Access Framework access: persisted folder grants and basic document operations. */
final class SafStorage {
    static final class Doc {
        final Uri uri;
        final String id;
        final String name;
        final boolean dir;
        final long size;
        final long modified;
        final String mime;

        Doc(Uri uri, String id, String name, String mime, long size, long modified) {
            this.uri = uri;
            this.id = id;
            this.name = name == null ? "" : name;
            this.mime = mime == null ? "" : mime;
            this.dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
            this.size = size;
            this.modified = modified;
        }
    }

    private static final String[] COLS = {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
    };

    private SafStorage() {
    }

    static Intent pickTreeIntent() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        return i;
    }

    /** Persists the grant and remembers the folder. Returns false when the system refuses. */
    static boolean grant(Context c, Uri tree) {
        if (tree == null) return false;
        try {
            c.getContentResolver().takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException e) {
            return false;
        }
        Store.setSafTrees(c, SafTrees.add(Store.safTrees(c), tree.toString()));
        return true;
    }

    static void revoke(Context c, String uri) {
        try {
            c.getContentResolver().releasePersistableUriPermission(Uri.parse(uri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // the grant is already gone; the stored entry is removed below either way
        }
        Store.setSafTrees(c, SafTrees.remove(Store.safTrees(c), uri));
    }

    /** Granted folders that the system still honours; stale entries are dropped. */
    static List<Uri> trees(Context c) {
        Set<String> live = new LinkedHashSet<>();
        for (UriPermission p : c.getContentResolver().getPersistedUriPermissions()) {
            if (p.isReadPermission()) live.add(p.getUri().toString());
        }
        List<Uri> out = new ArrayList<>();
        List<String> keep = new ArrayList<>();
        for (String s : Store.safTrees(c)) {
            if (live.contains(s)) {
                out.add(Uri.parse(s));
                keep.add(s);
            }
        }
        if (keep.size() != Store.safTrees(c).size()) Store.setSafTrees(c, keep);
        return out;
    }

    static String treeLabel(Uri tree) {
        try {
            return SafTrees.labelOf(DocumentsContract.getTreeDocumentId(tree));
        } catch (IllegalArgumentException e) {
            return tree.toString();
        }
    }

    static String rootId(Uri tree) {
        return DocumentsContract.getTreeDocumentId(tree);
    }

    static List<Doc> list(Context c, Uri tree, String parentId) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        List<Doc> out = new ArrayList<>();
        try (Cursor cur = c.getContentResolver().query(children, COLS, null, null, null)) {
            if (cur == null) return out;
            while (cur.moveToNext()) {
                String id = cur.getString(0);
                out.add(new Doc(DocumentsContract.buildDocumentUriUsingTree(tree, id), id,
                        cur.getString(1), cur.getString(2),
                        cur.isNull(3) ? 0 : cur.getLong(3), cur.isNull(4) ? 0 : cur.getLong(4)));
            }
        } catch (RuntimeException e) {
            return out;
        }
        Collections.sort(out, new Comparator<Doc>() {
            @Override
            public int compare(Doc a, Doc b) {
                if (a.dir != b.dir) return a.dir ? -1 : 1;
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    static Uri createDir(Context c, Uri tree, String parentId, String name) throws IOException {
        return create(c, tree, parentId, DocumentsContract.Document.MIME_TYPE_DIR, SafTrees.safeFileName(name));
    }

    static Uri createFile(Context c, Uri tree, String parentId, String mime, String name) throws IOException {
        return create(c, tree, parentId, mime == null ? "application/octet-stream" : mime,
                SafTrees.safeFileName(name));
    }

    private static Uri create(Context c, Uri tree, String parentId, String mime, String name) throws IOException {
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId);
        Uri made;
        try {
            made = DocumentsContract.createDocument(c.getContentResolver(), parent, mime, name);
        } catch (Exception e) {
            throw new IOException(e.getMessage() == null ? "create failed" : e.getMessage(), e);
        }
        if (made == null) throw new IOException("create failed");
        return made;
    }

    static void delete(Context c, Uri doc) throws IOException {
        boolean ok;
        try {
            ok = DocumentsContract.deleteDocument(c.getContentResolver(), doc);
        } catch (Exception e) {
            throw new IOException(e.getMessage() == null ? "delete failed" : e.getMessage(), e);
        }
        if (!ok) throw new IOException("delete failed");
    }

    /** Copies a document into the app cache so the existing File based upload code can use it. */
    static File toCache(Context c, Doc d) throws IOException {
        File dir = new File(c.getCacheDir(), "saf");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("cache");
        File out = new File(dir, SafTrees.safeFileName(d.name));
        ContentResolver cr = c.getContentResolver();
        try (InputStream in = cr.openInputStream(d.uri); OutputStream os = new FileOutputStream(out)) {
            if (in == null) throw new IOException("open failed");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
        }
        return out;
    }

    static void clearCache(Context c) {
        File dir = new File(c.getCacheDir(), "saf");
        File[] f = dir.listFiles();
        if (f != null) for (File x : f) //noinspection ResultOfMethodCallIgnored
            x.delete();
    }
}
