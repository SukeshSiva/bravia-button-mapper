package com.sukesh.braviakeymapper;

import org.json.JSONObject;

public class ActionSpec {
    public static final String TYPE_DEFAULT = "DEFAULT";
    public static final String TYPE_NONE = "NONE"; // Block / Do Nothing
    public static final String TYPE_APP = "APP";
    public static final String TYPE_HOME = "HOME";
    public static final String TYPE_BACK = "BACK";
    public static final String TYPE_RECENTS = "RECENTS";
    public static final String TYPE_NOTIFICATIONS = "NOTIFICATIONS";
    public static final String TYPE_QUICK_SETTINGS = "QUICK_SETTINGS";
    public static final String TYPE_POWER_DIALOG = "POWER_DIALOG";
    public static final String TYPE_PLAY_PAUSE = "PLAY_PAUSE";
    public static final String TYPE_MEDIA_NEXT = "MEDIA_NEXT";
    public static final String TYPE_MEDIA_PREV = "MEDIA_PREV";
    public static final String TYPE_MUTE = "MUTE";
    public static final String TYPE_TV_INPUT = "TV_INPUT";
    public static final String TYPE_HA_TOGGLE = "HA_TOGGLE";
    public static final String TYPE_HA_ON = "HA_ON";
    public static final String TYPE_HA_OFF = "HA_OFF";
    public static final String TYPE_HUE_GROUP_TOGGLE = "HUE_GROUP_TOGGLE";
    public static final String TYPE_HUE_LIGHT_TOGGLE = "HUE_LIGHT_TOGGLE";
    public static final String TYPE_WEBHOOK = "WEBHOOK";
    public static final String TYPE_VIRTUAL_KEY = "VIRTUAL_KEY";

    public final String type;
    public final String value;
    public final String label;

    public ActionSpec(String type, String value, String label) {
        this.type = type != null ? type : TYPE_DEFAULT;
        this.value = value != null ? value : "";
        this.label = label != null ? label : defaultLabelFor(this.type);
    }

    public static ActionSpec passThrough() {
        return new ActionSpec(TYPE_DEFAULT, "", "Default (No override)");
    }

    public boolean isDefault() {
        return TYPE_DEFAULT.equals(type);
    }

    public static String defaultLabelFor(String type) {
        switch (type) {
            case TYPE_NONE: return "Disable / Do nothing";
            case TYPE_HOME: return "Home";
            case TYPE_BACK: return "Back";
            case TYPE_RECENTS: return "Recent Apps";
            case TYPE_NOTIFICATIONS: return "Notifications";
            case TYPE_QUICK_SETTINGS: return "Quick Settings";
            case TYPE_POWER_DIALOG: return "Power Menu";
            case TYPE_PLAY_PAUSE: return "Play / Pause";
            case TYPE_MEDIA_NEXT: return "Next Track";
            case TYPE_MEDIA_PREV: return "Previous Track";
            case TYPE_MUTE: return "Volume Mute";
            case TYPE_TV_INPUT: return "TV Inputs";
            case TYPE_APP: return "Launch App";
            case TYPE_HA_TOGGLE: return "Home Assistant Toggle";
            case TYPE_HA_ON: return "Home Assistant On";
            case TYPE_HA_OFF: return "Home Assistant Off";
            case TYPE_HUE_GROUP_TOGGLE: return "Hue Room Toggle";
            case TYPE_HUE_LIGHT_TOGGLE: return "Hue Light Toggle";
            case TYPE_WEBHOOK: return "Smart Home Webhook";
            case TYPE_VIRTUAL_KEY: return "Virtual Key (Other Apps)";
            default: return "Default (No override)";
        }
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("type", type);
            o.put("value", value);
            o.put("label", label);
        } catch (Exception ignored) {}
        return o;
    }

    public static ActionSpec fromJson(JSONObject o) {
        if (o == null) return passThrough();
        String t = o.optString("type", TYPE_DEFAULT);
        String v = o.optString("value", "");
        String l = o.optString("label", defaultLabelFor(t));
        return new ActionSpec(t, v, l);
    }
}
