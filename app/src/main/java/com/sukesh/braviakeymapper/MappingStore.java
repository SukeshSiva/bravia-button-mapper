package com.sukesh.braviakeymapper;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MappingStore {
    private static final String PREFS = "bravia_key_mapper";
    private static final String KEY_MAPPINGS = "mappings_json";
    private static final String KEY_SEEDED = "sony_seeded_v1";
    private static final String KEY_HOLD_MS = "hold_ms";
    private static final String KEY_DOUBLE_MS = "double_ms";
    private static final String KEY_ADB_FALLBACK = "adb_fallback";
    private static final String KEY_TOAST = "show_toast";
    private static final String KEY_VIRTUAL_RELAY = "virtual_relay_unmapped";
    private static final String KEY_MIGRATED_SAFE_VKEYS_V123 = "sony_safe_vkeys_v123";

    // Strictly Sony-free Android KeyCodes (verified absent from BRAVIA 4K AE3 dumpsys window policy mKeyMapping).
    // Gamepad BUTTON_* keys come first (zero browser/keyboard side effects), followed by unbound F-keys.
    public static final int[] VIRTUAL_KEY_POOL = new int[]{
            KeyEvent.KEYCODE_BUTTON_1,  // 188 (Linux 256) - Sony Pictures Core default
            KeyEvent.KEYCODE_BUTTON_4,  // 191 (Linux 259) - SonyLIV default
            KeyEvent.KEYCODE_BUTTON_9,  // 196 (Linux 264) - Crunchyroll default
            KeyEvent.KEYCODE_BUTTON_12, // 199 (Linux 267) - Prime Video default
            KeyEvent.KEYCODE_BUTTON_14, // 201 (Linux 269) - JioHotstar default
            KeyEvent.KEYCODE_F6,        // 136 (Linux 64)  - Netflix default
            KeyEvent.KEYCODE_F7,        // 137 (Linux 65)  - YouTube default
            KeyEvent.KEYCODE_F8,        // 138 (Linux 66)
            KeyEvent.KEYCODE_F9,        // 139 (Linux 67)
            KeyEvent.KEYCODE_F12,       // 142 (Linux 88)
            KeyEvent.KEYCODE_F5,        // 135 (Linux 63)
            KeyEvent.KEYCODE_F10,       // 140 (Linux 68)
            KeyEvent.KEYCODE_F11        // 141 (Linux 87)
    };

    private static volatile List<ButtonMapping> cache = null;

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized List<ButtonMapping> load(Context ctx) {
        if (cache != null) return cache;
        SharedPreferences p = prefs(ctx);
        String raw = p.getString(KEY_MAPPINGS, null);
        List<ButtonMapping> out = new ArrayList<>();
        boolean migrated = false;
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    ButtonMapping m = ButtonMapping.fromJson(arr.optJSONObject(i));
                    if (m != null) {
                        if (m.virtualKeyCode == 0) {
                            m.virtualKeyCode = defaultVirtualKeyFor(m.scanCode, out);
                            migrated = true;
                        }
                        out.add(m);
                    }
                }
            } catch (Exception ignored) {}
        } else if (!p.getBoolean(KEY_SEEDED, false)) {
            out.addAll(buildSonyPresets());
            p.edit().putBoolean(KEY_SEEDED, true).apply();
            migrated = true;
        }
        if (!p.getBoolean(KEY_MIGRATED_SAFE_VKEYS_V123, false)) {
            for (ButtonMapping m : out) {
                int safe = defaultVirtualKeyFor(m.scanCode, out);
                boolean isSonyPreset = m.scanCode == 496 || m.scanCode == 509 || m.scanCode == 507
                        || m.scanCode == 490 || m.scanCode == 508 || m.scanCode == 583 || m.scanCode == 485;
                if (isSonyPreset && m.virtualKeyCode != safe) {
                    m.virtualKeyCode = safe;
                    migrated = true;
                } else if (m.virtualKeyCode > 0 && !isReservedVirtualKey(m.virtualKeyCode)) {
                    m.virtualKeyCode = safe;
                    migrated = true;
                }
                ActionSpec repSingle = migrateVirtualAction(m.singleAction, m.virtualKeyCode);
                if (repSingle != null) { m.singleAction = repSingle; migrated = true; }
                ActionSpec repDouble = migrateVirtualAction(m.doubleAction, m.virtualKeyCode);
                if (repDouble != null) { m.doubleAction = repDouble; migrated = true; }
                ActionSpec repHold = migrateVirtualAction(m.holdAction, m.virtualKeyCode);
                if (repHold != null) { m.holdAction = repHold; migrated = true; }
            }
            p.edit()
                    .putBoolean(KEY_VIRTUAL_RELAY, true)
                    .putBoolean(KEY_MIGRATED_SAFE_VKEYS_V123, true)
                    .apply();
        }
        if (migrated) saveInternal(p, out);
        cache = Collections.unmodifiableList(out);
        return cache;
    }

    private static ActionSpec migrateVirtualAction(ActionSpec spec, int safeKeyCode) {
        if (spec == null || !ActionSpec.TYPE_VIRTUAL_KEY.equals(spec.type) || safeKeyCode <= 0) {
            return null;
        }
        try {
            int kc = Integer.parseInt(spec.value);
            if (!isReservedVirtualKey(kc)) {
                return new ActionSpec(ActionSpec.TYPE_VIRTUAL_KEY, String.valueOf(safeKeyCode), virtualKeyName(safeKeyCode));
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static synchronized void save(Context ctx, List<ButtonMapping> list) {
        saveInternal(prefs(ctx), list);
        cache = Collections.unmodifiableList(new ArrayList<>(list));
    }

    private static void saveInternal(SharedPreferences p, List<ButtonMapping> list) {
        JSONArray arr = new JSONArray();
        for (ButtonMapping m : list) {
            arr.put(m.toJson());
        }
        p.edit().putString(KEY_MAPPINGS, arr.toString()).apply();
    }

    public static synchronized void upsert(Context ctx, ButtonMapping mapping) {
        List<ButtonMapping> cur = new ArrayList<>(load(ctx));
        if (mapping.virtualKeyCode == 0) {
            mapping.virtualKeyCode = defaultVirtualKeyFor(mapping.scanCode, cur);
        }
        int idx = -1;
        for (int i = 0; i < cur.size(); i++) {
            if (cur.get(i).id.equals(mapping.id)) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) cur.set(idx, mapping);
        else cur.add(0, mapping);
        save(ctx, cur);
    }

    public static synchronized void delete(Context ctx, String id) {
        List<ButtonMapping> cur = new ArrayList<>(load(ctx));
        cur.removeIf(m -> m.id.equals(id));
        save(ctx, cur);
    }

    public static synchronized void addSonyPresets(Context ctx) {
        List<ButtonMapping> cur = new ArrayList<>(load(ctx));
        for (ButtonMapping preset : buildSonyPresets()) {
            boolean exists = false;
            for (ButtonMapping existing : cur) {
                if (existing.id.equals(preset.id) || (preset.scanCode > 0 && existing.scanCode == preset.scanCode)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) cur.add(preset);
        }
        save(ctx, cur);
    }

    public static ButtonMapping findMatch(Context ctx, int keyCode, int scanCode) {
        List<ButtonMapping> list = load(ctx);
        if (scanCode > 0) {
            for (ButtonMapping m : list) {
                if (m.enabled && m.hasAnyCustomAction() && m.scanCode == scanCode) {
                    return m;
                }
            }
        }
        if (keyCode > 0) {
            for (ButtonMapping m : list) {
                if (m.enabled && m.hasAnyCustomAction() && m.scanCode <= 0 && m.keyCode == keyCode) {
                    return m;
                }
            }
        }
        return null;
    }

    public static ButtonMapping findByScanCode(Context ctx, int scanCode) {
        if (scanCode <= 0) return null;
        for (ButtonMapping m : load(ctx)) {
            if (m.enabled && m.hasAnyCustomAction() && m.scanCode == scanCode) {
                return m;
            }
        }
        return null;
    }

    /**
     * Finds a button with active custom actions, OR an unmapped scanCode button eligible for
     * unique virtual-key relay when virtual relay is enabled.
     */
    public static ButtonMapping findForRelay(Context ctx, int scanCode) {
        if (scanCode <= 0 || !isVirtualRelayEnabled(ctx)) return null;
        for (ButtonMapping m : load(ctx)) {
            if (m.scanCode == scanCode && !(m.enabled && m.hasAnyCustomAction()) && m.virtualKeyCode > 0) {
                return m;
            }
        }
        return null;
    }

    public static boolean isReservedVirtualKey(int keyCode) {
        for (int k : VIRTUAL_KEY_POOL) {
            if (k == keyCode) return true;
        }
        return false;
    }

    public static int toLinuxEvKeyCode(int androidKeyCode) {
        if (androidKeyCode >= KeyEvent.KEYCODE_BUTTON_1 && androidKeyCode <= KeyEvent.KEYCODE_BUTTON_16) {
            return 256 + (androidKeyCode - KeyEvent.KEYCODE_BUTTON_1);
        }
        if (androidKeyCode >= KeyEvent.KEYCODE_F5 && androidKeyCode <= KeyEvent.KEYCODE_F10) {
            return 63 + (androidKeyCode - KeyEvent.KEYCODE_F5);
        }
        if (androidKeyCode == KeyEvent.KEYCODE_F11) return 87;
        if (androidKeyCode == KeyEvent.KEYCODE_F12) return 88;
        return 0;
    }

    public static boolean isVirtualLinuxScanCode(int scanCode) {
        return scanCode == 256 || scanCode == 259 || scanCode == 264
                || scanCode == 267 || scanCode == 269
                || (scanCode >= 63 && scanCode <= 68)
                || scanCode == 87 || scanCode == 88;
    }

    public static String virtualKeyName(int keyCode) {
        if (keyCode <= 0) return "Off";
        return KeyEvent.keyCodeToString(keyCode).replace("KEYCODE_", "") + " (" + keyCode + ")";
    }

    private static int defaultVirtualKeyFor(int scanCode, List<ButtonMapping> existing) {
        switch (scanCode) {
            case 496: return KeyEvent.KEYCODE_BUTTON_1;  // Sony Pictures Core
            case 509: return KeyEvent.KEYCODE_BUTTON_4;  // SonyLIV
            case 507: return KeyEvent.KEYCODE_BUTTON_9;  // Crunchyroll
            case 490: return KeyEvent.KEYCODE_BUTTON_12; // Prime Video
            case 508: return KeyEvent.KEYCODE_BUTTON_14; // JioHotstar
            case 583: return KeyEvent.KEYCODE_F6;        // Netflix
            case 485: return KeyEvent.KEYCODE_F7;        // YouTube
            default: break;
        }
        Set<Integer> used = new HashSet<>();
        for (ButtonMapping m : existing) {
            if (m.virtualKeyCode > 0) used.add(m.virtualKeyCode);
        }
        for (int candidate : VIRTUAL_KEY_POOL) {
            if (!used.contains(candidate)) return candidate;
        }
        return KeyEvent.KEYCODE_BUTTON_1;
    }

    public static int nextFreeVirtualKey(Context ctx) {
        return defaultVirtualKeyFor(0, load(ctx));
    }

    public static int getHoldMs(Context ctx) {
        return prefs(ctx).getInt(KEY_HOLD_MS, 450);
    }

    public static void setHoldMs(Context ctx, int ms) {
        prefs(ctx).edit().putInt(KEY_HOLD_MS, Math.max(200, Math.min(1500, ms))).apply();
    }

    public static int getDoubleMs(Context ctx) {
        return prefs(ctx).getInt(KEY_DOUBLE_MS, 280);
    }

    public static void setDoubleMs(Context ctx, int ms) {
        prefs(ctx).edit().putInt(KEY_DOUBLE_MS, Math.max(150, Math.min(700, ms))).apply();
    }

    public static boolean isAdbFallbackEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ADB_FALLBACK, false);
    }

    public static void setAdbFallbackEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_ADB_FALLBACK, on).apply();
    }

    public static boolean isToastEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_TOAST, true);
    }

    public static void setToastEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_TOAST, on).apply();
    }

    public static boolean isVirtualRelayEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_VIRTUAL_RELAY, true);
    }

    public static void setVirtualRelayEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_VIRTUAL_RELAY, on).apply();
    }

    public static List<ButtonMapping> buildSonyPresets() {
        List<ButtonMapping> list = new ArrayList<>();
        list.add(new ButtonMapping("sc_490", "Prime Video Button", 0, 490, "0x000c04ea", false, KeyEvent.KEYCODE_BUTTON_12, null, null, null));
        list.add(new ButtonMapping("sc_507", "Crunchyroll Button", 0, 507, "0x000c04fb", false, KeyEvent.KEYCODE_BUTTON_9, null, null, null));
        list.add(new ButtonMapping("sc_509", "SonyLIV Button", 0, 509, "0x000c04fd", false, KeyEvent.KEYCODE_BUTTON_4, null, null, null));
        list.add(new ButtonMapping("sc_496", "Sony Pictures Core Button", 0, 496, "0x000c04f0", false, KeyEvent.KEYCODE_BUTTON_1, null, null, null));
        list.add(new ButtonMapping("sc_508", "JioHotstar Button", 0, 508, "0x000c04fc", false, KeyEvent.KEYCODE_BUTTON_14, null, null, null));
        list.add(new ButtonMapping("sc_583", "Netflix Button", 0, 583, "0x000c0547", false, KeyEvent.KEYCODE_F6, null, null, null));
        list.add(new ButtonMapping("sc_485", "YouTube Button", 0, 485, "0x000c04e5", false, KeyEvent.KEYCODE_F7, null, null, null));
        return list;
    }
}
