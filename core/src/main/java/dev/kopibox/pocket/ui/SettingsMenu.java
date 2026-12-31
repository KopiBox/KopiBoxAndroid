// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

/**
 * Layout and hit-testing for the settings menu.
 */
public final class SettingsMenu {

    public static final int BUTTON_WIDTH = 280;
    public static final int BUTTON_HEIGHT = 48;
    public static final int VOLUME_BUTTON_WIDTH = 68;
    public static final int BUTTON_GAP = 14;
    public static final float PANEL_WIDTH = 420.0f;
    public static final float PANEL_HEIGHT = 300.0f;

    private SettingsMenu() {
    }

    public static float panelX(int windowWidth) {
        return (windowWidth - PANEL_WIDTH) / 2.0f;
    }

    public static float panelY(int windowHeight) {
        return (windowHeight - PANEL_HEIGHT) / 2.0f;
    }

    public static float buttonX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float volumeY(int windowHeight) {
        return panelY(windowHeight) + 88.0f;
    }

    public static float playerNameY(int windowHeight) {
        return volumeY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static float backY(int windowHeight) {
        return playerNameY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static boolean contains(float mouseX, float mouseY,
                                   float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width
                && mouseY >= y && mouseY < y + height;
    }
}
