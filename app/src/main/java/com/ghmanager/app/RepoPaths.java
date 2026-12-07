package com.ghmanager.app;

final class RepoPaths {
    private RepoPaths() {
    }

    static String normalize(String p) {
        String s = p.trim().replace('\\', '/');
        while (s.startsWith("/")) s = s.substring(1);
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
