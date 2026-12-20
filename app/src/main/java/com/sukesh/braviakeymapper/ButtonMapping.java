package com.sukesh.braviakeymapper;

import org.json.JSONObject;

public class ButtonMapping {
    public String id;
    public String label;
    public int keyCode;        // -1 or 0 if matching primarily by scanCode
    public int scanCode;       // Linux kernel EV_KEY / KeyEvent.getScanCode() (>0 when distinct)
    public String hidHex;      // Optional HID usage string for display (e.g. "0x000c04ea")
    public boolean enabled;
    public int virtualKeyCode; // Unique harmless KeyEvent keyCode emitted when unmapped (-1 = relay disabled, 0 = unset)
    public ActionSpec singleAction;
    public ActionSpec doubleAction;
    public ActionSpec holdAction;

    public ButtonMapping(
            String id,
            String label,
            int keyCode,
            int scanCode,
            String hidHex,
            boolean enabled,
            ActionSpec singleAction,
            ActionSpec doubleAction,
            ActionSpec holdAction
    ) {
        this(id, label, keyCode, scanCode, hidHex, enabled, 0, singleAction, doubleAction, holdAction);
    }

    public ButtonMapping(
            String id,
            String label,
            int keyCode,
            int scanCode,
            String hidHex,
            boolean enabled,
            int virtualKeyCode,
            ActionSpec singleAction,
            ActionSpec doubleAction,
            ActionSpec holdAction
    ) {
        this.id = id;
        this.label = label;
        this.keyCode = keyCode;
        this.scanCode = scanCode;
        this.hidHex = hidHex != null ? hidHex : "";
        this.enabled = enabled;
        this.virtualKeyCode = virtualKeyCode;
        this.singleAction = singleAction != null ? singleAction : ActionSpec.passThrough();
        this.doubleAction = doubleAction != null ? doubleAction : ActionSpec.passThrough();
        this.holdAction = holdAction != null ? holdAction : ActionSpec.passThrough();
    }

    public boolean hasAnyCustomAction() {
        return !singleAction.isDefault() || !doubleAction.isDefault() || !holdAction.isDefault();
    }

    public boolean matches(int evKeyCode, int evScanCode) {
        if (!enabled || !hasAnyCustomAction()) return false;
        if (scanCode > 0 && evScanCode > 0) {
            return scanCode == evScanCode;
        }
        return scanCode <= 0 && keyCode > 0 && keyCode == evKeyCode;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("label", label);
            o.put("keyCode", keyCode);
            o.put("scanCode", scanCode);
            o.put("hidHex", hidHex);
            o.put("enabled", enabled);
            o.put("virtualKeyCode", virtualKeyCode);
            o.put("single", singleAction.toJson());
            o.put("double", doubleAction.toJson());
            o.put("hold", holdAction.toJson());
        } catch (Exception ignored) {}
        return o;
    }

    public static ButtonMapping fromJson(JSONObject o) {
        if (o == null) return null;
        return new ButtonMapping(
                o.optString("id", "btn_" + System.currentTimeMillis()),
                o.optString("label", "Custom Button"),
                o.optInt("keyCode", 0),
                o.optInt("scanCode", 0),
                o.optString("hidHex", ""),
                o.optBoolean("enabled", false),
                o.optInt("virtualKeyCode", 0),
                ActionSpec.fromJson(o.optJSONObject("single")),
                ActionSpec.fromJson(o.optJSONObject("double")),
                ActionSpec.fromJson(o.optJSONObject("hold"))
        );
    }
}
