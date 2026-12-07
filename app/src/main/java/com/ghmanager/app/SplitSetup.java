package com.ghmanager.app;

import android.content.Context;

import androidx.window.embedding.RuleController;

/** Registers the list and detail split rules; on small windows the rules simply do not apply. */
final class SplitSetup {
    private SplitSetup() {
    }

    static void init(Context c) {
        try {
            RuleController rc = RuleController.getInstance(c);
            rc.setRules(RuleController.parseRules(c, R.xml.split_rules));
        } catch (Throwable ignored) {
            // embedding is an enhancement; the single pane flow keeps working without it
        }
    }
}
