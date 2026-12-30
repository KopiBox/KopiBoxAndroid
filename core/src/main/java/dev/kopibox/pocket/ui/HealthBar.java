// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

/**
 * Layout for the player's health hearts.
 */
public final class HealthBar {

    public static final int MAX_HEARTS = 10;
    public static final int HEART_SCALE = 2;
    public static final int HEART_TEXTURE_SIZE = 13;
    public static final int HEART_SIZE = HEART_TEXTURE_SIZE * HEART_SCALE;
    public static final int HEART_GAP = 4;
    public static final int HOTBAR_GAP = 8;

    private HealthBar() {
    }

    public static float totalWidth() {
        return MAX_HEARTS * HEART_SIZE + (MAX_HEARTS - 1) * HEART_GAP;
    }

    public static float startX(int windowWidth) {
        return 8.0f;
    }

    public static float startY(int windowHeight) {
        return 8.0f;
    }

    public static boolean isValidHeart(int index) {
        return index >= 0 && index < MAX_HEARTS;
    }
}
