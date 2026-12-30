// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

/** Layout and hit-testing for the death screen. */
public final class DeathScreen {
    public static final int BUTTON_WIDTH = 240;
    public static final int BUTTON_HEIGHT = 48;
    public static final int BUTTON_GAP = 16;

    private DeathScreen() { }

    public static float panelWidth() { return 380.0f; }
    public static float panelHeight() { return 270.0f; }
    public static float panelX(int width) { return (width - panelWidth()) / 2.0f; }
    public static float panelY(int height) { return (height - panelHeight()) / 2.0f; }
    public static float respawnX(int width) { return (width - BUTTON_WIDTH) / 2.0f; }
    public static float respawnY(int height) { return height / 2.0f - BUTTON_HEIGHT - BUTTON_GAP / 2.0f; }
    public static float quitX(int width) { return respawnX(width); }
    public static float quitY(int height) { return height / 2.0f + BUTTON_GAP / 2.0f; }
    public static boolean contains(float mouseX, float mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
