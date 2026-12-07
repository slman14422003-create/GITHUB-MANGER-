package com.ghmanager.app;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class DeepLinkParser {
    private DeepLinkParser() {
    }

    static final int REPO = 1;
    static final int FILE = 2;
    static final int DIR = 3;
    static final int ISSUE = 4;
    static final int PULL = 5;
    static final int RUN = 6;
    static final int RELEASE = 7;
    static final int USER = 8;

    static final class Target {
        final int kind;
        final String owner;
        final String repo;
        final String ref;
        final String path;
        final long number;
        final int line;

        Target(int kind, String owner, String repo, String ref, String path, long number, int line) {
            this.kind = kind;
            this.owner = owner == null ? "" : owner;
            this.repo = repo == null ? "" : repo;
            this.ref = ref == null ? "" : ref;
            this.path = path == null ? "" : path;
            this.number = number;
            this.line = line;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Target)) return false;
            Target t = (Target) o;
            return kind == t.kind && owner.equals(t.owner) && repo.equals(t.repo) && ref.equals(t.ref)
                    && path.equals(t.path) && number == t.number && line == t.line;
        }

        @Override
        public int hashCode() {
            return (kind + "|" + owner + "|" + repo + "|" + ref + "|" + path + "|" + number + "|" + line).hashCode();
        }

        @Override
        public String toString() {
            return kind + ":" + owner + "/" + repo + "@" + ref + ":" + path + "#" + number + "L" + line;
        }
    }

    private static final Pattern LOGIN = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$");
    private static final Pattern REPO_NAME = Pattern.compile("^[A-Za-z0-9._-]{1,100}$");
    private static final Pattern LINE = Pattern.compile("^L(\\d{1,7})(?:-L\\d{1,7})?$");
    private static final Set<String> RESERVED = new HashSet<>(Arrays.asList(
            "about", "account", "apps", "codespaces", "collections", "contact", "dashboard", "enterprise", "events",
            "explore", "features", "gist", "issues", "login", "logout", "marketplace", "new", "notifications",
            "orgs", "organizations", "pricing", "pulls", "search", "security", "settings", "signup", "sponsors",
            "topics", "trending", "users", "sessions", "site", "readme", "customer-stories", "team", "mobile"));

    static boolean isHost(String h) {
        String x = h == null ? "" : h.toLowerCase(Locale.ROOT);
        return x.equals("github.com") || x.equals("www.github.com");
    }

    static Target parse(String url) {
        if (url == null) return null;
        String s = url.trim();
        if (!s.regionMatches(true, 0, "https://", 0, 8)) return null;
        s = s.substring(8);
        int hash = s.indexOf('#');
        String frag = "";
        if (hash >= 0) {
            frag = s.substring(hash + 1);
            s = s.substring(0, hash);
        }
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int slash = s.indexOf('/');
        String host = slash < 0 ? s : s.substring(0, slash);
        if (host.contains("@") || host.contains(":") || !isHost(host)) return null;
        String path = slash < 0 ? "" : s.substring(slash);
        List<String> seg = new ArrayList<>();
        for (String p : path.split("/")) {
            if (p.isEmpty()) continue;
            String d = decode(p);
            if (d == null || d.equals(".") || d.equals("..") || d.indexOf('/') >= 0) return null;
            seg.add(d);
        }
        if (seg.isEmpty()) return null;
        int line = 0;
        java.util.regex.Matcher lm = LINE.matcher(frag);
        if (lm.matches()) line = Integer.parseInt(lm.group(1));
        String first = seg.get(0);
        if (seg.size() == 2 && (first.equals("orgs") || first.equals("users")) && LOGIN.matcher(seg.get(1)).matches()) {
            return new Target(USER, seg.get(1), "", "", "", 0, 0);
        }
        if (RESERVED.contains(first.toLowerCase(Locale.ROOT)) || !LOGIN.matcher(first).matches()) return null;
        if (seg.size() == 1) return new Target(USER, first, "", "", "", 0, 0);
        String repo = seg.get(1);
        if (repo.endsWith(".git")) repo = repo.substring(0, repo.length() - 4);
        if (!REPO_NAME.matcher(repo).matches() || repo.equals(".") || repo.equals("..")) return null;
        if (seg.size() == 2) return new Target(REPO, first, repo, "", "", 0, 0);
        String kind = seg.get(2);
        switch (kind) {
            case "issues":
                if (seg.size() >= 4) {
                    long n = num(seg.get(3));
                    if (n > 0) return new Target(ISSUE, first, repo, "", "", n, 0);
                }
                return new Target(REPO, first, repo, "", "", 0, 0);
            case "pull":
                if (seg.size() >= 4) {
                    long n = num(seg.get(3));
                    if (n > 0) return new Target(PULL, first, repo, "", "", n, 0);
                }
                return new Target(REPO, first, repo, "", "", 0, 0);
            case "actions":
                if (seg.size() >= 5 && seg.get(3).equals("runs")) {
                    long n = num(seg.get(4));
                    if (n > 0) return new Target(RUN, first, repo, "", "", n, 0);
                }
                return new Target(REPO, first, repo, "", "", 0, 0);
            case "releases":
                if (seg.size() >= 5 && seg.get(3).equals("tag")) {
                    StringBuilder tag = new StringBuilder(seg.get(4));
                    for (int i = 5; i < seg.size(); i++) tag.append('/').append(seg.get(i));
                    return new Target(RELEASE, first, repo, tag.toString(), "", 0, 0);
                }
                return new Target(REPO, first, repo, "", "", 0, 0);
            case "blob":
            case "tree":
                if (seg.size() >= 4) {
                    String ref = seg.get(3);
                    StringBuilder p = new StringBuilder();
                    for (int i = 4; i < seg.size(); i++) {
                        if (p.length() > 0) p.append('/');
                        p.append(seg.get(i));
                    }
                    boolean file = kind.equals("blob") && p.length() > 0;
                    return new Target(file ? FILE : DIR, first, repo, ref, p.toString(), 0, file ? line : 0);
                }
                return new Target(REPO, first, repo, "", "", 0, 0);
            default:
                return new Target(REPO, first, repo, "", "", 0, 0);
        }
    }

    private static long num(String s) {
        if (s.isEmpty() || s.length() > 12) return 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) < '0' || s.charAt(i) > '9') return 0;
        return Long.parseLong(s);
    }

    private static String decode(String p) {
        if (p.indexOf('%') < 0) return p;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c == '%') {
                if (i + 2 >= p.length()) return null;
                int h = Character.digit(p.charAt(i + 1), 16);
                int l = Character.digit(p.charAt(i + 2), 16);
                if (h < 0 || l < 0) return null;
                out.write(h * 16 + l);
                i += 2;
            } else {
                byte[] b = String.valueOf(c).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                out.write(b, 0, b.length);
            }
        }
        try {
            return java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            return null;
        }
    }

    static Target parseApi(String url) {
        if (url == null) return null;
        String s = url.trim();
        if (!s.regionMatches(true, 0, "https://api.github.com/repos/", 0, 29)) return null;
        s = s.substring(29);
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        String[] p = s.split("/");
        if (p.length < 2 || !LOGIN.matcher(p[0]).matches() || !REPO_NAME.matcher(p[1]).matches()) return null;
        if (p.length < 4) return new Target(REPO, p[0], p[1], "", "", 0, 0);
        long n = num(p[3]);
        switch (p[2]) {
            case "issues":
                return n > 0 ? new Target(ISSUE, p[0], p[1], "", "", n, 0) : new Target(REPO, p[0], p[1], "", "", 0, 0);
            case "pulls":
                return n > 0 ? new Target(PULL, p[0], p[1], "", "", n, 0) : new Target(REPO, p[0], p[1], "", "", 0, 0);
            case "releases":
                return n > 0 ? new Target(RELEASE, p[0], p[1], "", "", n, 0) : new Target(REPO, p[0], p[1], "", "", 0, 0);
            default:
                return new Target(REPO, p[0], p[1], "", "", 0, 0);
        }
    }
}
