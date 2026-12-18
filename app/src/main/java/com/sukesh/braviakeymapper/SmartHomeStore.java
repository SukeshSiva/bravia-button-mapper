package com.sukesh.braviakeymapper;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class SmartHomeStore {
    private static final String PREFS = "bravia_smart_home";

    public static class SmartTarget {
        public final String provider; // "HA" | "HUE_GROUP" | "HUE_LIGHT"
        public final String id;       // entity_id or numeric Hue id
        public final String name;
        public final String domain;   // light, switch, scene, script, room, etc.

        public SmartTarget(String provider, String id, String name, String domain) {
            this.provider = provider;
            this.id = id;
            this.name = name;
            this.domain = domain;
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("p", provider);
                o.put("i", id);
                o.put("n", name);
                o.put("d", domain);
            } catch (Exception ignored) {}
            return o;
        }

        public static SmartTarget fromJson(JSONObject o) {
            if (o == null) return null;
            return new SmartTarget(o.optString("p"), o.optString("i"), o.optString("n"), o.optString("d"));
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getHaUrl(Context ctx) { return prefs(ctx).getString("ha_url", ""); }
    public static void setHaUrl(Context ctx, String url) { prefs(ctx).edit().putString("ha_url", url.trim().replaceAll("/+$", "")).apply(); }

    public static String getHaToken(Context ctx) { return prefs(ctx).getString("ha_token", ""); }
    public static void setHaToken(Context ctx, String token) { prefs(ctx).edit().putString("ha_token", token.trim()).apply(); }

    public static String getHueIp(Context ctx) { return prefs(ctx).getString("hue_ip", ""); }
    public static void setHueIp(Context ctx, String ip) { prefs(ctx).edit().putString("hue_ip", ip.trim()).apply(); }

    public static String getHueUser(Context ctx) { return prefs(ctx).getString("hue_user", ""); }
    public static void setHueUser(Context ctx, String user) { prefs(ctx).edit().putString("hue_user", user.trim()).apply(); }

    public static List<SmartTarget> getHaTargets(Context ctx) {
        return loadTargets(prefs(ctx).getString("ha_targets", "[]"));
    }

    public static void saveHaTargets(Context ctx, List<SmartTarget> list) {
        saveTargets(prefs(ctx), "ha_targets", list);
    }

    public static List<SmartTarget> getHueTargets(Context ctx) {
        return loadTargets(prefs(ctx).getString("hue_targets", "[]"));
    }

    public static void saveHueTargets(Context ctx, List<SmartTarget> list) {
        saveTargets(prefs(ctx), "hue_targets", list);
    }

    private static List<SmartTarget> loadTargets(String raw) {
        List<SmartTarget> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                SmartTarget t = SmartTarget.fromJson(arr.optJSONObject(i));
                if (t != null) out.add(t);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static void saveTargets(SharedPreferences p, String key, List<SmartTarget> list) {
        JSONArray arr = new JSONArray();
        for (SmartTarget t : list) arr.put(t.toJson());
        p.edit().putString(key, arr.toString()).apply();
    }
}
