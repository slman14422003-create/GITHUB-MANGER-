package com.ghmanager.app;

import android.app.Application;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

final class Net {
    private Net() {
    }

    private static volatile boolean online = true;
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static boolean online() {
        return online;
    }

    static void listen(Runnable r) {
        if (r != null && !LISTENERS.contains(r)) LISTENERS.add(r);
    }

    static void unlisten(Runnable r) {
        LISTENERS.remove(r);
    }

    private static boolean check(ConnectivityManager cm) {
        try {
            Network n = cm.getActiveNetwork();
            NetworkCapabilities c = n == null ? null : cm.getNetworkCapabilities(n);
            return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return true;
        }
    }

    private static void set(final Context app, boolean now) {
        if (online == now) return;
        online = now;
        MAIN.post(() -> {
            for (Runnable r : LISTENERS) {
                try {
                    r.run();
                } catch (Exception ignored) {
                }
            }
        });
        if (now) SyncQueueJob.schedule(app);
    }

    static void init(final Application app) {
        try {
            final ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            online = check(cm);
            cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network n) {
                    set(app, true);
                }

                @Override
                public void onLost(Network n) {
                    set(app, check(cm));
                }

                @Override
                public void onCapabilitiesChanged(Network n, NetworkCapabilities c) {
                    set(app, c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET));
                }
            });
        } catch (Exception ignored) {
        }
    }
}
