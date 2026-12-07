package com.ghmanager.app;

import java.util.ArrayList;
import java.util.List;

public final class IssueTemplates {
    private IssueTemplates() {
    }

    public static final class Template {
        public String file = "";
        public String name = "";
        public String about = "";
        public String title = "";
        public String body = "";
        public boolean form;
        public final List<String> labels = new ArrayList<>();
        public final List<String> assignees = new ArrayList<>();
    }

    static String unquote(String v) {
        String t = v.trim();
        if (t.length() >= 2 && ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'")))) {
            return t.substring(1, t.length() - 1);
        }
        return t;
    }

    public static List<String> parseList(String v) {
        List<String> out = new ArrayList<>();
        if (v == null) return out;
        String t = v.trim();
        if (t.startsWith("[") && t.endsWith("]")) t = t.substring(1, t.length() - 1);
        for (String p : t.split(",")) {
            String x = unquote(p);
            if (!x.isEmpty()) out.add(x);
        }
        return out;
    }

    private static void apply(Template t, String key, String value) {
        switch (key) {
            case "name":
                t.name = unquote(value);
                break;
            case "about":
            case "description":
                if (t.about.isEmpty()) t.about = unquote(value);
                break;
            case "title":
                t.title = unquote(value);
                break;
            case "labels":
                t.labels.addAll(parseList(value));
                break;
            case "assignees":
                t.assignees.addAll(parseList(value));
                break;
            default:
                break;
        }
    }

    public static Template fromMarkdown(String file, String text) {
        Template t = new Template();
        t.file = file;
        String s = text == null ? "" : text.replace("\r\n", "\n");
        if (s.startsWith("---\n")) {
            int end = s.indexOf("\n---", 4);
            if (end > 0) {
                String head = s.substring(4, end);
                int after = s.indexOf('\n', end + 1);
                t.body = after < 0 ? "" : s.substring(after + 1);
                String listKey = null;
                for (String ln : head.split("\n")) {
                    String l = ln.trim();
                    if (l.startsWith("- ") && listKey != null) {
                        apply(t, listKey, l.substring(2));
                        continue;
                    }
                    int c = l.indexOf(':');
                    if (c <= 0) continue;
                    String k = l.substring(0, c).trim();
                    String v = l.substring(c + 1).trim();
                    listKey = v.isEmpty() ? k : null;
                    if (!v.isEmpty()) apply(t, k, v);
                }
            } else {
                t.body = s;
            }
        } else {
            t.body = s;
        }
        if (t.name.isEmpty()) t.name = file;
        return t;
    }

    public static Template fromForm(String file, String text) {
        Template t = new Template();
        t.file = file;
        t.form = true;
        String s = text == null ? "" : text.replace("\r\n", "\n");
        String[] lines = s.split("\n");
        boolean inBody = false;
        String listKey = null;
        String type = "";
        String label = "";
        String value = "";
        List<String> options = new ArrayList<>();
        boolean inOptions = false;
        StringBuilder body = new StringBuilder();
        for (String raw : lines) {
            String l = raw.trim();
            if (l.startsWith("#") || l.isEmpty()) continue;
            boolean top = !raw.startsWith(" ") && !raw.startsWith("\t") && !raw.startsWith("-");
            if (top) {
                int c = l.indexOf(':');
                if (c <= 0) continue;
                String k = l.substring(0, c).trim();
                String v = l.substring(c + 1).trim();
                if (inBody) {
                    flush(body, type, label, value, options);
                    type = "";
                    label = "";
                    value = "";
                    options.clear();
                }
                inBody = k.equals("body");
                listKey = v.isEmpty() ? k : null;
                if (!v.isEmpty() && !inBody) apply(t, k, v);
                continue;
            }
            if (!inBody) {
                if (l.startsWith("- ") && listKey != null) apply(t, listKey, l.substring(2));
                continue;
            }
            if (l.startsWith("- type:")) {
                flush(body, type, label, value, options);
                type = unquote(l.substring(7));
                label = "";
                value = "";
                options.clear();
                inOptions = false;
                continue;
            }
            if (l.startsWith("label:")) {
                label = unquote(l.substring(6));
                inOptions = false;
            } else if (l.startsWith("value:") || l.startsWith("placeholder:")) {
                String v = unquote(l.substring(l.indexOf(':') + 1));
                if (!v.equals("|") && !v.equals(">") && value.isEmpty()) value = v;
                inOptions = false;
            } else if (l.startsWith("options:")) {
                inOptions = true;
            } else if (inOptions && l.startsWith("- ")) {
                String o = l.substring(2).trim();
                if (o.startsWith("label:")) o = o.substring(6);
                options.add(unquote(o));
            }
        }
        flush(body, type, label, value, options);
        t.body = body.toString().trim();
        if (t.name.isEmpty()) t.name = file;
        return t;
    }

    private static void flush(StringBuilder body, String type, String label, String value, List<String> options) {
        if (type.isEmpty() || type.equals("markdown") || label.isEmpty()) return;
        body.append("### ").append(label).append("\n\n");
        if (type.equals("checkboxes")) {
            for (String o : options) body.append("- [ ] ").append(o).append('\n');
        } else if (type.equals("dropdown")) {
            body.append(options.isEmpty() ? "" : options.get(0)).append('\n');
        } else if (!value.isEmpty() && type.equals("textarea")) {
            body.append(value).append('\n');
        }
        body.append('\n');
    }
}
