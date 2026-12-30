// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

import dev.kopibox.pocket.world.GameMode;

/**
 * Layout, hit-testing, and input state for the new world screen.
 */
public final class NewWorldScreen {

    /** The longest world name the text field accepts. */
    public static final int MAX_NAME_LENGTH = 24;

    public static final float PANEL_WIDTH = 460.0f;
    public static final float PANEL_HEIGHT = 400.0f;
    /** Distance between the panel edge and the content. */
    public static final int INSET = 30;

    public static final int FIELD_WIDTH = (int) (PANEL_WIDTH - INSET * 2);
    public static final int FIELD_HEIGHT = 40;
    public static final int OPTION_GAP = 12;
    /** Width of one half-width button, such as a game mode option. */
    public static final int OPTION_WIDTH = (FIELD_WIDTH - OPTION_GAP) / 2;
    public static final int OPTION_HEIGHT = 40;
    public static final int ACTION_HEIGHT = 44;

    // Vertical positions, relative to the top of the panel.
    public static final int NAME_LABEL_Y = 64;
    public static final int NAME_FIELD_Y = 84;
    public static final int MODE_LABEL_Y = 148;
    public static final int MODE_OPTION_Y = 168;
    public static final int TERRAIN_LABEL_Y = 232;
    public static final int TERRAIN_OPTION_Y = 252;
    public static final int ACTION_Y = 324;

    private final StringBuilder name = new StringBuilder();
    private GameMode gameMode = GameMode.SURVIVAL;
    private boolean flat;
    private boolean nameFocused = true;

    /** Appends typed characters the text field accepts. */
    public void append(String text) {
        for (int index = 0; index < text.length() && name.length() < MAX_NAME_LENGTH; index++) {
            char character = text.charAt(index);
            if (isAllowed(character)) {
                name.append(character);
            }
        }
    }

    /** Removes the last character of the world name. */
    public void backspace() {
        if (name.length() > 0) {
            name.deleteCharAt(name.length() - 1);
        }
    }

    /** Clears the world name typed so far. */
    public void clear() {
        name.setLength(0);
    }

    /** @return the world name typed so far */
    public String name() {
        return name.toString();
    }

    /** @return the selected default game mode */
    public GameMode gameMode() {
        return gameMode;
    }

    public void setGameMode(GameMode gameMode) {
        this.gameMode = gameMode;
    }

    /** @return whether the world is generated flat instead of with terrain */
    public boolean flat() {
        return flat;
    }

    public void setFlat(boolean flat) {
        this.flat = flat;
    }

    /** @return whether the world name field is active for typing */
    public boolean isNameFocused() {
        return nameFocused;
    }

    public void setNameFocused(boolean nameFocused) {
        this.nameFocused = nameFocused;
    }

    /** Only characters the bitmap font can draw are accepted in names. */
    private static boolean isAllowed(char character) {
        return character == ' ' || character == '-' || character == '_'
                || (character >= '0' && character <= '9')
                || (character >= 'A' && character <= 'Z')
                || (character >= 'a' && character <= 'z');
    }

    public static float panelX(int windowWidth) {
        return (windowWidth - PANEL_WIDTH) / 2.0f;
    }

    public static float panelY(int windowHeight) {
        return (windowHeight - PANEL_HEIGHT) / 2.0f;
    }

    public static float nameFieldX(int windowWidth) {
        return panelX(windowWidth) + INSET;
    }

    public static float nameFieldY(int windowHeight) {
        return panelY(windowHeight) + NAME_FIELD_Y;
    }

    public static float survivalX(int windowWidth) {
        return panelX(windowWidth) + INSET;
    }

    public static float buildingX(int windowWidth) {
        return survivalX(windowWidth) + OPTION_WIDTH + OPTION_GAP;
    }

    public static float modeY(int windowHeight) {
        return panelY(windowHeight) + MODE_OPTION_Y;
    }

    public static float terrainX(int windowWidth) {
        return survivalX(windowWidth);
    }

    public static float flatX(int windowWidth) {
        return buildingX(windowWidth);
    }

    public static float terrainY(int windowHeight) {
        return panelY(windowHeight) + TERRAIN_OPTION_Y;
    }

    public static float createX(int windowWidth) {
        return panelX(windowWidth) + INSET;
    }

    public static float backX(int windowWidth) {
        return createX(windowWidth) + OPTION_WIDTH + OPTION_GAP;
    }

    public static float actionY(int windowHeight) {
        return panelY(windowHeight) + ACTION_Y;
    }

    public static boolean contains(float mouseX, float mouseY,
                                   float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width
                && mouseY >= y && mouseY < y + height;
    }
}
