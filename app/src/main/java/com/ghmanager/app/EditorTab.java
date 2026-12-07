package com.ghmanager.app;

import android.graphics.Bitmap;

final class EditorTab {
    String path;
    boolean isNew;
    String sha;
    boolean dirty;
    boolean editable = true;
    boolean loaded;
    int lockMsg;
    String text = "";
    int sel;
    int scroll;
    int gen;
    String base = "";
    boolean isImage;
    Bitmap bitmap;
    long imageBytes;
    boolean previewMd;
    CodeEditText.History history = new CodeEditText.History();

    String name() {
        return path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path;
    }
}
