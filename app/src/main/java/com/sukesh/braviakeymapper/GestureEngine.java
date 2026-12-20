package com.sukesh.braviakeymapper;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.HashMap;
import java.util.Map;

public class GestureEngine {
    public interface RelaySink {
        void onEmitVirtualKey(int keyCode, boolean longPress);
    }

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

    public void onRelayDown(Context ctx, String id, int virtualKeyCode, RelaySink sink) {
        handler.post(() -> handleRelayDown(ctx.getApplicationContext(), id, virtualKeyCode, sink));
    }

    public void onRelayUp(String id, int virtualKeyCode, RelaySink sink) {
        handler.post(() -> handleRelayUp(id, virtualKeyCode, sink));
    }

    private void handleRelayDown(Context ctx, String id, int virtualKeyCode, RelaySink sink) {
        KeyState st = states.computeIfAbsent("relay_" + id, k -> new KeyState());
        if (st.isDown) return;
        st.isDown = true;
        st.longHandled = false;
        final int holdMs = MappingStore.getHoldMs(ctx);
        st.holdTask = () -> {
            if (st.isDown) {
                st.longHandled = true;
                sink.onEmitVirtualKey(virtualKeyCode, true);
            }
        };
        handler.postDelayed(st.holdTask, holdMs);
    }

    private void handleRelayUp(String id, int virtualKeyCode, RelaySink sink) {
        KeyState st = states.get("relay_" + id);
        if (st == null || !st.isDown) return;
        st.isDown = false;
        if (st.holdTask != null) {
            handler.removeCallbacks(st.holdTask);
            st.holdTask = null;
        }
        if (st.longHandled) {
            st.longHandled = false;
            return;
        }
        // Emit immediately so external apps (e.g. HA QuickBars) detect 1x and 2x taps naturally
        sink.onEmitVirtualKey(virtualKeyCode, false);
    }

    private void handleDown(AccessibilityService svc, Context ctx, ButtonMapping mapping) {
        KeyState st = states.computeIfAbsent(mapping.id, k -> new KeyState());
        if (st.isDown) return;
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
