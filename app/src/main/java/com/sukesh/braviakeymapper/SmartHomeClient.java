package com.sukesh.braviakeymapper;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

public class SmartHomeClient {

    public static List<SmartHomeStore.SmartTarget> fetchHomeAssistantEntities(Context ctx) throws Exception {
        String base = SmartHomeStore.getHaUrl(ctx);
        String token = SmartHomeStore.getHaToken(ctx);
        if (base.isEmpty() || token.isEmpty()) throw new IllegalStateException("Set Home Assistant URL & Token first");

        String body = httpRequest("GET", base + "/api/states", null, token);
        JSONArray arr = new JSONArray(body);
        List<SmartHomeStore.SmartTarget> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;
            String eid = obj.optString("entity_id", "");
            int dot = eid.indexOf('.');
            if (dot <= 0) continue;
            String domain = eid.substring(0, dot);
            if (!isSupportedHaDomain(domain)) continue;
            JSONObject attrs = obj.optJSONObject("attributes");
            String name = attrs != null ? attrs.optString("friendly_name", eid) : eid;
            out.add(new SmartHomeStore.SmartTarget("HA", eid, name, domain));
        }
        Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
        SmartHomeStore.saveHaTargets(ctx, out);
        return out;
    }

    private static boolean isSupportedHaDomain(String d) {
        return "light".equals(d) || "switch".equals(d) || "scene".equals(d)
                || "script".equals(d) || "fan".equals(d) || "input_boolean".equals(d)
                || "automation".equals(d) || "cover".equals(d);
    }

    public static void triggerHomeAssistant(Context ctx, String entityId, String mode) throws Exception {
        String base = SmartHomeStore.getHaUrl(ctx);
        String token = SmartHomeStore.getHaToken(ctx);
        if (base.isEmpty() || token.isEmpty()) throw new IllegalStateException("Home Assistant not configured");

        int dot = entityId.indexOf('.');
        String domain = dot > 0 ? entityId.substring(0, dot) : "homeassistant";
        String svcDomain;
        String service;
        if ("scene".equals(domain) || "script".equals(domain)) {
            svcDomain = domain;
            service = "turn_on";
        } else if ("on".equals(mode)) {
            svcDomain = "homeassistant";
            service = "turn_on";
        } else if ("off".equals(mode)) {
            svcDomain = "homeassistant";
            service = "turn_off";
        } else {
            svcDomain = "homeassistant";
            service = "toggle";
        }

        JSONObject payload = new JSONObject();
        payload.put("entity_id", entityId);
        httpRequest("POST", base + "/api/services/" + svcDomain + "/" + service, payload.toString(), token);
    }

    public static String discoverHueBridgeIp() throws Exception {
        String res = httpRequest("GET", "https://discovery.meethue.com", null, null);
        JSONArray arr = new JSONArray(res);
        if (arr.length() == 0) throw new IllegalStateException("No Hue Bridge found on cloud discovery; enter Bridge IP manually");
        return arr.getJSONObject(0).getString("internalipaddress");
    }

    public static String pairHueBridge(Context ctx, String ip) throws Exception {
        JSONObject req = new JSONObject();
        req.put("devicetype", "bravia_button_mapper#tv");
        String res = httpRequest("POST", "http://" + ip + "/api", req.toString(), null);
        JSONArray arr = new JSONArray(res);
        JSONObject first = arr.getJSONObject(0);
        if (first.has("success")) {
            String user = first.getJSONObject("success").getString("username");
            SmartHomeStore.setHueIp(ctx, ip);
            SmartHomeStore.setHueUser(ctx, user);
            fetchHueTargets(ctx);
            return user;
        }
        String err = first.has("error") ? first.getJSONObject("error").optString("description", "Press Bridge button first") : "Pairing failed";
        throw new IllegalStateException(err);
    }

    public static List<SmartHomeStore.SmartTarget> fetchHueTargets(Context ctx) throws Exception {
        String ip = SmartHomeStore.getHueIp(ctx);
        String user = SmartHomeStore.getHueUser(ctx);
        if (ip.isEmpty() || user.isEmpty()) throw new IllegalStateException("Pair Philips Hue Bridge first");

        List<SmartHomeStore.SmartTarget> out = new ArrayList<>();

        // Groups / Rooms
        String gBody = httpRequest("GET", "http://" + ip + "/api/" + user + "/groups", null, null);
        JSONObject gObj = new JSONObject(gBody);
        Iterator<String> gk = gObj.keys();
        while (gk.hasNext()) {
            String id = gk.next();
            JSONObject g = gObj.optJSONObject(id);
            if (g != null) {
                out.add(new SmartHomeStore.SmartTarget("HUE_GROUP", id, g.optString("name", "Room " + id) + " (Room)", "room"));
            }
        }

        // Individual Lights
        String lBody = httpRequest("GET", "http://" + ip + "/api/" + user + "/lights", null, null);
        JSONObject lObj = new JSONObject(lBody);
        Iterator<String> lk = lObj.keys();
        while (lk.hasNext()) {
            String id = lk.next();
            JSONObject l = lObj.optJSONObject(id);
            if (l != null) {
                out.add(new SmartHomeStore.SmartTarget("HUE_LIGHT", id, l.optString("name", "Light " + id), "light"));
            }
        }

        SmartHomeStore.saveHueTargets(ctx, out);
        return out;
    }

    public static void toggleHueTarget(Context ctx, boolean isGroup, String id) throws Exception {
        String ip = SmartHomeStore.getHueIp(ctx);
        String user = SmartHomeStore.getHueUser(ctx);
        if (ip.isEmpty() || user.isEmpty()) throw new IllegalStateException("Philips Hue not paired");

        if (isGroup) {
            String body = httpRequest("GET", "http://" + ip + "/api/" + user + "/groups/" + id, null, null);
            JSONObject obj = new JSONObject(body);
            JSONObject state = obj.optJSONObject("state");
            boolean anyOn = state != null && state.optBoolean("any_on", false);
            JSONObject put = new JSONObject();
            put.put("on", !anyOn);
            httpRequest("PUT", "http://" + ip + "/api/" + user + "/groups/" + id + "/action", put.toString(), null);
        } else {
            String body = httpRequest("GET", "http://" + ip + "/api/" + user + "/lights/" + id, null, null);
            JSONObject obj = new JSONObject(body);
            JSONObject state = obj.optJSONObject("state");
            boolean on = state != null && state.optBoolean("on", false);
            JSONObject put = new JSONObject();
            put.put("on", !on);
            httpRequest("PUT", "http://" + ip + "/api/" + user + "/lights/" + id + "/state", put.toString(), null);
        }
    }

    public static void triggerWebhook(String url) throws Exception {
        httpRequest("GET", url, null, null);
    }

    private static String httpRequest(String method, String urlStr, String jsonBody, String bearerToken) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(4500);
        conn.setReadTimeout(6000);
        conn.setRequestMethod(method);
        conn.setRequestProperty("Accept", "application/json");
        if (bearerToken != null && !bearerToken.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + bearerToken);
        }
        if (jsonBody != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = conn.getResponseCode();
        InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (is != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        conn.disconnect();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code + ": " + sb);
        }
        return sb.toString();
    }
}
