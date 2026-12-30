// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.android;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import dev.kopibox.pocket.util.Haptics;

/**
 * Vibrates for haptic feedback, when the device supports it. Requests are
 * silently ignored on devices without a vibrator.
 */
public final class AndroidHaptics implements Haptics {

    private final Vibrator vibrator;

    public AndroidHaptics(Context context) {
        Vibrator found = null;
        try {
            found = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        } catch (RuntimeException ignored) {
            // No vibrator service on this device; feedback stays disabled.
        }
        vibrator = found;
    }

    @Override
    public void buzz(int milliseconds) {
        if (vibrator == null || milliseconds <= 0 || !vibrator.hasVibrator()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(
                    milliseconds, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            vibrator.vibrate(milliseconds);
        }
    }
}
