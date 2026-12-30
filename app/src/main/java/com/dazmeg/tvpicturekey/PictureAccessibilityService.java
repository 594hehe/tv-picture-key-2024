package com.dazmeg.tvpicturekey;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

/**
 * Intercepts the remote's voice key (KEY_F5) before it reaches the foreground app / system
 * handler, consumes it, and asks the Xiaomi TV settings app to show its picture settings popup
 * instead.
 *
 * On the tested MiTV remote, the voice button arrives as KEYCODE_F5 (135).
 *
 * The popup is opened with the system broadcast
 * {@code com.xiaomi.mitv.settings.DISPLAY_SETTINGS_POPUP}, which is handled by
 * {@code com.xiaomi.mitv.settings/.SettingsBroadcastReceiver} (exported, no permission needed).
 *
 * Launcher workaround ("launcher protection"):
 * While any accessibility service requests key filtering, Android re-injects every key that
 * the service does not consume. On the MiTV launcher the key-up of the re-injected key is
 * processed ~300 ms late, so the system key-repeat fires 1-3 extra D-pad events and the
 * launcher moves focus multiple times per press. To avoid that, key filtering is temporarily
 * disabled while the MiTV launcher is in the foreground (the voice key then behaves
 * natively there) and re-enabled as soon as another app or HDMI input is in front.
 */
public class PictureAccessibilityService extends AccessibilityService {

    private static final String TAG = "TvPictureKey";

    public static final String SETTINGS_PACKAGE = "com.xiaomi.mitv.settings";
    public static final String ACTION_SHOW_PICTURE_SETTINGS =
            "com.xiaomi.mitv.settings.DISPLAY_SETTINGS_POPUP";
    public static final String ACTION_DISMISS_PICTURE_SETTINGS =
            "com.xiaomi.mitv.settings.DISPLAY_SETTINGS_POPUP_DISMISS";

    /** Xiaomi TV launcher package. */
    private static final String LAUNCHER_PACKAGE = "com.mitv.tvhome";

    public static final String PREFS_NAME = "settings";
    public static final String PREF_LAUNCHER_PROTECT = "launcher_protect";

    /**
     * 语音键：实测 getevent 输出为 KEY_F5，
     * 对应 Android KeyEvent.KEYCODE_F5，数值 135。
     */
    public static final int TRIGGER_KEYCODE_VOICE = KeyEvent.KEYCODE_F5;

    /*
     * 如果以后还想保留输入源键作为备用触发键，可以取消下面两行注释，
     * 并在 isTriggerKey() 里一起判断：
     *
     * public static final int TRIGGER_KEYCODE_VENDOR = 317;
     * public static final int TRIGGER_KEYCODE_STANDARD = KeyEvent.KEYCODE_GRAVE;
     */

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        // Apply the right filter state for whatever is in the foreground right now.
        applyFilterForPackage(getForegroundPackage());
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence pkg = event.getPackageName();
        if (pkg != null) {
            applyFilterForPackage(pkg.toString());
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (!isTriggerKey(keyCode)) {
            return false;
        }

        // Trigger once on the initial key-down, ignore auto-repeat.
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            Log.i(TAG, "Trigger key keyCode=" + keyCode
                    + " scanCode=" + event.getScanCode()
                    + " deviceId=" + event.getDeviceId());
            showPictureSettings();
        }

        // Consume both DOWN and UP so the native voice-assistant action never fires.
        return true;
    }

    private static boolean isTriggerKey(int keyCode) {
        return keyCode == TRIGGER_KEYCODE_VOICE;
        // 如需同时保留输入源键备用，可改成：
        // return keyCode == TRIGGER_KEYCODE_VOICE
        //         || keyCode == TRIGGER_KEYCODE_VENDOR
        //         || keyCode == TRIGGER_KEYCODE_STANDARD;
    }

    private void applyFilterForPackage(String packageName) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean protectLauncher = prefs.getBoolean(PREF_LAUNCHER_PROTECT, true);
        boolean wantFilter = !(protectLauncher && LAUNCHER_PACKAGE.equals(packageName));
        setKeyFilterEnabled(wantFilter);
    }

    private void setKeyFilterEnabled(boolean enabled) {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) {
            return;
        }

        boolean currentlyEnabled =
                (info.flags & AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0;

        if (currentlyEnabled == enabled) {
            return;
        }

        int flags = info.flags;
        if (enabled) {
            flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        } else {
            flags &= ~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        }

        info.flags = flags;
        setServiceInfo(info);
        Log.i(TAG, "Key filter " + (enabled ? "enabled" : "disabled (launcher protection)"));
    }

    private String getForegroundPackage() {
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo window : windows) {
                    if (window.isFocused() && window.getRoot() != null) {
                        CharSequence pkg = window.getRoot().getPackageName();
                        if (pkg != null) {
                            return pkg.toString();
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "getForegroundPackage failed", e);
        }
        return null;
    }

    private void showPictureSettings() {
        try {
            Intent intent = new Intent(ACTION_SHOW_PICTURE_SETTINGS);
            intent.setPackage(SETTINGS_PACKAGE);
            sendBroadcast(intent);
            Log.i(TAG, "Sent " + ACTION_SHOW_PICTURE_SETTINGS);
        } catch (Exception e) {
            Log.e(TAG, "Failed to open picture settings", e);
        }
    }

    @Override
    public void onInterrupt() {
        // Nothing to clean up.
    }
}
