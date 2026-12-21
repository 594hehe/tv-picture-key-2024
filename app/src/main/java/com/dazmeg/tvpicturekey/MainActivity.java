package com.dazmeg.tvpicturekey;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Simple TV-friendly status / setup screen. All views are built in code so the project needs
 * no AndroidX / support libraries.
 */
public class MainActivity extends Activity {

    private static final String TAG = "TvPictureKey";

    private TextView statusView;
    private Button launcherProtectButton;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int pad = dp(40);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.parseColor("#101418"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(Color.WHITE);
        title.setTextSize(34);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        statusView = new TextView(this);
        statusView.setTextSize(22);
        statusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(20);
        root.addView(statusView, statusLp);

        TextView desc = new TextView(this);
        desc.setText(R.string.main_description);
        desc.setTextColor(Color.parseColor("#B8C4CE"));
        desc.setTextSize(18);
        desc.setLineSpacing(dp(4), 1f);
        desc.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(dp(820),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = dp(24);
        root.addView(desc, descLp);

        Button openSettings = makeButton(R.string.btn_open_accessibility, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAccessibilitySettings();
            }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(dp(520),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.topMargin = dp(32);
        root.addView(openSettings, lp1);

        launcherProtectButton = makeButton(R.string.btn_launcher_protect_on,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleLauncherProtect();
                    }
                });
        LinearLayout.LayoutParams lpToggle = new LinearLayout.LayoutParams(dp(520),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpToggle.topMargin = dp(18);
        root.addView(launcherProtectButton, lpToggle);

        Button testShow = makeButton(R.string.btn_test_show, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendSettingsBroadcast(PictureAccessibilityService.ACTION_SHOW_PICTURE_SETTINGS);
            }
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(dp(520),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = dp(18);
        root.addView(testShow, lp2);

        Button testDismiss = makeButton(R.string.btn_test_dismiss, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendSettingsBroadcast(PictureAccessibilityService.ACTION_DISMISS_PICTURE_SETTINGS);
            }
        });
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(dp(520),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = dp(18);
        root.addView(testDismiss, lp3);

        TextView hint = new TextView(this);
        hint.setText(R.string.main_hint);
        hint.setTextColor(Color.parseColor("#7F8B96"));
        hint.setTextSize(15);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(dp(820),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(26);
        root.addView(hint, hintLp);

        setContentView(scroll);
        openSettings.requestFocus();
        updateLauncherProtectLabel();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // After the TV was powered off, Xiaomi's sleep cleanup force-stops third-party apps,
        // which makes Android drop their accessibility services. If we are allowed to write
        // secure settings (one-time `pm grant`), re-enable ourselves automatically.
        boolean reEnabled = ensureServiceEnabled();
        refreshStatus();
        if (reEnabled) {
            Toast.makeText(this, R.string.toast_auto_enabled, Toast.LENGTH_SHORT).show();
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    refreshStatus();
                }
            }, 800);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void refreshStatus() {
        boolean enabled = isServiceEnabled();
        statusView.setText(enabled ? R.string.status_enabled : R.string.status_disabled);
        statusView.setTextColor(enabled ? Color.parseColor("#6BE39A") : Color.parseColor("#FFB454"));
    }

    private boolean isServiceEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null || enabled.isEmpty()) {
            return false;
        }
        ComponentName me = new ComponentName(this, PictureAccessibilityService.class);
        for (String entry : enabled.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(entry);
            if (me.equals(cn)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return true if the service was disabled and has just been re-enabled programmatically.
     */
    private boolean ensureServiceEnabled() {
        if (isServiceEnabled()) {
            return false;
        }
        try {
            ComponentName me = new ComponentName(this, PictureAccessibilityService.class);
            String current = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            StringBuilder sb = new StringBuilder();
            if (current != null && !current.isEmpty()) {
                for (String entry : current.split(":")) {
                    if (entry.isEmpty()) {
                        continue;
                    }
                    ComponentName cn = ComponentName.unflattenFromString(entry);
                    if (me.equals(cn)) {
                        continue;
                    }
                    if (sb.length() > 0) {
                        sb.append(':');
                    }
                    sb.append(cn != null ? cn.flattenToString() : entry);
                }
            }
            if (sb.length() > 0) {
                sb.append(':');
            }
            sb.append(me.flattenToString());
            Settings.Secure.putString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, sb.toString());
            Settings.Secure.putInt(getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            Log.i(TAG, "Accessibility service re-enabled programmatically");
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Auto enable failed (WRITE_SECURE_SETTINGS not granted?)", e);
            return false;
        }
    }

    private void toggleLauncherProtect() {
        SharedPreferences prefs = getSharedPreferences(
                PictureAccessibilityService.PREFS_NAME, Context.MODE_PRIVATE);
        boolean current = prefs.getBoolean(PictureAccessibilityService.PREF_LAUNCHER_PROTECT, true);
        prefs.edit().putBoolean(PictureAccessibilityService.PREF_LAUNCHER_PROTECT, !current).apply();
        updateLauncherProtectLabel();
    }

    private void updateLauncherProtectLabel() {
        SharedPreferences prefs = getSharedPreferences(
                PictureAccessibilityService.PREFS_NAME, Context.MODE_PRIVATE);
        boolean on = prefs.getBoolean(PictureAccessibilityService.PREF_LAUNCHER_PROTECT, true);
        launcherProtectButton.setText(on
                ? R.string.btn_launcher_protect_on : R.string.btn_launcher_protect_off);
    }

    private void openAccessibilitySettings() {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (Exception e) {
            // Some TV firmwares do not expose the accessibility settings entry directly.
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) {
                // Nothing else we can do.
            }
        }
    }

    private void sendSettingsBroadcast(String action) {
        Intent intent = new Intent(action);
        intent.setPackage(PictureAccessibilityService.SETTINGS_PACKAGE);
        sendBroadcast(intent);
    }

    private Button makeButton(int textRes, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(textRes);
        button.setTextColor(Color.WHITE);
        button.setTextSize(19);
        button.setAllCaps(false);
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        button.setBackground(makeButtonBackground());
        button.setPadding(dp(24), dp(14), dp(24), dp(14));
        button.setOnClickListener(listener);
        return button;
    }

    private StateListDrawable makeButtonBackground() {
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor("#1F2A33"));
        normal.setCornerRadius(dp(12));
        normal.setStroke(dp(2), Color.parseColor("#2E3D4A"));

        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.parseColor("#2B6CB0"));
        focused.setCornerRadius(dp(12));
        focused.setStroke(dp(3), Color.parseColor("#8CC4FF"));

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{android.R.attr.state_pressed}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
