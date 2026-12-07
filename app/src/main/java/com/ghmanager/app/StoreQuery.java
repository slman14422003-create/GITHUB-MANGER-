package com.ghmanager.app;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class StoreQuery {
    private StoreQuery() {
    }

    static final Pattern URL_REPO = Pattern.compile(
            "^(?:https?://)?(?:www\\.)?github\\.com/([A-Za-z0-9-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?(?:[/?#].*)?$",
            Pattern.CASE_INSENSITIVE);
    static final Pattern URL_OWNER = Pattern.compile(
            "^(?:https?://)?(?:www\\.)?github\\.com/([A-Za-z0-9-]+)/?(?:[?#].*)?$", Pattern.CASE_INSENSITIVE);
    static final Pattern SLUG = Pattern.compile("^([A-Za-z0-9-]+)/([A-Za-z0-9_.-]+)$");


    static String[] parseTarget(String text) {
        Matcher m = URL_REPO.matcher(text);
        if (m.matches()) return new String[]{m.group(1), m.group(2)};
        m = SLUG.matcher(text);
        if (m.matches()) return new String[]{m.group(1), m.group(2)};
        return null;
    }

    static String parseOwner(String text) {
        Matcher m = URL_OWNER.matcher(text);
        return m.matches() ? m.group(1) : null;
    }

    static String dayStr(int daysAgo) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(System.currentTimeMillis() - daysAgo * 86400000L));
    }
}
