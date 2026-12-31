// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.android;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import dev.kopibox.pocket.util.Haptics;

/**
 * Vibrates for haptic feedback, when the device supports it. Requests are
 * silently ignored on devices without a vibrator.
 */
public final class AndroidHaptics implements Haptics {

    private final Vibrator vibrator;

    @SuppressWarnings("deprecation") // Context.VIBRATOR_SERVICE is used only below API 31.
    public AndroidHaptics(Context context) {
        Vibrator found = null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager manager = context.getSystemService(VibratorManager.class);
                if (manager != null) {
                    found = manager.getDefaultVibrator();
                }
            } else {
                found = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            }
        } catch (RuntimeException ignored) {
            // No vibrator service on this device; feedback stays disabled.
        }
        vibrator = found;
    }

    @Override
    @SuppressWarnings("deprecation") // Vibrator.vibrate(long) is used only below API 26.
    public void buzz(int milliseconds) {
        if (vibrator == null || milliseconds <= 0) {
            return;
        }
        try {
            if (!vibrator.hasVibrator()) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(
                        milliseconds, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(milliseconds);
            }
        } catch (RuntimeException ignored) {
            // OEM AppOps or binder failures must never crash the game thread.
        }
    }
}
