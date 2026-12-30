package dev.kopibox.pocket.world;

import com.badlogic.gdx.files.FileHandle;
import dev.kopibox.pocket.util.Logger;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public final class WorldMetadata {
    public static final String FILE_NAME = "world.meta";
    private static final int VERSION = 2;
    private static final int VERSION_WITHOUT_LAST_PLAYED = 1;

    private final String name;
    private final GameMode gameMode;
    private final boolean flat;
    private final long lastPlayed;

    public WorldMetadata(String name, GameMode gameMode, boolean flat) { this(name, gameMode, flat, 0L); }
    public WorldMetadata(String name, GameMode gameMode, boolean flat, long lastPlayed) {
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("World name must not be blank.");
        if (gameMode == null) throw new IllegalArgumentException("World game mode must not be null.");
        this.name = name; this.gameMode = gameMode; this.flat = flat; this.lastPlayed = Math.max(0L, lastPlayed);
    }
    public String name() { return name; }
    public GameMode gameMode() { return gameMode; }
    public boolean flat() { return flat; }
    public long lastPlayed() { return lastPlayed; }
    public WorldMetadata withLastPlayed(long timestamp) { return new WorldMetadata(name, gameMode, flat, timestamp); }

    public void save(FileHandle file) {
        try {
            file.parent().mkdirs();
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(file.write(false)))) {
                out.writeInt(VERSION);
                out.writeUTF(name);
                out.writeUTF(gameMode.name());
                out.writeBoolean(flat);
                out.writeLong(lastPlayed);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to save world metadata to " + file.path(), exception);
        }
    }

    public static WorldMetadata load(FileHandle file, String fallbackName) {
        if (file == null || !file.exists()) {
            return new WorldMetadata(fallbackName, GameMode.SURVIVAL, false);
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(file.read()))) {
            int version = in.readInt();
            if (version != VERSION && version != VERSION_WITHOUT_LAST_PLAYED) {
                Logger.warn("Unsupported world metadata version in {}, using defaults.", file.path());
                return new WorldMetadata(fallbackName, GameMode.SURVIVAL, false);
            }
            String name = in.readUTF();
            GameMode gameMode;
            try { gameMode = GameMode.valueOf(in.readUTF()); } catch (IllegalArgumentException e) { gameMode = GameMode.SURVIVAL; }
            boolean flat = in.readBoolean();
            long lastPlayed = version >= VERSION ? in.readLong() : 0L;
            return new WorldMetadata(name, gameMode, flat, lastPlayed);
        } catch (Exception exception) {
            Logger.warn("Failed to read world metadata from {}, using defaults.", file.path(), exception.toString());
            return new WorldMetadata(fallbackName, GameMode.SURVIVAL, false);
        }
    }
}