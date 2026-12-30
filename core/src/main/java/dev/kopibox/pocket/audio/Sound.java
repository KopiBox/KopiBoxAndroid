// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.audio;

/**
 * A sound effect shipped with the game. Paths are relative to the app's
 * assets folder (loaded with {@code Gdx.files.internal}).
 */
public enum Sound {

    JUMP("sound/jump.ogg", 0.55f),
    HURT("sound/hurt.ogg", 0.75f),
    PLACE("sound/place.ogg", 0.45f),
    BREAK("sound/break.ogg", 0.55f);

    private final String resourcePath;
    private final float gain;

    Sound(String resourcePath, float gain) {
        this.resourcePath = resourcePath;
        this.gain = gain;
    }

    /**
     * Returns the internal file location of the Ogg Vorbis file.
     *
     * @return the asset path
     */
    public String resourcePath() {
        return resourcePath;
    }

    /**
     * Returns the playback volume for this sound.
     *
     * @return gain in the range {@code 0.0..1.0}
     */
    public float gain() {
        return gain;
    }
}
