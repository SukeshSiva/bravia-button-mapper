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

public class MainActivity extends Activity {
    private static final int BG_PAGE = Color.parseColor("#0A0C12");
    private static final int BG_CARD = Color.parseColor("#151A25");
    private static final int BG_CARD_FOCUS = Color.parseColor("#1E283D");
    private static final int ACCENT = Color.parseColor("#5AC8FA");
    private static final int GREEN = Color.parseColor("#34C759");
    private static final int AMBER = Color.parseColor("#FF9F0A");
    private static final int TEXT_MAIN = Color.parseColor("#F5F7FA");
    private static final int TEXT_MUTED = Color.parseColor("#9BA3B4");

    private TextView svcBadge;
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
        root.setPadding(dp(36), dp(26), dp(36), dp(24));

        // Header Row
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleCol.setLayoutParams(titleLp);

        TextView title = new TextView(this);
        title.setText("Bravia Button Mapper");
        title.setTextColor(TEXT_MAIN);
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Single Press · Double Press · Press & Hold  |  ScanCode-aware for Sony Bravia");
        subtitle.setTextColor(TEXT_MUTED);
        subtitle.setTextSize(12);
        titleCol.addView(subtitle);
        header.addView(titleCol);

        svcBadge = makePillButton("Service: ...", v -> {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, "Enable Bravia Button Mapper in Accessibility", Toast.LENGTH_LONG).show();
        });
        header.addView(svcBadge);

        View spacer1 = new View(this);
        spacer1.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));
        header.addView(spacer1);

        adbBadge = makePillButton("ADB Mode: ...", v -> toggleAdbFallback());
        header.addView(adbBadge);

        View spacer2 = new View(this);
        spacer2.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));
        header.addView(spacer2);

        timingBtn = makePillButton("Timing", v -> showTimingDialog());
        header.addView(timingBtn);

        root.addView(header);

        // Live Inspector + Quick Actions Row
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(14);
        barLp.bottomMargin = dp(14);
        bar.setLayoutParams(barLp);

        TextView addBtn = makeActionPill("+ Capture Any Button", ACCENT, v -> openCaptureDialog());
        bar.addView(addBtn);

        View s1 = new View(this);
        s1.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));
        bar.addView(s1);

        TextView presetsBtn = makeActionPill("+ Sony 7-Button Pack", Color.parseColor("#2A3245"), v -> {
            MappingStore.addSonyPresets(this);
            refreshList();
            Toast.makeText(this, "Sony Bravia buttons synced", Toast.LENGTH_SHORT).show();
        });
        bar.addView(presetsBtn);

        View s2 = new View(this);
        s2.setLayoutParams(new LinearLayout.LayoutParams(dp(16), 1));
        bar.addView(s2);

        liveKeyText = new TextView(this);
        liveKeyText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        liveKeyText.setText("Live Key Monitor: Press any remote button to inspect its scanCode / keyCode");
        liveKeyText.setTextColor(TEXT_MUTED);
        liveKeyText.setTextSize(12);
        liveKeyText.setPadding(dp(14), dp(9), dp(14), dp(9));
        liveKeyText.setBackground(makeRoundedBg(Color.parseColor("#111520"), Color.parseColor("#232B3E"), 10, 1));
        bar.addView(liveKeyText);

        root.addView(bar);

        // Scrollable list of button cards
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
            empty.setText("No buttons mapped yet. Select '+ Capture Any Button' or '+ Sony 7-Button Pack' above.");
            empty.setTextColor(TEXT_MUTED);
            empty.setTextSize(14);
            empty.setPadding(dp(16), dp(24), dp(16), dp(24));
            listContainer.addView(empty);
            return;
        }

        for (ButtonMapping m : list) {
            listContainer.addView(makeMappingCard(m));
        }
    }

    private View makeMappingCard(ButtonMapping m) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setBackground(makeCardSelector());
        card.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setOnFocusChangeListener((v, hasFocus) -> {
            v.animate().scaleX(hasFocus ? 1.012f : 1f).scaleY(hasFocus ? 1.012f : 1f).setDuration(120).start();
        });
        card.setOnClickListener(v -> showEditButtonDialog(m));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));

        TextView name = new TextView(this);
        name.setText(m.label);
        name.setTextColor(TEXT_MAIN);
        name.setTextSize(16);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        left.addView(name);

        String codeInfo = (m.scanCode > 0 ? "ScanCode " + m.scanCode : "KeyCode " + m.keyCode)
                + (m.hidHex.isEmpty() ? "" : " · HID " + m.hidHex);
        TextView meta = new TextView(this);
        meta.setText(codeInfo);
        meta.setTextColor(TEXT_MUTED);
        meta.setTextSize(11);
        left.addView(meta);
        card.addView(left);

        // Gesture summary columns
        LinearLayout gestures = new LinearLayout(this);
        gestures.setOrientation(LinearLayout.HORIZONTAL);
        gestures.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2.0f));
        gestures.addView(makeGestureChip("SINGLE", m.singleAction));
        gestures.addView(makeGestureChip("DOUBLE", m.doubleAction));
        gestures.addView(makeGestureChip("HOLD", m.holdAction));
        card.addView(gestures);

        TextView state = new TextView(this);
        state.setText(m.enabled && m.hasAnyCustomAction() ? "ACTIVE" : "OFF");
        state.setTextSize(11);
        state.setTypeface(Typeface.DEFAULT_BOLD);
        state.setTextColor(m.enabled && m.hasAnyCustomAction() ? GREEN : TEXT_MUTED);
        state.setPadding(dp(12), dp(5), dp(12), dp(5));
        state.setBackground(makeRoundedBg(Color.parseColor("#0D1119"), m.enabled && m.hasAnyCustomAction() ? GREEN : Color.parseColor("#2A3347"), 8, 1));
        card.addView(state);

        return card;
    }

    private View makeGestureChip(String tag, ActionSpec spec) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(8);
        box.setLayoutParams(lp);
        box.setPadding(dp(10), dp(6), dp(10), dp(6));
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
        v.setText(spec != null ? spec.label : "Default");
        v.setTextSize(12);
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
        panel.setPadding(dp(20), dp(14), dp(20), dp(14));
        sv.addView(panel);

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(draft.label)
                .setView(sv)
                .setNegativeButton("Close", null)
                .create();

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            panel.removeAllViews();
            panel.addView(makeDialogRow(
                    "Status",
                    draft.enabled ? "Enabled (overrides remote key)" : "Disabled (default behavior)",
                    v -> {
                        draft.enabled = !draft.enabled;
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    }
            ));
            panel.addView(makeDialogRow(
                    "Single Press",
                    draft.singleAction.label,
                    v -> showActionPicker("Single Press -> " + draft.label, picked -> {
                        draft.singleAction = picked;
                        if (!picked.isDefault()) draft.enabled = true;
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    })
            ));
            panel.addView(makeDialogRow(
                    "Double Press",
                    draft.doubleAction.label,
                    v -> showActionPicker("Double Press -> " + draft.label, picked -> {
                        draft.doubleAction = picked;
                        if (!picked.isDefault()) draft.enabled = true;
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    })
            ));
            panel.addView(makeDialogRow(
                    "Press & Hold",
                    draft.holdAction.label,
                    v -> showActionPicker("Press & Hold -> " + draft.label, picked -> {
                        draft.holdAction = picked;
                        if (!picked.isDefault()) draft.enabled = true;
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    })
            ));
            panel.addView(makeDialogRow(
                    "Rename Button",
                    "Current: " + draft.label,
                    v -> showRenameDialog(draft, () -> {
                        dialog.setTitle(draft.label);
                        MappingStore.upsert(this, draft);
                        refreshList();
                        rebuild[0].run();
                    })
            ));
            panel.addView(makeDialogRow(
                    "Delete Button",
                    "Remove this button from list",
                    v -> {
                        MappingStore.delete(this, draft.id);
                        refreshList();
                        dialog.dismiss();
                    }
            ));
        };

        rebuild[0].run();
        dialog.show();
    }

    private interface ActionCallback {
        void onPicked(ActionSpec spec);
    }

    private void showActionPicker(String title, ActionCallback cb) {
        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackgroundColor(BG_CARD);
        list.setPadding(dp(16), dp(12), dp(16), dp(12));
        sv.addView(list);

        AlertDialog picker = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(sv)
                .setNegativeButton("Cancel", null)
                .create();

        String[][] sysActions = new String[][]{
                {ActionSpec.TYPE_DEFAULT, "Default (Do not override)"},
                {ActionSpec.TYPE_NONE, "Disable / Block button"},
                {ActionSpec.TYPE_HOME, "Home"},
                {ActionSpec.TYPE_BACK, "Back"},
                {ActionSpec.TYPE_RECENTS, "Recent Apps"},
                {ActionSpec.TYPE_TV_INPUT, "Switch TV Inputs"},
                {ActionSpec.TYPE_PLAY_PAUSE, "Play / Pause"},
                {ActionSpec.TYPE_MUTE, "Volume Mute"},
                {ActionSpec.TYPE_QUICK_SETTINGS, "Quick Settings"},
                {ActionSpec.TYPE_NOTIFICATIONS, "Notifications"},
                {ActionSpec.TYPE_POWER_DIALOG, "Power Menu"},
        };

        TextView sysHdr = makeSectionLabel("SYSTEM & CONTROLS");
        list.addView(sysHdr);
        for (String[] pair : sysActions) {
            list.addView(makePickerItem(pair[1], null, v -> {
                cb.onPicked(new ActionSpec(pair[0], "", pair[1]));
                picker.dismiss();
            }));
        }

        TextView appHdr = makeSectionLabel("LAUNCH INSTALLED APPS");
        list.addView(appHdr);
        for (AppItem app : loadInstalledApps()) {
            list.addView(makePickerItem(app.label, app.icon, v -> {
                cb.onPicked(new ActionSpec(ActionSpec.TYPE_APP, app.pkg, app.label));
                picker.dismiss();
            }));
        }

        picker.show();
        if (list.getChildCount() > 1) {
            list.getChildAt(1).post(() -> list.getChildAt(1).requestFocus());
        }
    }

    private void openCaptureDialog() {
        TextView msg = new TextView(this);
        msg.setText("Press ANY button on your Sony remote right now.\n\nIf you want raw hardware detection for colliding buttons, enable 'ADB Mode' in the top bar first.");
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
        // Ignore if this exact scanCode/keyCode is already mapped, just open it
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
        ButtonMapping created = new ButtonMapping(id, niceName, keyCode, scanCode, hidHex, false, null, null, null);
        MappingStore.upsert(this, created);
        refreshList();
        showEditButtonDialog(created);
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
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(BG_CARD);
        panel.setPadding(dp(20), dp(16), dp(20), dp(16));

        int[] holdOptions = {300, 450, 650, 850};
        int[] doubleOptions = {200, 280, 380, 500};

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Press Timing & Feedback")
                .setView(panel)
                .setNegativeButton("Done", (d, w) -> refreshAll())
                .create();

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            panel.removeAllViews();
            int curHold = MappingStore.getHoldMs(this);
            panel.addView(makeDialogRow("Press & Hold Duration", curHold + " ms (tap OK to cycle)", v -> {
                int idx = 0;
                for (int i = 0; i < holdOptions.length; i++) if (holdOptions[i] == curHold) idx = (i + 1) % holdOptions.length;
                MappingStore.setHoldMs(this, holdOptions[idx]);
                rebuild[0].run();
            }));
            int curDouble = MappingStore.getDoubleMs(this);
            panel.addView(makeDialogRow("Double Press Window", curDouble + " ms (tap OK to cycle)", v -> {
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
        EditText input = new EditText(this);
        input.setText(draft.label);
        input.setTextColor(TEXT_MAIN);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Rename Button")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String s = input.getText().toString().trim();
                    if (!s.isEmpty()) {
                        draft.label = s;
                        onSaved.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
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

    private TextView makePillButton(String text, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(TEXT_MAIN);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        tv.setBackground(makeCardSelector());
        tv.setOnClickListener(click);
        return tv;
    }

    private TextView makeActionPill(String text, int accentBg, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(accentBg == ACCENT ? Color.parseColor("#0A0C12") : TEXT_MAIN);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setPadding(dp(16), dp(9), dp(16), dp(9));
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

    private View makePickerItem(String label, Drawable icon, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(makeCardSelector());
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);
        row.setOnClickListener(click);

        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(28), dp(28));
            ilp.rightMargin = dp(12);
            iv.setLayoutParams(ilp);
            row.addView(iv);
        }

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(TEXT_MAIN);
        tv.setTextSize(14);
        row.addView(tv);
        return row;
    }

    private TextView makeSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(ACCENT);
        tv.setTextSize(11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(4), dp(10), dp(4), dp(6));
        return tv;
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
