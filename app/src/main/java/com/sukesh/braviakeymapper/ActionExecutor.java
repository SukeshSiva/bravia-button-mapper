package com.sukesh.braviakeymapper;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ActionExecutor {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newCachedThreadPool();

    public static void execute(AccessibilityService service, Context ctx, ActionSpec spec) {
        if (spec == null || spec.isDefault() || ActionSpec.TYPE_NONE.equals(spec.type)) {
            return;
        }
        Context appCtx = ctx.getApplicationContext();
        switch (spec.type) {
            case ActionSpec.TYPE_APP:
                launchApp(appCtx, spec.value, spec.label);
                break;
            case ActionSpec.TYPE_HOME:
                if (service != null) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
                break;
            case ActionSpec.TYPE_BACK:
                if (service != null) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
                break;
            case ActionSpec.TYPE_RECENTS:
                if (service != null) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS);
                break;
            case ActionSpec.TYPE_NOTIFICATIONS:
                if (service != null) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
                break;
            case ActionSpec.TYPE_QUICK_SETTINGS:
                if (service != null) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS);
                break;
            case ActionSpec.TYPE_POWER_DIALOG:
                if (service != null) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG);
                break;
            case ActionSpec.TYPE_PLAY_PAUSE:
                sendMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                break;
            case ActionSpec.TYPE_MEDIA_NEXT:
                sendMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_NEXT);
                break;
            case ActionSpec.TYPE_MEDIA_PREV:
                sendMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
                break;
            case ActionSpec.TYPE_MUTE:
                AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
                break;
            case ActionSpec.TYPE_TV_INPUT:
                sendMediaKey(appCtx, KeyEvent.KEYCODE_TV_INPUT);
                break;
            case ActionSpec.TYPE_HA_TOGGLE:
                runSmart(appCtx, spec.label, () -> SmartHomeClient.triggerHomeAssistant(appCtx, spec.value, "toggle"));
                break;
            case ActionSpec.TYPE_HA_ON:
                runSmart(appCtx, spec.label, () -> SmartHomeClient.triggerHomeAssistant(appCtx, spec.value, "on"));
                break;
            case ActionSpec.TYPE_HA_OFF:
                runSmart(appCtx, spec.label, () -> SmartHomeClient.triggerHomeAssistant(appCtx, spec.value, "off"));
                break;
            case ActionSpec.TYPE_HUE_GROUP_TOGGLE:
                runSmart(appCtx, spec.label, () -> SmartHomeClient.toggleHueTarget(appCtx, true, spec.value));
                break;
            case ActionSpec.TYPE_HUE_LIGHT_TOGGLE:
                runSmart(appCtx, spec.label, () -> SmartHomeClient.toggleHueTarget(appCtx, false, spec.value));
                break;
            case ActionSpec.TYPE_WEBHOOK:
                runSmart(appCtx, spec.label, () -> SmartHomeClient.triggerWebhook(spec.value));
                break;
            case ActionSpec.TYPE_VIRTUAL_KEY:
                if (service instanceof KeyMapperAccessibilityService) {
                    try {
                        int kc = Integer.parseInt(spec.value);
                        ((KeyMapperAccessibilityService) service).injectVirtualKey(kc, false);
                    } catch (Exception ignored) {}
                }
                break;
            default:
                break;
        }
    }

    private static void launchApp(Context ctx, String pkg, String label) {
        if (pkg == null || pkg.isEmpty()) return;
        PackageManager pm = ctx.getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (intent == null) {
            intent = pm.getLaunchIntentForPackage(pkg);
        }
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            try {
                ctx.startActivity(intent);
            } catch (Exception e) {
                toast(ctx, "Failed to open " + label);
            }
        } else {
            toast(ctx, label + " is not installed");
        }
    }

    private static void sendMediaKey(Context ctx, int keyCode) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        long now = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
    }

    private interface SmartTask {
        void run() throws Exception;
    }

    private static void runSmart(Context ctx, String label, SmartTask task) {
        IO.execute(() -> {
            try {
                task.run();
                toast(ctx, label);
            } catch (Exception e) {
                toast(ctx, "Smart Home failed: " + e.getMessage());
            }
        });
    }

    public static void toast(Context ctx, String msg) {
        if (!MappingStore.isToastEnabled(ctx)) return;
        MAIN.post(() -> Toast.makeText(ctx.getApplicationContext(), msg, Toast.LENGTH_SHORT).show());
    }
}
