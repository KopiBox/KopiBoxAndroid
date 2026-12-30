// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

/**
 * Layout and hit-testing for the title screen.
 */
public final class TitleScreen {

    public static final int BUTTON_WIDTH = 240;
    public static final int BUTTON_HEIGHT = 48;
    public static final int BUTTON_GAP = 16;

    private TitleScreen() {
    }

    public static float logoX(int windowWidth, float logoWidth) {
        return (windowWidth - logoWidth) / 2.0f;
    }

    public static float logoY(int windowHeight, float logoHeight) {
        // place logo in upper middle
        return windowHeight * 0.22f - logoHeight / 2.0f;
    }

    public static float newWorldX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float newWorldY(int windowHeight) {
        return windowHeight * 0.44f;
    }

    public static float loadWorldX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float loadWorldY(int windowHeight) {
        return newWorldY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static float joinLanX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float joinLanY(int windowHeight) {
        return loadWorldY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static float settingsX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float settingsY(int windowHeight) {
        return joinLanY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static float quitX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float quitY(int windowHeight) {
        return settingsY(windowHeight) + BUTTON_HEIGHT + BUTTON_GAP;
    }

    public static boolean contains(float mouseX, float mouseY,
                                   float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width
                && mouseY >= y && mouseY < y + height;
    }
}
