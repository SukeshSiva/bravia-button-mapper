package com.sukesh.braviakeymapper;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.HashMap;
import java.util.Map;

public class GestureEngine {
    private static final class KeyState {
        boolean isDown = false;
        boolean longHandled = false;
        int pendingTaps = 0;
        Runnable holdTask;
        Runnable tapTimeoutTask;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, KeyState> states = new HashMap<>();

    public void onKeyDown(AccessibilityService svc, Context ctx, ButtonMapping mapping) {
        handler.post(() -> handleDown(svc, ctx.getApplicationContext(), mapping));
    }

    public void onKeyUp(AccessibilityService svc, Context ctx, ButtonMapping mapping) {
        handler.post(() -> handleUp(svc, ctx.getApplicationContext(), mapping));
    }

    private void handleDown(AccessibilityService svc, Context ctx, ButtonMapping mapping) {
        KeyState st = states.computeIfAbsent(mapping.id, k -> new KeyState());
        if (st.isDown) return; // Ignore auto-repeat
        st.isDown = true;
        st.longHandled = false;

        if (st.tapTimeoutTask != null) {
            handler.removeCallbacks(st.tapTimeoutTask);
            st.tapTimeoutTask = null;
        }

        if (!mapping.holdAction.isDefault()) {
            final int holdMs = MappingStore.getHoldMs(ctx);
            st.holdTask = () -> {
                if (st.isDown) {
                    st.longHandled = true;
                    st.pendingTaps = 0;
                    ActionExecutor.execute(svc, ctx, mapping.holdAction);
                }
            };
            handler.postDelayed(st.holdTask, holdMs);
        }
    }

    private void handleUp(AccessibilityService svc, Context ctx, ButtonMapping mapping) {
        KeyState st = states.get(mapping.id);
        if (st == null || !st.isDown) return;
        st.isDown = false;

        if (st.holdTask != null) {
            handler.removeCallbacks(st.holdTask);
            st.holdTask = null;
        }

        if (st.longHandled) {
            st.longHandled = false;
            st.pendingTaps = 0;
            return;
        }

        st.pendingTaps++;

        if (mapping.doubleAction.isDefault()) {
            // Instant single press if no double-press action is assigned
            st.pendingTaps = 0;
            ActionExecutor.execute(svc, ctx, mapping.singleAction);
            return;
        }

        if (st.pendingTaps >= 2) {
            st.pendingTaps = 0;
            if (st.tapTimeoutTask != null) {
                handler.removeCallbacks(st.tapTimeoutTask);
                st.tapTimeoutTask = null;
            }
            ActionExecutor.execute(svc, ctx, mapping.doubleAction);
            return;
        }

        final int doubleMs = MappingStore.getDoubleMs(ctx);
        st.tapTimeoutTask = () -> {
            if (st.pendingTaps == 1) {
                st.pendingTaps = 0;
                ActionExecutor.execute(svc, ctx, mapping.singleAction);
            } else {
                st.pendingTaps = 0;
            }
        };
        handler.postDelayed(st.tapTimeoutTask, doubleMs);
    }
}
