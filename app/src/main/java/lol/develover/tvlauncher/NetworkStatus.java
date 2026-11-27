package lol.develover.tvlauncher;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Reports whether the TV is on Ethernet, WiFi or offline, live, on the main thread. */
final class NetworkStatus {

    enum Kind { ETHERNET, WIFI, NONE }

    interface Listener {
        void onNetworkChanged(Kind kind);
    }

    private final ConnectivityManager connectivity;
    private final Handler mainHandler;
    private final Listener listener;
    private boolean registered;

    private final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onCapabilitiesChanged(@NonNull Network network, @NonNull NetworkCapabilities caps) {
            listener.onNetworkChanged(kindOf(caps));
        }

        @Override
        public void onLost(@NonNull Network network) {
            listener.onNetworkChanged(Kind.NONE);
        }
    };

    NetworkStatus(Context context, Handler mainHandler, Listener listener) {
        this.connectivity = context.getSystemService(ConnectivityManager.class);
        this.mainHandler = mainHandler;
        this.listener = listener;
    }

    void start() {
        if (registered || connectivity == null) {
            return;
        }
        listener.onNetworkChanged(kindOf(connectivity.getNetworkCapabilities(connectivity.getActiveNetwork())));
        connectivity.registerDefaultNetworkCallback(callback, mainHandler);
        registered = true;
    }

    void stop() {
        if (registered) {
            connectivity.unregisterNetworkCallback(callback);
            registered = false;
        }
    }

    private static Kind kindOf(@Nullable NetworkCapabilities caps) {
        if (caps == null) {
            return Kind.NONE;
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            return Kind.ETHERNET;
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return Kind.WIFI;
        }
        return Kind.NONE;
    }
}
