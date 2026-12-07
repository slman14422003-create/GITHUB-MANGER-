package com.ghmanager.app;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared helpers for tests that read the module's resources from disk. */
final class ResourceChecks {
    private ResourceChecks() {
    }

    static File res() {
        File f = new File("src/main/res");
        if (!f.isDirectory()) f = new File("app/src/main/res");
        return f;
    }

    static File manifest() {
        File f = new File("src/main/AndroidManifest.xml");
        if (!f.isDirectory() && f.exists()) return f;
        return new File("app/src/main/AndroidManifest.xml");
    }

    static String read(File f) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
    }

    static List<File> layouts() {
        List<File> out = new ArrayList<>();
        File[] dirs = res().listFiles();
        if (dirs == null) return out;
        for (File d : dirs) {
            if (!d.getName().startsWith("layout")) continue;
            File[] fs = d.listFiles();
            if (fs != null) for (File f : fs) if (f.getName().endsWith(".xml")) out.add(f);
        }
        return out;
    }

    static List<String> elements(String xml, String tag) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("<" + tag + "\\b[^>]*>", Pattern.DOTALL).matcher(xml);
        while (m.find()) out.add(m.group());
        return out;
    }

    static String attr(String element, String name) {
        Matcher m = Pattern.compile("android:" + name + "=\"([^\"]*)\"").matcher(element);
        return m.find() ? m.group(1) : null;
    }

    static int parseColor(String hex) {
        String h = hex.substring(1);
        if (h.length() == 8) h = h.substring(2);
        return Integer.parseInt(h, 16);
    }

    static double luminance(int rgb) {
        double[] c = {(rgb >> 16 & 255) / 255.0, (rgb >> 8 & 255) / 255.0, (rgb & 255) / 255.0};
        for (int i = 0; i < 3; i++) c[i] = c[i] <= 0.03928 ? c[i] / 12.92 : Math.pow((c[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    static java.util.Map<String, String> colors(File f) throws Exception {
        java.util.Map<String, String> out = new java.util.HashMap<>();
        Matcher m = Pattern.compile("<color name=\"(\\w+)\">(#[0-9A-Fa-f]{6,8})</color>").matcher(read(f));
        while (m.find()) out.put(m.group(1), m.group(2));
        return out;
    }
}
