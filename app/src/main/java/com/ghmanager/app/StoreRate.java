package com.ghmanager.app;

final class StoreRate {
    private StoreRate() {
    }

    static final long RATE_DEFAULT_MS = 60000L;

    static boolean isRate(Exception e) {
        if (!(e instanceof GitHubApi.ApiException)) return false;
        int c = ((GitHubApi.ApiException) e).code;
        return c == 403 || c == 429;
    }

    static long rateWait(Exception e) {
        long w = ((GitHubApi.ApiException) e).waitMs;
        return w > 0 ? w : RATE_DEFAULT_MS;
    }
}
