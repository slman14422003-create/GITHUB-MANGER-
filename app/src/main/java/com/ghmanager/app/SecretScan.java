package com.ghmanager.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SecretScan {
    private SecretScan() {
    }

    public static final class Finding {
        public final String kind;
        public final int line;
        public final String preview;
        public final String file;

        Finding(String kind, int line, String preview, String file) {
            this.kind = kind;
            this.line = line;
            this.preview = preview;
            this.file = file;
        }
    }

    private static final class Rule {
        final String kind;
        final Pattern p;
        final boolean generic;

        Rule(String kind, String re, boolean generic) {
            this.kind = kind;
            this.p = Pattern.compile(re);
            this.generic = generic;
        }
    }

    private static final Rule[] RULES = {
            new Rule("GitHub token", "\\bgh[pousr]_[A-Za-z0-9]{30,}", false),
            new Rule("GitHub fine-grained token", "\\bgithub_pat_[A-Za-z0-9_]{40,}", false),
            new Rule("Private key", "-----BEGIN (?:RSA |EC |DSA |OPENSSH |PGP |ENCRYPTED )?PRIVATE KEY(?: BLOCK)?-----", false),
            new Rule("AWS access key", "\\b(?:AKIA|ASIA)[0-9A-Z]{16}\\b", false),
            new Rule("Google API key", "\\bAIza[0-9A-Za-z_\\-]{35}", false),
            new Rule("Slack token", "\\bxox[abprs]-[A-Za-z0-9-]{10,}", false),
            new Rule("Slack webhook", "https://hooks\\.slack\\.com/services/T[A-Za-z0-9]+/B[A-Za-z0-9]+/[A-Za-z0-9]+", false),
            new Rule("Stripe live key", "\\b[sr]k_live_[0-9a-zA-Z]{24,}", false),
            new Rule("npm token", "\\bnpm_[A-Za-z0-9]{36}\\b", false),
            new Rule("Anthropic key", "\\bsk-ant-[A-Za-z0-9_\\-]{30,}", false),
            new Rule("OpenAI key", "\\bsk-(?:proj-)?[A-Za-z0-9_\\-]{32,}", false),
            new Rule("JWT", "\\beyJ[A-Za-z0-9_-]{10,}\\.eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}", false),
            new Rule("Credentials in URL", "\\b[a-z][a-z0-9+.-]*://[^\\s:/@\"']{1,64}:[^\\s:/@\"']{4,}@[^\\s/\"']+", true),
            new Rule("Hardcoded credential",
                    "(?i)\\b(?:password|passwd|pwd|secret|api[_-]?key|access[_-]?token|auth[_-]?token|client[_-]?secret)\\b"
                            + "[\"']?\\s*[:=]\\s*[\"']([^\"'\\s]{8,})[\"']", true)
    };

    private static final String[] PLACEHOLDERS = {"example", "your", "xxxx", "changeme", "change_me", "placeholder",
            "<", "${", "{{", "dummy", "sample", "redacted", "****", "todo", "fake", "test"};

    private static final String[] SENSITIVE_EXACT = {"id_rsa", "id_dsa", "id_ecdsa", "id_ed25519", "credentials.json",
            "secrets.json", ".htpasswd", "keystore.properties", "service-account.json"};

    private static final String[] SENSITIVE_EXT = {".pem", ".p12", ".pfx", ".keystore", ".jks", ".ppk"};

    private static final int MAX_FINDINGS = 25;
    private static final int MAX_CHARS = 1_500_000;

    static boolean placeholder(String v) {
        String l = v.toLowerCase(Locale.ROOT);
        for (String p : PLACEHOLDERS) if (l.contains(p)) return true;
        return false;
    }

    static String mask(String s) {
        String t = s.trim();
        if (t.length() <= 8) return t.substring(0, Math.min(2, t.length())) + "\u2026";
        return t.substring(0, 4) + "\u2026" + t.substring(t.length() - 2);
    }

    public static boolean sensitiveName(String path) {
        if (path == null) return false;
        String n = path.toLowerCase(Locale.ROOT);
        int slash = n.lastIndexOf('/');
        if (slash >= 0) n = n.substring(slash + 1);
        if (n.endsWith(".pub") || n.endsWith(".example") || n.endsWith(".sample") || n.endsWith(".template")) return false;
        if (n.equals(".env") || n.startsWith(".env.")) return true;
        for (String s : SENSITIVE_EXACT) if (n.equals(s)) return true;
        for (String s : SENSITIVE_EXT) if (n.endsWith(s)) return true;
        return false;
    }

    public static Finding nameFinding(String path) {
        return sensitiveName(path) ? new Finding("Sensitive file", 0, path, path) : null;
    }

    public static List<Finding> scan(String file, String text) {
        List<Finding> out = new ArrayList<>();
        Finding nf = nameFinding(file);
        if (nf != null) out.add(nf);
        if (text == null || text.isEmpty()) return out;
        String t = text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text;
        String[] lines = t.split("\n", -1);
        for (int i = 0; i < lines.length && out.size() < MAX_FINDINGS; i++) {
            String ln = lines[i];
            if (ln.length() > 4000) ln = ln.substring(0, 4000);
            for (Rule r : RULES) {
                Matcher m = r.p.matcher(ln);
                if (!m.find()) continue;
                String hit = r.generic && m.groupCount() >= 1 && m.group(1) != null ? m.group(1) : m.group();
                if (r.generic && placeholder(hit)) continue;
                out.add(new Finding(r.kind, i + 1, mask(hit), file));
                break;
            }
        }
        return out;
    }

    public static List<Finding> scan(String text) {
        return scan(null, text);
    }

    public static String summary(List<Finding> fs, int max) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Finding f : fs) {
            if (n++ >= max) {
                sb.append("\n\u2026 +").append(fs.size() - max);
                break;
            }
            if (sb.length() > 0) sb.append('\n');
            if (f.file != null && !f.file.isEmpty()) {
                String nm = f.file.substring(f.file.lastIndexOf('/') + 1);
                sb.append(nm);
                if (f.line > 0) sb.append(':').append(f.line);
                sb.append(" \u2014 ");
            } else if (f.line > 0) {
                sb.append(f.line).append(" \u2014 ");
            }
            sb.append(f.kind);
            if (f.line > 0) sb.append(" (").append(f.preview).append(')');
        }
        return sb.toString();
    }
}
