package com.sukesh.braviakeymapper;

import android.os.Handler;
import android.os.Looper;

public class CaptureBus {
    public interface Listener {
        void onKeyObserved(int keyCode, int scanCode, String hidHex, String keyName, String source, boolean down);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile Listener listener = null;
    private static volatile boolean captureOnlyMode = false;

    public static void setListener(Listener l, boolean captureOnly) {
        listener = l;
        captureOnlyMode = captureOnly;
    }

    public static boolean isCaptureOnlyMode() {
        return listener != null && captureOnlyMode;
    }

    public static void notifyKey(int keyCode, int scanCode, String hidHex, String keyName, String source, boolean down) {
        Listener l = listener;
        if (l != null) {
            MAIN.post(() -> {
                Listener current = listener;
                if (current != null) {
                    current.onKeyObserved(keyCode, scanCode, hidHex, keyName, source, down);
                }
            });
        }
    }
}
