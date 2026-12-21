package com.dazmeg.tvpicturekey;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Intercepts the remote's input-source key (KEYCODE_GRAVE) before it reaches the foreground
 * app / TV player, consumes it, and asks the Xiaomi TV settings app to show its picture
 * settings popup instead.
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

    /** The remote's input-source button arrives as KEYCODE_GRAVE on MiTV remotes. */
    public static final int TRIGGER_KEYCODE = KeyEvent.KEYCODE_GRAVE;

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != TRIGGER_KEYCODE) {
            return false;
        }
        // Trigger once on the initial key-down, ignore auto-repeat.
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            showPictureSettings();
        }
        // Consume both DOWN and UP so the native "input source" action never fires.
        return true;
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
