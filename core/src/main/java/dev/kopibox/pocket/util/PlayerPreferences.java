// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import dev.kopibox.pocket.world.Player;

/**
 * Persists the local player's display name across sessions.
 *
 * <p>The name is used for singleplayer saves and for LAN multiplayer, where
 * the server rejects duplicate names. It follows the same 3-20 character
 * rules as the desktop client's {@code --username} flag.</p>
 */
public final class PlayerPreferences {

    private static final String FILE = "kopibox-pocket";
    private static final String KEY_NAME = "playerName";
    public static final String DEFAULT_NAME = "Player";

    private PlayerPreferences() {
    }

    /** @return the saved name, or {@link #DEFAULT_NAME} if none is valid */
    public static String loadName() {
        String name = preferences().getString(KEY_NAME, DEFAULT_NAME);
        return validName(name) ? name.trim() : DEFAULT_NAME;
    }

    /** Saves a trimmed, valid display name. */
    public static void saveName(String name) {
        if (!validName(name)) {
            throw new IllegalArgumentException("Player name must be 3 to 20 characters long.");
        }
        preferences().putString(KEY_NAME, name.trim()).flush();
    }

    /** @return whether {@code name} meets the player name length constraints */
    public static boolean validName(String name) {
        if (name == null) {
            return false;
        }
        String trimmed = name.trim();
        int length = trimmed.codePointCount(0, trimmed.length());
        return length >= Player.MIN_NAME_LENGTH && length <= Player.MAX_NAME_LENGTH;
    }

    private static Preferences preferences() {
        return Gdx.app.getPreferences(FILE);
    }
}
