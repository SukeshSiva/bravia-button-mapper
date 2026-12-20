package com.sukesh.braviakeymapper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG_PAGE = Color.parseColor("#0A0C12");
    private static final int BG_CARD = Color.parseColor("#151A25");
    private static final int BG_CARD_FOCUS = Color.parseColor("#1E283D");
    private static final int ACCENT = Color.parseColor("#5AC8FA");
    private static final int GREEN = Color.parseColor("#34C759");
    private static final int AMBER = Color.parseColor("#FF9F0A");
    private static final int PURPLE = Color.parseColor("#BF5AF2");
    private static final int TEXT_MAIN = Color.parseColor("#F5F7FA");
    private static final int TEXT_MUTED = Color.parseColor("#9BA3B4");

    private final ExecutorService bgExecutor = Executors.newCachedThreadPool();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private TextView svcBadge;
    private TextView smartBadge;
    private TextView relayBadge;
    private TextView adbBadge;
    private TextView timingBtn;
    private TextView liveKeyText;
    private LinearLayout listContainer;
    private AlertDialog captureDialog;

    private static final class AppItem {
        final String label;
        final String pkg;
        final Drawable icon;
        AppItem(String label, String pkg, Drawable icon) {
            this.label = label; this.pkg = pkg; this.icon = icon;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        CaptureBus.setListener(this::onObservedKey, false);
        refreshAll();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (captureDialog == null || !captureDialog.isShowing()) {
            CaptureBus.setListener(null, false);
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG_PAGE);
        root.setPadding(dp(32), dp(22), dp(32), dp(20));

        // Header Row
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("Bravia Button Mapper");
        title.setTextColor(TEXT_MAIN);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("1x · 2x · Hold  |  ScanCode-aware  |  Auto-starts on reboot");
        subtitle.setTextColor(TEXT_MUTED);
        subtitle.setTextSize(11);
        titleCol.addView(subtitle);
        header.addView(titleCol);

        svcBadge = makePillButton("Service: ...", v -> {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, "Enable Bravia Button Mapper in Accessibility", Toast.LENGTH_LONG).show();
        });
        header.addView(svcBadge);
        header.addView(makeHSpacer(8));

        smartBadge = makePillButton("Smart Home", v -> showSmartHomeDialog());
        header.addView(smartBadge);
        header.addView(makeHSpacer(8));

        relayBadge = makePillButton("Relay: ON", v -> toggleVirtualRelay());
        header.addView(relayBadge);
        header.addView(makeHSpacer(8));

        adbBadge = makePillButton("ADB Raw", v -> toggleAdbFallback());
        header.addView(adbBadge);
        header.addView(makeHSpacer(8));

        timingBtn = makePillButton("Timing", v -> showTimingDialog());
        header.addView(timingBtn);

        root.addView(header);

        // Quick Actions & Live Monitor Bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(12);
        barLp.bottomMargin = dp(14);
        bar.setLayoutParams(barLp);

        bar.addView(makeActionPill("+ Capture Button", ACCENT, v -> openCaptureDialog()));
        bar.addView(makeHSpacer(8));
        bar.addView(makeActionPill("+ Sony 7-Pack", Color.parseColor("#2A3245"), v -> {
            MappingStore.addSonyPresets(this);
            refreshList();
            Toast.makeText(this, "Sony Bravia buttons synced", Toast.LENGTH_SHORT).show();
        }));
        bar.addView(makeHSpacer(14));

        liveKeyText = new TextView(this);
        liveKeyText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        liveKeyText.setText("Live Key Monitor: Press any remote button to inspect scanCode / keyCode");
        liveKeyText.setTextColor(TEXT_MUTED);
        liveKeyText.setTextSize(12);
        liveKeyText.setPadding(dp(12), dp(8), dp(12), dp(8));
        liveKeyText.setBackground(makeRoundedBg(Color.parseColor("#111520"), Color.parseColor("#232B3E"), 10, 1));
        bar.addView(liveKeyText);

        root.addView(bar);

        // Scrollable 2-Column Button Grid
        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setVerticalScrollBarEnabled(false);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(2), dp(2), dp(2), dp(12));
        scroll.addView(listContainer);
        root.addView(scroll);

        setContentView(root);
    }

    private void refreshAll() {
        boolean svcOn = KeyMapperAccessibilityService.isServiceEnabled(this);
        svcBadge.setText(svcOn ? "Service: ACTIVE" : "Enable Service!");
        svcBadge.setTextColor(svcOn ? GREEN : AMBER);

        int smartCount = SmartHomeStore.getHaTargets(this).size() + SmartHomeStore.getHueTargets(this).size();
        smartBadge.setText(smartCount > 0 ? ("Smart Home (" + smartCount + ")") : "Smart Home");
        smartBadge.setTextColor(smartCount > 0 ? PURPLE : TEXT_MAIN);

        boolean relayOn = MappingStore.isVirtualRelayEnabled(this);
        relayBadge.setText(relayOn ? "Relay: ON" : "Relay: OFF");
        relayBadge.setTextColor(relayOn ? ACCENT : TEXT_MUTED);

        boolean adbOn = MappingStore.isAdbFallbackEnabled(this);
        KeyMapperAccessibilityService svc = KeyMapperAccessibilityService.getInstance();
        String adbState = !adbOn ? "ADB Raw: OFF" : (svc != null ? "ADB: " + svc.getAdbStatus() : "ADB Raw: ON");
        adbBadge.setText(adbState);
        adbBadge.setTextColor(adbOn ? ACCENT : TEXT_MUTED);

        timingBtn.setText("Hold " + MappingStore.getHoldMs(this) + "ms · 2x " + MappingStore.getDoubleMs(this) + "ms");
        refreshList();
    }

    private void refreshList() {
        listContainer.removeAllViews();
        List<ButtonMapping> list = MappingStore.load(this);
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No buttons mapped yet. Select '+ Capture Button' or '+ Sony 7-Pack' above.");
            empty.setTextColor(TEXT_MUTED);
            empty.setTextSize(14);
            empty.setPadding(dp(16), dp(24), dp(16), dp(24));
            listContainer.addView(empty);
            return;
        }

        // 2-column compact card grid so all buttons fit cleanly without scrolling a long list
        int cols = 2;
        for (int i = 0; i < list.size(); i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(10);
            row.setLayoutParams(rlp);

            for (int c = 0; c < cols; c++) {
                int idx = i + c;
                if (idx < list.size()) {
                    View card = makeMappingCard(list.get(idx));
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    if (c == 0) clp.rightMargin = dp(10);
                    card.setLayoutParams(clp);
                    row.addView(card);
                } else {
                    View placeholder = new View(this);
                    placeholder.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                    row.addView(placeholder);
                }
            }
            listContainer.addView(row);
        }
    }

    private View makeMappingCard(ButtonMapping m) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setBackground(makeCardSelector());
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setOnFocusChangeListener((v, hasFocus) ->
                v.animate().scaleX(hasFocus ? 1.015f : 1f).scaleY(hasFocus ? 1.015f : 1f).setDuration(110).start());
        card.setOnClickListener(v -> showEditButtonDialog(m));

        // Top line: label + status badge
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(this);
        name.setText(m.label);
        name.setTextColor(TEXT_MAIN);
        name.setTextSize(15);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        nameCol.addView(name);

        boolean active = m.enabled && m.hasAnyCustomAction();
        boolean relaying = !active && MappingStore.isVirtualRelayEnabled(this) && m.virtualKeyCode > 0;

        String codeInfo = (m.scanCode > 0 ? "Scan " + m.scanCode : "Key " + m.keyCode)
                + (relaying ? (" -> " + MappingStore.virtualKeyName(m.virtualKeyCode))
                : (m.hidHex.isEmpty() ? "" : " · " + m.hidHex));
        TextView meta = new TextView(this);
        meta.setText(codeInfo);
        meta.setTextColor(relaying ? ACCENT : TEXT_MUTED);
        meta.setTextSize(10);
        nameCol.addView(meta);
        top.addView(nameCol);

        TextView state = new TextView(this);
        state.setText(active ? "ACTIVE" : (relaying ? "RELAY" : "OFF"));
        state.setTextSize(10);
        state.setTypeface(Typeface.DEFAULT_BOLD);
        int badgeColor = active ? GREEN : (relaying ? ACCENT : TEXT_MUTED);
        state.setTextColor(badgeColor);
        state.setPadding(dp(9), dp(3), dp(9), dp(3));
        state.setBackground(makeRoundedBg(Color.parseColor("#0D1119"), active || relaying ? badgeColor : Color.parseColor("#2A3347"), 8, 1));
        top.addView(state);
        card.addView(top);

        // Gesture 3-chip row
        LinearLayout gestures = new LinearLayout(this);
        gestures.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(8);
        gestures.setLayoutParams(glp);
        gestures.addView(makeGestureChip("1x", m.singleAction, true));
        gestures.addView(makeGestureChip("2x", m.doubleAction, true));
        gestures.addView(makeGestureChip("HOLD", m.holdAction, false));
        card.addView(gestures);

        return card;
    }

    private View makeGestureChip(String tag, ActionSpec spec, boolean rightGap) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightGap) lp.rightMargin = dp(6);
        box.setLayoutParams(lp);
        box.setPadding(dp(8), dp(5), dp(8), dp(5));
        boolean custom = spec != null && !spec.isDefault();
        box.setBackground(makeRoundedBg(
                custom ? Color.parseColor("#1B283D") : Color.parseColor("#10141D"),
                custom ? Color.parseColor("#355C8C") : Color.parseColor("#1F2636"),
                8, 1));

        TextView t = new TextView(this);
        t.setText(tag);
        t.setTextSize(9);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(custom ? ACCENT : TEXT_MUTED);
        box.addView(t);

        TextView v = new TextView(this);
        v.setText(custom ? spec.label : "Default");
        v.setTextSize(11);
        v.setTextColor(custom ? TEXT_MAIN : TEXT_MUTED);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(v);
        return box;
    }

    private void showEditButtonDialog(ButtonMapping original) {
        ButtonMapping draft = ButtonMapping.fromJson(original.toJson());
        ScrollView sv = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(BG_CARD);
        panel.setPadding(dp(18), dp(14), dp(18), dp(14));
        sv.addView(panel);

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(draft.label)
                .setView(sv)
                .setNegativeButton("Close", null)
                .create();

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            panel.removeAllViews();
            panel.addView(makeDialogRow("Status", draft.enabled ? "Enabled (overrides key)" : "Disabled (default behavior)", v -> {
                draft.enabled = !draft.enabled;
                MappingStore.upsert(this, draft);
                refreshList();
                rebuild[0].run();
            }));

            // 3-column gesture cards inside dialog!
            LinearLayout gRow = new LinearLayout(this);
            gRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            glp.bottomMargin = dp(8);
            gRow.setLayoutParams(glp);

            gRow.addView(makeDialogGridAction("Single Press", draft.singleAction.label, true, v ->
                    showActionPicker("Single Press -> " + draft.label, picked -> {
                        draft.singleAction = picked;
                        if (!picked.isDefault()) draft.enabled = true;
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    })));
            gRow.addView(makeDialogGridAction("Double Press", draft.doubleAction.label, true, v ->
                    showActionPicker("Double Press -> " + draft.label, picked -> {
                        draft.doubleAction = picked;
                        if (!picked.isDefault()) draft.enabled = true;
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    })));
            gRow.addView(makeDialogGridAction("Press & Hold", draft.holdAction.label, false, v ->
                    showActionPicker("Press & Hold -> " + draft.label, picked -> {
                        draft.holdAction = picked;
                        if (!picked.isDefault()) draft.enabled = true;
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    })));
            panel.addView(gRow);

            String vkSub = draft.virtualKeyCode > 0
                    ? ("Emits " + MappingStore.virtualKeyName(draft.virtualKeyCode) + " for other apps (e.g. HA QuickBars) when unmapped")
                    : "Disabled (passes raw colliding key through)";
            panel.addView(makeDialogRow("Virtual Key ID (Other Apps)", vkSub, v ->
                    showVirtualKeyPicker(draft, () -> {
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    })));

            LinearLayout bottomRow = new LinearLayout(this);
            bottomRow.setOrientation(LinearLayout.HORIZONTAL);
            View renameBtn = makeDialogGridAction("Rename Button", draft.label, true, v -> showRenameDialog(draft, () -> {
                dialog.setTitle(draft.label);
                MappingStore.upsert(this, draft);
                refreshList();
                rebuild[0].run();
            }));
            View deleteBtn = makeDialogGridAction("Delete Mapping", "Remove button", false, v -> {
                MappingStore.delete(this, draft.id);
                refreshList();
                dialog.dismiss();
            });
            bottomRow.addView(renameBtn);
            bottomRow.addView(deleteBtn);
            panel.addView(bottomRow);
        };

        rebuild[0].run();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.72f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private interface ActionCallback {
        void onPicked(ActionSpec spec);
    }

    private void showActionPicker(String title, ActionCallback cb) {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG_CARD);
        outer.setPadding(dp(16), dp(12), dp(16), dp(12));

        // Category Tabs across the top: Apps Grid | System | Smart Home
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(10);
        tabs.setLayoutParams(tlp);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(330)));
        LinearLayout gridHost = new LinearLayout(this);
        gridHost.setOrientation(LinearLayout.VERTICAL);
        sv.addView(gridHost);

        outer.addView(tabs);
        outer.addView(sv);

        AlertDialog picker = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(outer)
                .setNegativeButton("Cancel", null)
                .create();

        final int[] tabIdx = {0}; // 0=Apps Grid, 1=System Grid, 2=Smart Home Grid, 3=Virtual Keys
        TextView[] tabViews = new TextView[4];

        Runnable[] renderTab = new Runnable[1];
        renderTab[0] = () -> {
            for (int i = 0; i < 4; i++) {
                boolean sel = (i == tabIdx[0]);
                tabViews[i].setTextColor(sel ? Color.parseColor("#0A0C12") : TEXT_MAIN);
                tabViews[i].setBackground(makeTabBg(sel));
            }
            gridHost.removeAllViews();

            if (tabIdx[0] == 0) {
                // 4-column visual App Grid (huge icons, quick to find any app!)
                List<AppItem> apps = loadInstalledApps();
                int cols = 4;
                for (int i = 0; i < apps.size(); i += cols) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = dp(8);
                    row.setLayoutParams(rlp);
                    for (int c = 0; c < cols; c++) {
                        int idx = i + c;
                        if (idx < apps.size()) {
                            AppItem app = apps.get(idx);
                            View tile = makeAppGridTile(app.label, app.icon, v -> {
                                cb.onPicked(new ActionSpec(ActionSpec.TYPE_APP, app.pkg, app.label));
                                picker.dismiss();
                            });
                            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                            if (c < cols - 1) clp.rightMargin = dp(8);
                            tile.setLayoutParams(clp);
                            row.addView(tile);
                        } else {
                            View sp = new View(this);
                            sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                            row.addView(sp);
                        }
                    }
                    gridHost.addView(row);
                }
            } else if (tabIdx[0] == 1) {
                // 3-column System & Media Grid
                String[][] sysActions = new String[][]{
                        {ActionSpec.TYPE_DEFAULT, "Default (No override)"},
                        {ActionSpec.TYPE_NONE, "Disable / Block Button"},
                        {ActionSpec.TYPE_HOME, "Home"},
                        {ActionSpec.TYPE_BACK, "Back"},
                        {ActionSpec.TYPE_RECENTS, "Recent Apps"},
                        {ActionSpec.TYPE_TV_INPUT, "Switch TV Inputs"},
                        {ActionSpec.TYPE_PLAY_PAUSE, "Play / Pause"},
                        {ActionSpec.TYPE_MEDIA_NEXT, "Next Track"},
                        {ActionSpec.TYPE_MEDIA_PREV, "Previous Track"},
                        {ActionSpec.TYPE_MUTE, "Volume Mute"},
                        {ActionSpec.TYPE_QUICK_SETTINGS, "Quick Settings"},
                        {ActionSpec.TYPE_NOTIFICATIONS, "Notifications"},
                        {ActionSpec.TYPE_POWER_DIALOG, "Power Menu"},
                };
                int cols = 3;
                for (int i = 0; i < sysActions.length; i += cols) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = dp(8);
                    row.setLayoutParams(rlp);
                    for (int c = 0; c < cols; c++) {
                        int idx = i + c;
                        if (idx < sysActions.length) {
                            String[] pair = sysActions[idx];
                            View tile = makeTextGridTile(pair[1], "System", ACCENT, v -> {
                                cb.onPicked(new ActionSpec(pair[0], "", pair[1]));
                                picker.dismiss();
                            });
                            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                            if (c < cols - 1) clp.rightMargin = dp(8);
                            tile.setLayoutParams(clp);
                            row.addView(tile);
                        } else {
                            View sp = new View(this);
                            sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                            row.addView(sp);
                        }
                    }
                    gridHost.addView(row);
                }
            } else if (tabIdx[0] == 2) {
                // Smart Home Grid (Home Assistant + Philips Hue + Webhook + Configure)
                List<View> tiles = new ArrayList<>();
                tiles.add(makeTextGridTile("Configure HA / Hue", "Setup Smart Home", AMBER, v -> {
                    picker.dismiss();
                    showSmartHomeDialog();
                }));
                tiles.add(makeTextGridTile("Custom Webhook URL", "HTTP GET Trigger", ACCENT, v -> showWebhookPrompt(url -> {
                    cb.onPicked(new ActionSpec(ActionSpec.TYPE_WEBHOOK, url, "Webhook"));
                    picker.dismiss();
                })));

                for (SmartHomeStore.SmartTarget t : SmartHomeStore.getHaTargets(this)) {
                    String prefix = "scene".equals(t.domain) || "script".equals(t.domain) ? "Run " : "Toggle ";
                    tiles.add(makeTextGridTile(t.name, "HA · " + t.domain, PURPLE, v -> {
                        cb.onPicked(new ActionSpec(ActionSpec.TYPE_HA_TOGGLE, t.id, prefix + t.name));
                        picker.dismiss();
                    }));
                }
                for (SmartHomeStore.SmartTarget t : SmartHomeStore.getHueTargets(this)) {
                    String type = "HUE_GROUP".equals(t.provider) ? ActionSpec.TYPE_HUE_GROUP_TOGGLE : ActionSpec.TYPE_HUE_LIGHT_TOGGLE;
                    tiles.add(makeTextGridTile(t.name, "Philips Hue", GREEN, v -> {
                        cb.onPicked(new ActionSpec(type, t.id, "Hue: " + t.name));
                        picker.dismiss();
                    }));
                }

                int cols = 3;
                for (int i = 0; i < tiles.size(); i += cols) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = dp(8);
                    row.setLayoutParams(rlp);
                    for (int c = 0; c < cols; c++) {
                        int idx = i + c;
                        if (idx < tiles.size()) {
                            View tile = tiles.get(idx);
                            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                            if (c < cols - 1) clp.rightMargin = dp(8);
                            tile.setLayoutParams(clp);
                            row.addView(tile);
                        } else {
                            View sp = new View(this);
                            sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                            row.addView(sp);
                        }
                    }
                    gridHost.addView(row);
                }
            } else {
                // 3-column Virtual Keys Grid (to bind in QuickBars / other Accessibility apps)
                int cols = 3;
                int[] pool = MappingStore.VIRTUAL_KEY_POOL;
                for (int i = 0; i < pool.length; i += cols) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = dp(8);
                    row.setLayoutParams(rlp);
                    for (int c = 0; c < cols; c++) {
                        int idx = i + c;
                        if (idx < pool.length) {
                            final int vk = pool[idx];
                            final String vkLabel = MappingStore.virtualKeyName(vk);
                            View tile = makeTextGridTile(vkLabel, "Virtual Key", ACCENT, v -> {
                                cb.onPicked(new ActionSpec(ActionSpec.TYPE_VIRTUAL_KEY, String.valueOf(vk), vkLabel));
                                picker.dismiss();
                            });
                            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                            if (c < cols - 1) clp.rightMargin = dp(8);
                            tile.setLayoutParams(clp);
                            row.addView(tile);
                        } else {
                            View sp = new View(this);
                            sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                            row.addView(sp);
                        }
                    }
                    gridHost.addView(row);
                }
            }
        };

        String[] names = {"Apps Grid", "System", "Smart Home", "Virtual Keys"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView tv = makePillButton(names[i], v -> {
                tabIdx[0] = idx;
                renderTab[0].run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) lp.rightMargin = dp(8);
            tv.setLayoutParams(lp);
            tv.setGravity(Gravity.CENTER);
            tabViews[i] = tv;
            tabs.addView(tv);
        }

        renderTab[0].run();
        picker.show();
        if (picker.getWindow() != null) {
            picker.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.80f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        tabViews[0].post(() -> tabViews[0].requestFocus());
    }

    private void showSmartHomeDialog() {
        ScrollView sv = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(BG_CARD);
        panel.setPadding(dp(18), dp(14), dp(18), dp(14));
        sv.addView(panel);

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Smart Home Integrations")
                .setView(sv)
                .setNegativeButton("Close", (d, w) -> refreshAll())
                .create();

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            panel.removeAllViews();
            String haUrl = SmartHomeStore.getHaUrl(this);
            String haTok = SmartHomeStore.getHaToken(this);
            int haCount = SmartHomeStore.getHaTargets(this).size();
            panel.addView(makeSectionLabel("HOME ASSISTANT"));
            panel.addView(makeDialogRow("Home Assistant Server URL", haUrl.isEmpty() ? "Not set (e.g. http://192.168.0.10:8123)" : haUrl, v ->
                    promptText("Home Assistant URL", haUrl.isEmpty() ? "http://192.168.0." : haUrl, val -> {
                        SmartHomeStore.setHaUrl(this, val);
                        rebuild[0].run();
                    })));
            panel.addView(makeDialogRow("Long-Lived Access Token", haTok.isEmpty() ? "Not set" : "Saved (" + haTok.length() + " chars)", v ->
                    promptText("Home Assistant Token", haTok, val -> {
                        SmartHomeStore.setHaToken(this, val);
                        rebuild[0].run();
                    })));
            panel.addView(makeDialogRow("Sync Home Assistant Devices", haCount + " lights, switches & scenes cached", v -> {
                Toast.makeText(this, "Connecting to Home Assistant...", Toast.LENGTH_SHORT).show();
                bgExecutor.execute(() -> {
                    try {
                        List<SmartHomeStore.SmartTarget> res = SmartHomeClient.fetchHomeAssistantEntities(this);
                        mainHandler.post(() -> {
                            Toast.makeText(this, "Synced " + res.size() + " Home Assistant entities!", Toast.LENGTH_LONG).show();
                            rebuild[0].run();
                        });
                    } catch (Exception e) {
                        mainHandler.post(() -> Toast.makeText(this, "HA Sync failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                    }
                });
            }));

            String hueIp = SmartHomeStore.getHueIp(this);
            String hueUser = SmartHomeStore.getHueUser(this);
            int hueCount = SmartHomeStore.getHueTargets(this).size();
            panel.addView(makeSectionLabel("PHILIPS HUE BRIDGE"));
            panel.addView(makeDialogRow("Auto-Discover Hue Bridge", hueIp.isEmpty() ? "Find Bridge IP on your network" : "Bridge IP: " + hueIp, v -> {
                Toast.makeText(this, "Searching for Philips Hue Bridge...", Toast.LENGTH_SHORT).show();
                bgExecutor.execute(() -> {
                    try {
                        String ip = SmartHomeClient.discoverHueBridgeIp();
                        SmartHomeStore.setHueIp(this, ip);
                        mainHandler.post(() -> {
                            Toast.makeText(this, "Found Hue Bridge at " + ip, Toast.LENGTH_SHORT).show();
                            rebuild[0].run();
                        });
                    } catch (Exception e) {
                        mainHandler.post(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                    }
                });
            }));
            panel.addView(makeDialogRow("Enter Hue Bridge IP Manually", hueIp.isEmpty() ? "Tap to enter IP" : hueIp, v ->
                    promptText("Hue Bridge IP", hueIp, val -> {
                        SmartHomeStore.setHueIp(this, val);
                        rebuild[0].run();
                    })));
            panel.addView(makeDialogRow("Pair & Sync Hue Lights (" + hueCount + ")",
                    hueUser.isEmpty() ? "Press round Link button on Bridge, then tap here" : "Paired · Tap to refresh rooms & lights", v -> {
                        String ip = SmartHomeStore.getHueIp(this);
                        if (ip.isEmpty()) {
                            Toast.makeText(this, "Discover or enter Hue Bridge IP first", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        bgExecutor.execute(() -> {
                            try {
                                if (SmartHomeStore.getHueUser(this).isEmpty()) {
                                    SmartHomeClient.pairHueBridge(this, ip);
                                } else {
                                    SmartHomeClient.fetchHueTargets(this);
                                }
                                int count = SmartHomeStore.getHueTargets(this).size();
                                mainHandler.post(() -> {
                                    Toast.makeText(this, "Hue ready: " + count + " rooms & lights synced!", Toast.LENGTH_LONG).show();
                                    rebuild[0].run();
                                });
                            } catch (Exception e) {
                                mainHandler.post(() -> Toast.makeText(this, "Hue: " + e.getMessage(), Toast.LENGTH_LONG).show());
                            }
                        });
                    }));
        };

        rebuild[0].run();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.70f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private interface TextCallback {
        void onText(String text);
    }

    private void promptText(String title, String initial, TextCallback cb) {
        EditText input = new EditText(this);
        input.setText(initial);
        input.setTextColor(TEXT_MAIN);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Save", (d, w) -> cb.onText(input.getText().toString().trim()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showWebhookPrompt(TextCallback cb) {
        promptText("Enter Smart Home Webhook URL (HTTP GET)", "http://", url -> {
            if (!url.isEmpty() && !"http://".equals(url)) cb.onText(url);
        });
    }

    private void openCaptureDialog() {
        TextView msg = new TextView(this);
        msg.setText("Press ANY button on your Sony remote right now.\n\nIf you want raw hardware detection for colliding buttons, enable 'ADB Raw' in the top bar first.");
        msg.setTextColor(TEXT_MAIN);
        msg.setTextSize(14);
        msg.setPadding(dp(20), dp(16), dp(20), dp(16));

        captureDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Press a Remote Button...")
                .setView(msg)
                .setNegativeButton("Cancel", (d, w) -> CaptureBus.setListener(this::onObservedKey, false))
                .setOnDismissListener(d -> CaptureBus.setListener(this::onObservedKey, false))
                .create();

        CaptureBus.setListener((keyCode, scanCode, hidHex, keyName, source, down) -> {
            onObservedKey(keyCode, scanCode, hidHex, keyName, source, down);
            if (!down) return;
            if (isPlainNavKey(keyCode)) return;

            CaptureBus.setListener(this::onObservedKey, false);
            captureDialog.dismiss();
            addOrOpenCapturedButton(keyCode, scanCode, hidHex, keyName);
        }, true);

        captureDialog.show();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (captureDialog != null && captureDialog.isShowing() && event.getAction() == KeyEvent.ACTION_DOWN) {
            int kc = event.getKeyCode();
            int sc = event.getScanCode();
            onObservedKey(kc, sc, "", KeyEvent.keyCodeToString(kc), "WindowFallback", true);
            if (!isPlainNavKey(kc)) {
                CaptureBus.setListener(this::onObservedKey, false);
                captureDialog.dismiss();
                addOrOpenCapturedButton(kc, sc, "", KeyEvent.keyCodeToString(kc));
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void addOrOpenCapturedButton(int keyCode, int scanCode, String hidHex, String keyName) {
        for (ButtonMapping existing : MappingStore.load(this)) {
            if ((scanCode > 0 && existing.scanCode == scanCode) || (scanCode <= 0 && keyCode > 0 && existing.keyCode == keyCode)) {
                showEditButtonDialog(existing);
                return;
            }
        }
        String id = scanCode > 0 ? ("sc_" + scanCode) : ("kc_" + keyCode);
        String niceName = scanCode > 0
                ? ("Button ScanCode " + scanCode)
                : keyName.replace("KEYCODE_", "").replace('_', ' ');
        ButtonMapping created = new ButtonMapping(id, niceName, keyCode, scanCode, hidHex, false,
                MappingStore.nextFreeVirtualKey(this), null, null, null);
        MappingStore.upsert(this, created);
        refreshList();
        showEditButtonDialog(created);
    }

    private void toggleVirtualRelay() {
        boolean next = !MappingStore.isVirtualRelayEnabled(this);
        MappingStore.setVirtualRelayEnabled(this, next);
        if (next && !MappingStore.isAdbFallbackEnabled(this)) {
            Toast.makeText(this, "Turn on 'ADB Raw' so unmapped Sony buttons can emit Virtual Keys", Toast.LENGTH_LONG).show();
        }
        refreshAll();
    }

    private void showVirtualKeyPicker(ButtonMapping draft, Runnable onPicked) {
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setBackgroundColor(BG_CARD);
        grid.setPadding(dp(16), dp(12), dp(16), dp(12));
        sv.addView(grid);

        AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Pick Unique Virtual Key -> " + draft.label)
                .setView(sv)
                .setNegativeButton("Cancel", null)
                .create();

        List<View> tiles = new ArrayList<>();
        tiles.add(makeTextGridTile("Disable Relay", "Pass raw key", AMBER, v -> {
            draft.virtualKeyCode = -1;
            dlg.dismiss();
            onPicked.run();
        }));
        for (int kc : MappingStore.VIRTUAL_KEY_POOL) {
            final int code = kc;
            tiles.add(makeTextGridTile(MappingStore.virtualKeyName(code), "Virtual Key", ACCENT, v -> {
                draft.virtualKeyCode = code;
                dlg.dismiss();
                onPicked.run();
            }));
        }

        int cols = 3;
        for (int i = 0; i < tiles.size(); i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            row.setLayoutParams(rlp);
            for (int c = 0; c < cols; c++) {
                int idx = i + c;
                if (idx < tiles.size()) {
                    View t = tiles.get(idx);
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    if (c < cols - 1) clp.rightMargin = dp(8);
                    t.setLayoutParams(clp);
                    row.addView(t);
                } else {
                    View sp = new View(this);
                    sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                    row.addView(sp);
                }
            }
            grid.addView(row);
        }

        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.78f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void onObservedKey(int keyCode, int scanCode, String hidHex, String keyName, String source, boolean down) {
        if (!down) return;
        String txt = "Last key (" + source + "): scanCode=" + scanCode + " · keyCode=" + keyCode + " (" + keyName + ")"
                + (hidHex.isEmpty() ? "" : " · HID=" + hidHex);
        liveKeyText.setText(txt);
    }

    private void toggleAdbFallback() {
        boolean next = !MappingStore.isAdbFallbackEnabled(this);
        MappingStore.setAdbFallbackEnabled(this, next);
        KeyMapperAccessibilityService svc = KeyMapperAccessibilityService.getInstance();
        if (svc != null) {
            svc.syncAdbMonitorState();
        } else if (next) {
            Toast.makeText(this, "Turn on Accessibility Service so ADB raw fallback can run", Toast.LENGTH_LONG).show();
        }
        adbBadge.postDelayed(this::refreshAll, 500);
    }

    private void showTimingDialog() {
        ScrollView sv = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(BG_CARD);
        panel.setPadding(dp(20), dp(14), dp(20), dp(14));
        sv.addView(panel);

        int[] holdOptions = {300, 450, 650, 850};
        int[] doubleOptions = {200, 280, 380, 500};

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Press Timing & Feedback")
                .setView(sv)
                .setNegativeButton("Done", (d, w) -> refreshAll())
                .create();

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            panel.removeAllViews();
            int curHold = MappingStore.getHoldMs(this);
            panel.addView(makeDialogRow("Press & Hold Duration", curHold + " ms (OK cycles)", v -> {
                int idx = 0;
                for (int i = 0; i < holdOptions.length; i++) if (holdOptions[i] == curHold) idx = (i + 1) % holdOptions.length;
                MappingStore.setHoldMs(this, holdOptions[idx]);
                rebuild[0].run();
            }));
            int curDouble = MappingStore.getDoubleMs(this);
            panel.addView(makeDialogRow("Double Press Window", curDouble + " ms (OK cycles)", v -> {
                int idx = 0;
                for (int i = 0; i < doubleOptions.length; i++) if (doubleOptions[i] == curDouble) idx = (i + 1) % doubleOptions.length;
                MappingStore.setDoubleMs(this, doubleOptions[idx]);
                rebuild[0].run();
            }));
            boolean toastOn = MappingStore.isToastEnabled(this);
            panel.addView(makeDialogRow("Action Notifications", toastOn ? "Enabled" : "Silent", v -> {
                MappingStore.setToastEnabled(this, !toastOn);
                rebuild[0].run();
            }));
        };

        rebuild[0].run();
        dialog.show();
    }

    private void showRenameDialog(ButtonMapping draft, Runnable onSaved) {
        promptText("Rename Button", draft.label, s -> {
            if (!s.isEmpty()) {
                draft.label = s;
                onSaved.run();
            }
        });
    }

    private List<AppItem> loadInstalledApps() {
        PackageManager pm = getPackageManager();
        Map<String, AppItem> byPkg = new HashMap<>();

        Intent leanback = new Intent(Intent.ACTION_MAIN);
        leanback.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(leanback, 0)) {
            String pkg = ri.activityInfo.packageName;
            byPkg.put(pkg, new AppItem(ri.loadLabel(pm).toString(), pkg, ri.loadIcon(pm)));
        }

        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (!byPkg.containsKey(pkg)) {
                byPkg.put(pkg, new AppItem(ri.loadLabel(pm).toString(), pkg, ri.loadIcon(pm)));
            }
        }

        List<AppItem> list = new ArrayList<>(byPkg.values());
        Collections.sort(list, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return list;
    }

    private View makeHSpacer(int widthDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), 1));
        return v;
    }

    private TextView makePillButton(String text, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(TEXT_MAIN);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setPadding(dp(12), dp(7), dp(12), dp(7));
        tv.setBackground(makeCardSelector());
        tv.setOnClickListener(click);
        return tv;
    }

    private TextView makeActionPill(String text, int accentBg, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(accentBg == ACCENT ? Color.parseColor("#0A0C12") : TEXT_MAIN);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        StateListDrawable st = new StateListDrawable();
        st.addState(new int[]{android.R.attr.state_focused}, makeRoundedBg(accentBg, Color.WHITE, 10, 2));
        st.addState(new int[]{}, makeRoundedBg(accentBg, accentBg, 10, 1));
        tv.setBackground(st);
        tv.setOnClickListener(click);
        return tv;
    }

    private View makeDialogRow(String label, String sub, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(makeCardSelector());
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);
        row.setOnClickListener(click);

        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(TEXT_MAIN);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(t);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(ACCENT);
        s.setTextSize(12);
        row.addView(s);
        return row;
    }

    private View makeDialogGridAction(String label, String sub, boolean rightGap, View.OnClickListener click) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setBackground(makeCardSelector());
        tile.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightGap) lp.rightMargin = dp(8);
        tile.setLayoutParams(lp);
        tile.setOnClickListener(click);

        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(TEXT_MAIN);
        t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        tile.addView(t);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(ACCENT);
        s.setTextSize(11);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(s);
        return tile;
    }

    private View makeAppGridTile(String label, Drawable icon, View.OnClickListener click) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setBackground(makeCardSelector());
        tile.setPadding(dp(10), dp(12), dp(10), dp(12));
        tile.setOnClickListener(click);

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(44), dp(44));
        ilp.bottomMargin = dp(8);
        iv.setLayoutParams(ilp);
        tile.addView(iv);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(TEXT_MAIN);
        tv.setTextSize(12);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(tv);
        return tile;
    }

    private View makeTextGridTile(String label, String tag, int tagColor, View.OnClickListener click) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setBackground(makeCardSelector());
        tile.setPadding(dp(12), dp(12), dp(12), dp(12));
        tile.setOnClickListener(click);

        TextView t = new TextView(this);
        t.setText(tag);
        t.setTextColor(tagColor);
        t.setTextSize(10);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        tile.addView(t);

        TextView v = new TextView(this);
        v.setText(label);
        v.setTextColor(TEXT_MAIN);
        v.setTextSize(13);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(v);
        return tile;
    }

    private TextView makeSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(ACCENT);
        tv.setTextSize(11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(2), dp(8), dp(2), dp(6));
        return tv;
    }

    private StateListDrawable makeTabBg(boolean selected) {
        StateListDrawable st = new StateListDrawable();
        if (selected) {
            st.addState(new int[]{android.R.attr.state_focused}, makeRoundedBg(ACCENT, Color.WHITE, 10, 2));
            st.addState(new int[]{}, makeRoundedBg(ACCENT, ACCENT, 10, 1));
        } else {
            st.addState(new int[]{android.R.attr.state_focused}, makeRoundedBg(BG_CARD_FOCUS, ACCENT, 10, 2));
            st.addState(new int[]{}, makeRoundedBg(Color.parseColor("#1D2332"), Color.parseColor("#2E384F"), 10, 1));
        }
        return st;
    }

    private StateListDrawable makeCardSelector() {
        StateListDrawable st = new StateListDrawable();
        st.addState(new int[]{android.R.attr.state_focused}, makeRoundedBg(BG_CARD_FOCUS, ACCENT, 12, 2));
        st.addState(new int[]{android.R.attr.state_selected}, makeRoundedBg(BG_CARD_FOCUS, ACCENT, 12, 2));
        st.addState(new int[]{}, makeRoundedBg(BG_CARD, Color.parseColor("#242C3F"), 12, 1));
        return st;
    }

    private GradientDrawable makeRoundedBg(int fill, int stroke, int radiusDp, int strokeDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        gd.setStroke(dp(strokeDp), stroke);
        return gd;
    }

    private static boolean isPlainNavKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_UP
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_HOME;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
