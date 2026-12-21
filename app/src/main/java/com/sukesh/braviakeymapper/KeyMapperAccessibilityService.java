package com.sukesh.braviakeymapper;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

public class KeyMapperAccessibilityService extends AccessibilityService {
    private static final String TAG = "BraviaKeyMapperSvc";
    private static volatile KeyMapperAccessibilityService instance = null;

    private final GestureEngine gestureEngine = new GestureEngine();
    private LocalAdbMonitor adbMonitor;

    private volatile long lastAdbMappedAtMs = 0L;

    public static KeyMapperAccessibilityService getInstance() {
        return instance;
    }

    public static boolean isServiceEnabled(Context ctx) {
        String expected = ctx.getPackageName() + "/" + KeyMapperAccessibilityService.class.getName();
        try {
            int enabled = Settings.Secure.getInt(ctx.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0);
            if (enabled != 1) return false;
            String list = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(list)) return false;
            for (String s : list.split(":")) {
                if (expected.equals(s)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    public String getAdbStatus() {
        return adbMonitor != null ? adbMonitor.getStatusText() : "Off";
    }

    public void injectVirtualKey(int keyCode, boolean down) {
        if (adbMonitor != null) {
            adbMonitor.injectKey(keyCode, down);
        }
    }

    public void tapVirtualKey(int keyCode) {
        if (adbMonitor != null) {
            adbMonitor.tapVirtualKey(keyCode);
        }
    }

    public void syncAdbMonitorState() {
        if (MappingStore.isAdbFallbackEnabled(this)) {
            if (adbMonitor == null) {
                adbMonitor = new LocalAdbMonitor(this, this::onAdbRawKeyEvent);
            }
            adbMonitor.start();
        } else if (adbMonitor != null) {
            adbMonitor.stop();
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        syncAdbMonitorState();
        Log.i(TAG, "BraviaKeyMapperAccessibilityService connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        if (adbMonitor != null) adbMonitor.stop();
        instance = null;
        super.onDestroy();
    }

    private void onAdbRawKeyEvent(int scanCode, String hidHex, String keyName, boolean down) {
        CaptureBus.notifyKey(0, scanCode, hidHex, keyName, "ADB getevent", down);
        if (CaptureBus.isCaptureOnlyMode()) return;

        ButtonMapping custom = MappingStore.findByScanCode(this, scanCode);
        if (custom != null) {
            lastAdbMappedAtMs = android.os.SystemClock.uptimeMillis();
            if (down) gestureEngine.onKeyDown(this, this, custom);
            else gestureEngine.onKeyUp(this, this, custom);
            return;
        }

        // Relay unmapped remote button directly as real kernel uinput DOWN/UP so external apps (e.g. HA QuickBars) detect 1x, 2x, and Hold natively
        ButtonMapping relay = MappingStore.findForRelay(this, scanCode);
        if (relay != null && relay.virtualKeyCode > 0) {
            lastAdbMappedAtMs = android.os.SystemClock.uptimeMillis();
            Log.i(TAG, "relay scan=" + scanCode + " -> " + MappingStore.virtualKeyName(relay.virtualKeyCode) + " " + (down ? "DOWN" : "UP"));
            injectVirtualKey(relay.virtualKeyCode, down);
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int action = event.getAction();
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) {
            return false;
        }
        int keyCode = event.getKeyCode();
        int scanCode = event.getScanCode();
        boolean down = action == KeyEvent.ACTION_DOWN;

        if (event.getRepeatCount() == 0) {
            String name = KeyEvent.keyCodeToString(keyCode);
            Log.i(TAG, "onKeyEvent action=" + (down ? "DOWN" : "UP") + " keyCode=" + keyCode + " (" + name + ") scanCode=" + scanCode);
            CaptureBus.notifyKey(keyCode, scanCode, "", name, "Accessibility", down);
        }

        if (CaptureBus.isCaptureOnlyMode()) {
            return !isNavigationKey(keyCode);
        }

        // Never intercept our own uinput virtual keys; pass straight through to HA QuickBars / other apps
        if (MappingStore.isReservedVirtualKey(keyCode) && MappingStore.toLinuxEvKeyCode(keyCode) == scanCode) {
            return false;
        }
        if (scanCode == 0 && MappingStore.isReservedVirtualKey(keyCode)) {
            ButtonMapping explicitKeyMatch = MappingStore.findMatch(this, keyCode, 0);
            if (explicitKeyMatch == null) {
                return false;
            }
        }

        // Direct Accessibility match
        ButtonMapping match = MappingStore.findMatch(this, keyCode, scanCode);
        if (match != null) {
            if (event.getRepeatCount() == 0) {
                if (down) gestureEngine.onKeyDown(this, this, match);
                else gestureEngine.onKeyUp(this, this, match);
            }
            return true;
        }

        // Suppress any managed raw Sony vendor scanCode immediately (eliminates timing race with getevent
        // for keys like KEYCODE_VIDEO_APP_8 / scanCode=496 that are not KEYCODE_UNKNOWN).
        if (MappingStore.isAdbFallbackEnabled(this)
                && (keyCode == KeyEvent.KEYCODE_UNKNOWN || MappingStore.findAnyByScanCode(this, scanCode) != null)) {
            return true;
        }
        if (MappingStore.isAdbFallbackEnabled(this)
                && !isNavigationKey(keyCode)
                && (android.os.SystemClock.uptimeMillis() - lastAdbMappedAtMs) < 400L) {
            return true;
        }

        return false;
    }

    private static boolean isNavigationKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_HOME:
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
            case KeyEvent.KEYCODE_POWER:
                return true;
            default:
                return false;
        }
    }
}
