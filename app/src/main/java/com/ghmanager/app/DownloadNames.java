package com.ghmanager.app;

final class DownloadNames {
    private DownloadNames() {
    }

    /** Strips path separators and control characters so a remote name can never escape the chosen folder. */
    static String safe(String n) {
        String s = n == null ? "" : n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        while (s.startsWith(".")) s = s.substring(1);
        if (s.length() > 150) {
            int dot = s.lastIndexOf('.');
            String ext = dot > 0 && s.length() - dot <= 12 ? s.substring(dot) : "";
            s = s.substring(0, 150 - ext.length()) + ext;
        }
        return s.isEmpty() ? "download" : s;
    }
}
