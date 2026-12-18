package com.sukesh.braviakeymapper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Ensures Bravia Button Mapper initializes cleanly on system reboot.
 * Android automatically rebinds enabled AccessibilityServices; this receiver
 * logs boot readiness and ensures optional ADB monitor state initializes.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) {
            Log.i("BraviaBoot", "System boot completed (" + action + "), accessibilityEnabled="
                    + KeyMapperAccessibilityService.isServiceEnabled(context));
            KeyMapperAccessibilityService svc = KeyMapperAccessibilityService.getInstance();
            if (svc != null) {
                svc.syncAdbMonitorState();
            }
        }
    }
}
