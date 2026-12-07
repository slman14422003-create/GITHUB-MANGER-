package com.ghmanager.app;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class FcmService extends FirebaseMessagingService {
    @Override
    public void onNewToken(String token) {
        PushClient.onFcmToken(getApplicationContext(), token);
    }

    @Override
    public void onMessageReceived(RemoteMessage m) {
        String p = m.getData().get("p");
        if (p != null && p.length() < 20000 && PushClient.on(this) && "fcm".equals(PushClient.mode(this))) PushHandler.handle(getApplicationContext(), p);
    }
}
