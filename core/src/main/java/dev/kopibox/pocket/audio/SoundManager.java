// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.Disposable;
import dev.kopibox.pocket.util.Logger;

import java.util.EnumMap;
import java.util.Map;

/**
 * Plays the game's Ogg Vorbis sound effects through LibGDX's audio backend
 * (OpenSL ES / AAudio on Android).
 *
 * <p>Ported from the desktop OpenAL sound manager: sounds are loaded once at
 * startup as {@link com.badlogic.gdx.audio.Sound} instances, which handle
 * overlapping playback themselves, and a master volume scales each sound's
 * gain. If audio is unavailable, play requests are silently ignored.</p>
 */
public final class SoundManager implements Disposable {

    private final Map<Sound, com.badlogic.gdx.audio.Sound> sounds = new EnumMap<>(Sound.class);
    private int volumePercent = 100;
    private boolean enabled;
    private boolean disposed;

    /** Loads all bundled sound effects. */
    public SoundManager() {
        Logger.info("Initializing audio...");
        try {
            for (Sound sound : Sound.values()) {
                com.badlogic.gdx.audio.Sound loaded =
                        Gdx.audio.newSound(Gdx.files.internal(sound.resourcePath()));
                sounds.put(sound, loaded);
            }
            enabled = true;
            Logger.debug("Audio ready with {} sounds.", sounds.size());
        } catch (RuntimeException | LinkageError exception) {
            Logger.warn("Audio initialization failed ({}); sound is disabled.", exception.getMessage());
            enabled = false;
        }
    }

    /**
     * Returns whether sound playback is available.
     *
     * @return {@code true} when sounds were loaded successfully
     */
    public boolean isEnabled() {
        return enabled;
    }

    /** Plays the jump sound effect. */
    public void playJump() {
        play(Sound.JUMP);
    }

    /** Plays the hurt sound effect. */
    public void playHurt() {
        play(Sound.HURT);
    }

    /** Plays the block place sound effect. */
    public void playPlace() {
        play(Sound.PLACE);
    }

    /** Plays the block break sound effect. */
    public void playBreak() {
        play(Sound.BREAK);
    }

    public int volumePercent() {
        return volumePercent;
    }

    public void setVolumePercent(int volumePercent) {
        this.volumePercent = Math.max(0, Math.min(100, volumePercent));
    }

    public void changeVolume(int delta) {
        setVolumePercent(volumePercent + delta);
    }

    /**
     * Plays a sound effect. Requests are ignored when audio is unavailable or
     * muted.
     *
     * @param sound the sound to play
     */
    public void play(Sound sound) {
        if (!enabled || disposed || sound == null || volumePercent <= 0) {
            return;
        }
        com.badlogic.gdx.audio.Sound loaded = sounds.get(sound);
        if (loaded != null) {
            loaded.play(sound.gain() * (volumePercent / 100.0f));
        }
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        enabled = false;
        for (com.badlogic.gdx.audio.Sound sound : sounds.values()) {
            sound.dispose();
        }
        sounds.clear();
        Logger.debug("Audio disposed.");
    }
}
