package com.ghmanager.app;

import android.content.Context;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;

public final class FcmBridge {
    private FcmBridge() {
    }

    private static void init(Context c) {
        if (!FirebaseApp.getApps(c).isEmpty()) return;
        FirebaseOptions o = new FirebaseOptions.Builder()
                .setApplicationId(BuildConfig.FCM_APP_ID)
                .setApiKey(BuildConfig.FCM_API_KEY)
                .setProjectId(BuildConfig.FCM_PROJECT_ID)
                .setGcmSenderId(BuildConfig.FCM_SENDER_ID)
                .build();
        FirebaseApp.initializeApp(c, o);
    }

    public static void start(final Context c) {
        init(c);
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(t -> {
            if (t != null) PushClient.onFcmToken(c, t);
        });
    }

    public static void stop(Context c) {
        init(c);
        FirebaseMessaging.getInstance().deleteToken();
    }
}
