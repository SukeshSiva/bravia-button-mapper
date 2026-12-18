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

    // Tracks recent raw scanCode key presses observed by LocalAdbMonitor so Accessibility
    // can suppress colliding keyCode=0 / shared vendor dispatches without blocking unrelated keys.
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
        // Key handling happens strictly in onKeyEvent.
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

        ButtonMapping m = MappingStore.findByScanCode(this, scanCode);
        if (m != null) {
            lastAdbMappedAtMs = android.os.SystemClock.uptimeMillis();
            if (down) gestureEngine.onKeyDown(this, this, m);
            else gestureEngine.onKeyUp(this, this, m);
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
            Log.d(TAG, "onKeyEvent action=" + (down ? "DOWN" : "UP") + " keyCode=" + keyCode + " (" + name + ") scanCode=" + scanCode);
            CaptureBus.notifyKey(keyCode, scanCode, "", name, "Accessibility", down);
        }

        // While the user is inside "+ Learn / Capture Any Button", let the UI capture it cleanly
        if (CaptureBus.isCaptureOnlyMode()) {
            // Do not block DPAD/Back/Home navigation while in app
            return !isNavigationKey(keyCode);
        }

        // Direct Accessibility match (prefers scanCode when Android preserves it)
        ButtonMapping match = MappingStore.findMatch(this, keyCode, scanCode);
        if (match != null) {
            if (event.getRepeatCount() == 0) {
                if (down) gestureEngine.onKeyDown(this, this, match);
                else gestureEngine.onKeyUp(this, this, match);
            }
            return true;
        }

        // If ADB getevent handled a colliding vendor key within the last 400ms, consume its fallback dispatch
        if (MappingStore.isAdbFallbackEnabled(this)
                && (keyCode == KeyEvent.KEYCODE_UNKNOWN || !isNavigationKey(keyCode))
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
