package com.ghmanager.app;

import android.content.Context;
import android.content.Intent;

final class DeepLinks {
    private DeepLinks() {
    }

    static boolean needsLookup(DeepLinkParser.Target t) {
        return t != null && t.kind == DeepLinkParser.RELEASE && t.number == 0;
    }

    static Intent forUrl(Context c, String url) {
        return intent(c, DeepLinkParser.parse(url));
    }

    static Intent forApiUrl(Context c, String apiUrl) {
        return intent(c, DeepLinkParser.parseApi(apiUrl));
    }

    static Intent intent(Context c, DeepLinkParser.Target t) {
        if (t == null || needsLookup(t)) return null;
        Intent i;
        switch (t.kind) {
            case DeepLinkParser.USER:
                i = new Intent(c, UserProfileActivity.class);
                i.putExtra("login", t.owner);
                break;
            case DeepLinkParser.ISSUE:
                i = repo(c, IssueDetailActivity.class, t);
                i.putExtra("number", t.number);
                break;
            case DeepLinkParser.PULL:
                i = repo(c, PullDetailActivity.class, t);
                i.putExtra("number", t.number);
                break;
            case DeepLinkParser.RUN:
                i = repo(c, RunDetailActivity.class, t);
                i.putExtra("runId", t.number);
                break;
            case DeepLinkParser.RELEASE:
                i = repo(c, ReleaseDetailActivity.class, t);
                i.putExtra("releaseId", t.number);
                break;
            case DeepLinkParser.FILE:
                i = repo(c, EditorActivity.class, t);
                i.putExtra("path", t.path);
                if (t.line > 0) i.putExtra("line", t.line);
                break;
            case DeepLinkParser.DIR:
                i = repo(c, BrowserActivity.class, t);
                break;
            default:
                i = repo(c, RepoHomeActivity.class, t);
                break;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    private static Intent repo(Context c, Class<?> cls, DeepLinkParser.Target t) {
        Intent i = new Intent(c, cls);
        i.putExtra("owner", t.owner);
        i.putExtra("repo", t.repo);
        if (!t.ref.isEmpty() && t.kind != DeepLinkParser.RELEASE) i.putExtra("branch", t.ref);
        return i;
    }
}
