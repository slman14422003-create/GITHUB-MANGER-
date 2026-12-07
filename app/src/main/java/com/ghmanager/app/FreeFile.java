package com.ghmanager.app;

import java.io.File;

/** name, name (1).ext, name (2).ext ... so an existing file is never overwritten; the name is reserved at once. */
final class FreeFile {
    private FreeFile() {
    }

    static File reserve(File dir, String name) {
        try {
            if (!dir.exists()) dir.mkdirs();
        } catch (Exception ignored) {
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 0; i < 1000; i++) {
            File f = new File(dir, i == 0 ? name : base + " (" + i + ")" + ext);
            try {
                if (f.createNewFile()) return f;
            } catch (Exception e) {
                return f;
            }
        }
        return new File(dir, base + "-" + System.currentTimeMillis() + ext);
    }
}
