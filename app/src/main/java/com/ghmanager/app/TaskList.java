package com.ghmanager.app;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TaskList {
    private TaskList() {
    }

    private static final Pattern ITEM = Pattern.compile("^(\\s*(?:[-*+]|\\d+[.)])\\s+\\[)([ xX])(\\]\\s+)(.*)$");

    public static final class Item {
        public final int index;
        public final boolean checked;
        public final String text;
        public final int line;

        Item(int index, boolean checked, String text, int line) {
            this.index = index;
            this.checked = checked;
            this.text = text;
            this.line = line;
        }
    }

    public static List<Item> parse(String body) {
        List<Item> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String[] lines = body.split("\n", -1);
        boolean fence = false;
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i];
            String tr = l.trim();
            if (tr.startsWith("```") || tr.startsWith("~~~")) {
                fence = !fence;
                continue;
            }
            if (fence) continue;
            Matcher m = ITEM.matcher(l.endsWith("\r") ? l.substring(0, l.length() - 1) : l);
            if (m.matches()) out.add(new Item(out.size(), !" ".equals(m.group(2)), m.group(4), i));
        }
        return out;
    }

    public static String toggle(String body, int index, boolean checked) {
        List<Item> items = parse(body);
        if (index < 0 || index >= items.size()) return body;
        String[] lines = body.split("\n", -1);
        Item it = items.get(index);
        String l = lines[it.line];
        boolean cr = l.endsWith("\r");
        Matcher m = ITEM.matcher(cr ? l.substring(0, l.length() - 1) : l);
        if (!m.matches()) return body;
        lines[it.line] = m.group(1) + (checked ? "x" : " ") + m.group(3) + m.group(4) + (cr ? "\r" : "");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines[i]);
        }
        return sb.toString();
    }

    public static int[] progress(String body) {
        List<Item> items = parse(body);
        int done = 0;
        for (Item i : items) if (i.checked) done++;
        return new int[]{done, items.size()};
    }
}
