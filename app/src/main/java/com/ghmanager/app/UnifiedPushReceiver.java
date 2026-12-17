package com.ghmanager.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class UnifiedPushReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context c, Intent i) {
        if (i == null || i.getAction() == null) return;
        String token = i.getStringExtra("token");
        String saved = PushClient.sp(c).getString(PushClient.K_TOKEN, "");
        if (token == null || saved.isEmpty() || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), saved.getBytes(StandardCharsets.UTF_8))) return;
        if (!PushClient.on(c) || !"up".equals(PushClient.mode(c))) return;
        final Context app = c.getApplicationContext();
        switch (i.getAction()) {
            case PushClient.UP_MESSAGE: {
                byte[] bytes = i.getByteArrayExtra("bytesMessage");
                final String msg = bytes != null ? new String(bytes, StandardCharsets.UTF_8) : i.getStringExtra("message");
                if (msg == null || msg.length() > 20000) return;
                final PendingResult pr = goAsync();
                new Thread(() -> {
                    try {
                        PushHandler.handle(app, msg);
                    } finally {
                        pr.finish();
                    }
                }).start();
                break;
            }
            case PushClient.UP_ENDPOINT: {
                String ep = i.getStringExtra("endpoint");
                if (ep != null && ep.startsWith("https://") && ep.length() < 2048) PushClient.onEndpoint(app, ep);
                break;
            }
            case PushClient.UP_FAILED:
                PushClient.setState(app, "fail:distributor");
                break;
            case PushClient.UP_UNREGISTERED:
                PushClient.sp(app).edit().remove(PushClient.K_ENDPOINT).apply();
                PushClient.setState(app, "");
                break;
            default:
                break;
        }
    }
}
