// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

/**
 * Layout and hit-testing for the pause menu.
 */
public final class PauseMenu {

    public static final int BUTTON_WIDTH = 240;
    public static final int BUTTON_HEIGHT = 48;
    public static final int BUTTON_GAP = 16;

    private PauseMenu() {
    }

    public static float panelWidth() {
        return 360.0f;
    }

    public static float panelHeight() {
        return 340.0f;
    }

    public static float panelX(int windowWidth) {
        return (windowWidth - panelWidth()) / 2.0f;
    }

    public static float panelY(int windowHeight) {
        return (windowHeight - panelHeight()) / 2.0f;
    }

    public static float resumeX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float resumeY(int windowHeight) {
        return windowHeight / 2.0f - (BUTTON_HEIGHT * 2.0f) - (BUTTON_GAP * 1.5f);
    }

    public static float settingsX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float settingsY(int windowHeight) {
        return resumeY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static float lanX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float lanY(int windowHeight) {
        return settingsY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static float quitX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float quitY(int windowHeight) {
        return lanY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static boolean contains(float mouseX, float mouseY,
                                   float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width
                && mouseY >= y && mouseY < y + height;
    }
}
