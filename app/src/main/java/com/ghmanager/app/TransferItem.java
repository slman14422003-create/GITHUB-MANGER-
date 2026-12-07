package com.ghmanager.app;

final class TransferItem {
    final String path;
    final String rel;
    final long size;
    final String sha;

    TransferItem(String path, String rel, long size, String sha) {
        this.path = path;
        this.rel = rel;
        this.size = size;
        this.sha = sha == null ? "" : sha;
    }
}
