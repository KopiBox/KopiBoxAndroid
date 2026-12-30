// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.util;

/**
 * Haptic (vibration) feedback for touch devices.
 *
 * <p>Defined in the core module so game code can trigger feedback without
 * depending on Android; each platform supplies an implementation. The
 * default instance does nothing.</p>
 */
public interface Haptics {

    /** Vibrates for the given duration, if the device supports it. */
    void buzz(int milliseconds);

    /** A no-op implementation used on platforms without vibration. */
    Haptics NONE = milliseconds -> {
    };
}
