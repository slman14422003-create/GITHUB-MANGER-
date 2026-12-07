package com.ghmanager.app;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Pure list logic for the folders the user granted through the system folder picker. */
final class SafTrees {
    static final int MAX = 12;

    private SafTrees() {
    }

    static List<String> add(Set<String> current, String uri) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (uri != null && !uri.isEmpty()) out.add(uri);
        if (current != null) out.addAll(current);
        List<String> list = new ArrayList<>(out);
        while (list.size() > MAX) list.remove(list.size() - 1);
        return list;
    }

    static List<String> remove(Set<String> current, String uri) {
        List<String> out = new ArrayList<>();
        if (current == null) return out;
        for (String s : current) if (!s.equals(uri)) out.add(s);
        return out;
    }

    /** Last path segment of a tree document id, e.g. "primary:Download/Work" gives "Work". */
    static String labelOf(String documentId) {
        if (documentId == null || documentId.isEmpty()) return "";
        String s = documentId;
        int colon = s.indexOf(':');
        if (colon >= 0) s = s.substring(colon + 1);
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        int slash = s.lastIndexOf('/');
        if (slash >= 0) s = s.substring(slash + 1);
        if (s.isEmpty()) {
            return colon > 0 ? documentId.substring(0, colon) : documentId;
        }
        return s;
    }

    static String safeFileName(String name) {
        if (name == null || name.isEmpty()) return "file";
        String s = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        if (s.equals(".") || s.equals("..")) return "file";
        return s;
    }
}
