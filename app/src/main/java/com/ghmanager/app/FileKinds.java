package com.ghmanager.app;

import java.util.Locale;

final class FileKinds {
    private FileKinds() {
    }

    static boolean isImage(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif")
                || n.endsWith(".webp") || n.endsWith(".bmp");
    }

    /** Soft colour per file kind so a long listing is easy to scan. */
    static int fileTint(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        String e = dot < 0 ? "" : n.substring(dot + 1);
        switch (e) {
            case "java": case "kt": case "kts": case "js": case "ts": case "py": case "c": case "cpp":
            case "h": case "go": case "rs": case "swift": case "php": case "html": case "css": case "sh":
                return R.color.info;
            case "yml": case "yaml": case "json": case "xml": case "gradle": case "toml":
            case "properties": case "pro":
                return R.color.warn;
            case "png": case "jpg": case "jpeg": case "gif": case "webp": case "svg": case "mp4":
            case "mp3": case "zip": case "apk":
                return R.color.ok;
            default:
                return R.color.text_secondary;
        }
    }
}
