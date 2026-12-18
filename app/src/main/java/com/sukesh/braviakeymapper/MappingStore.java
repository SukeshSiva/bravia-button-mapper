package com.sukesh.braviakeymapper;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MappingStore {
    private static final String PREFS = "bravia_key_mapper";
    private static final String KEY_MAPPINGS = "mappings_json";
    private static final String KEY_SEEDED = "sony_seeded_v1";
    private static final String KEY_HOLD_MS = "hold_ms";
    private static final String KEY_DOUBLE_MS = "double_ms";
    private static final String KEY_ADB_FALLBACK = "adb_fallback";
    private static final String KEY_TOAST = "show_toast";

    private static volatile List<ButtonMapping> cache = null;

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized List<ButtonMapping> load(Context ctx) {
        if (cache != null) return cache;
        SharedPreferences p = prefs(ctx);
        String raw = p.getString(KEY_MAPPINGS, null);
        List<ButtonMapping> out = new ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    ButtonMapping m = ButtonMapping.fromJson(arr.optJSONObject(i));
                    if (m != null) out.add(m);
                }
            } catch (Exception ignored) {}
        } else if (!p.getBoolean(KEY_SEEDED, false)) {
            out.addAll(buildSonyPresets());
            p.edit().putBoolean(KEY_SEEDED, true).apply();
            saveInternal(p, out);
        }
        cache = Collections.unmodifiableList(out);
        return cache;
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
        // Prefer exact scanCode match first
        if (scanCode > 0) {
            for (ButtonMapping m : list) {
                if (m.enabled && m.hasAnyCustomAction() && m.scanCode == scanCode) {
                    return m;
                }
            }
        }
        // Fallback to keyCode-only mapping (when user explicitly added a key without scanCode)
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

    public static boolean hasEnabledScanCodeMappings(Context ctx) {
        for (ButtonMapping m : load(ctx)) {
            if (m.enabled && m.hasAnyCustomAction() && m.scanCode > 0) return true;
        }
        return false;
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

    /**
     * Captured hardware scan codes from Sony Bravia 7 Mark 2 (SONY TV VRC 001):
     * JioHotstar (0x01fc / 508), Netflix (0x0247 / 583), YouTube (0x01e5 / 485),
     * Prime Video (0x01ea / 490), Crunchyroll (0x01fb / 507), SonyLIV (0x01fd / 509),
     * Sony Pictures Core (0x01f0 / 496).
     * Seeded disabled with Default pass-through until the user assigns an action.
     */
    public static List<ButtonMapping> buildSonyPresets() {
        List<ButtonMapping> list = new ArrayList<>();
        list.add(new ButtonMapping("sc_490", "Prime Video Button", 0, 490, "0x000c04ea", false, null, null, null));
        list.add(new ButtonMapping("sc_507", "Crunchyroll Button", 0, 507, "0x000c04fb", false, null, null, null));
        list.add(new ButtonMapping("sc_509", "SonyLIV Button", 0, 509, "0x000c04fd", false, null, null, null));
        list.add(new ButtonMapping("sc_496", "Sony Pictures Core Button", 0, 496, "0x000c04f0", false, null, null, null));
        list.add(new ButtonMapping("sc_508", "JioHotstar Button", 0, 508, "0x000c04fc", false, null, null, null));
        list.add(new ButtonMapping("sc_583", "Netflix Button", 0, 583, "0x000c0547", false, null, null, null));
        list.add(new ButtonMapping("sc_485", "YouTube Button", 0, 485, "0x000c04e5", false, null, null, null));
        return list;
    }
}
