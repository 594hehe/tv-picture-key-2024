package com.dazmeg.tvpicturekey;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Intercepts the remote's input-source key before it reaches the foreground app / system TV
 * handler, consumes it, and asks the Xiaomi TV settings app to show its picture settings popup
 * instead.
 *
 * On MiTV remotes (Bluetooth remote, vendor 2717 / product 32b8) the input-source button
 * arrives as vendor keycode 317 (kernel scancode 41, KEY_GRAVE). {@link KeyEvent#KEYCODE_GRAVE}
 * is kept as a fallback for remotes / IR receivers that map it to the standard keycode.
 *
 * The popup is opened with the system broadcast
 * {@code com.xiaomi.mitv.settings.DISPLAY_SETTINGS_POPUP}, which is handled by
 * {@code com.xiaomi.mitv.settings/.SettingsBroadcastReceiver} (exported, no permission needed).
 */
public class PictureAccessibilityService extends AccessibilityService {

    private static final String TAG = "TvPictureKey";

    public static final String SETTINGS_PACKAGE = "com.xiaomi.mitv.settings";
    public static final String ACTION_SHOW_PICTURE_SETTINGS =
            "com.xiaomi.mitv.settings.DISPLAY_SETTINGS_POPUP";
    public static final String ACTION_DISMISS_PICTURE_SETTINGS =
            "com.xiaomi.mitv.settings.DISPLAY_SETTINGS_POPUP_DISMISS";

    /** Vendor keycode emitted by the MiTV Bluetooth remote's input-source button. */
    public static final int TRIGGER_KEYCODE_VENDOR = 317;
    /** Fallback for remotes that report the standard KEYCODE_GRAVE. */
    public static final int TRIGGER_KEYCODE_STANDARD = KeyEvent.KEYCODE_GRAVE;

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (!isTriggerKey(keyCode)) {
            return false;
        }
        // Trigger once on the initial key-down, ignore auto-repeat.
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            Log.i(TAG, "Trigger key keyCode=" + keyCode + " scanCode=" + event.getScanCode()
                    + " deviceId=" + event.getDeviceId());
            showPictureSettings();
        }
        // Consume both DOWN and UP so the native "switch input source" action never fires.
        return true;
    }

    private static boolean isTriggerKey(int keyCode) {
        return keyCode == TRIGGER_KEYCODE_VENDOR || keyCode == TRIGGER_KEYCODE_STANDARD;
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
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Not used: this service only filters key events.
    }

    @Override
    public void onInterrupt() {
        // Nothing to clean up.
    }
}
