package dev.kopibox.pocket.server;

import com.badlogic.gdx.files.FileHandle;
import dev.kopibox.pocket.util.Logger;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Stores operator permission levels per player name for a world/server. */
public final class OperatorStore {

    public static final int DEFAULT_OP_LEVEL = 4;
    private static final int VERSION = 1;
    private static final String FILE_NAME = "ops.dat";

    private final FileHandle file;
    private final ConcurrentHashMap<String, Integer> levels = new ConcurrentHashMap<>();

    public OperatorStore(FileHandle directory) {
        this.file = directory == null ? null : directory.child(FILE_NAME);
        load();
    }

    public int level(String name) {
        if (name == null) return 0;
        return levels.getOrDefault(key(name), 0);
    }

    public boolean isOp(String name) {
        return level(name) > 0;
    }

    public boolean can(String name, int requiredLevel) {
        return level(name) >= requiredLevel;
    }

    public void set(String name, int level) {
        if (name == null || name.trim().isEmpty() || file == null) return;
        int clamped = Math.max(1, Math.min(4, level));
        levels.put(key(name), clamped);
        save();
    }

    public boolean remove(String name) {
        if (name == null || file == null) return false;
        Integer removed = levels.remove(key(name));
        if (removed != null) {
            save();
            return true;
        }
        return false;
    }

    public Map<String, Integer> all() {
        return Collections.unmodifiableMap(new HashMap<>(levels));
    }

    private void load() {
        if (file == null || !file.exists()) return;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(file.read()))) {
            int version = in.readInt();
            if (version != VERSION) {
                Logger.warn("Unknown ops file version {} in {}", version, file.path());
                return;
            }
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                String name = in.readUTF();
                int level = in.readInt();
                if (name != null && !name.trim().isEmpty() && level > 0) {
                    levels.put(key(name), Math.max(1, Math.min(4, level)));
                }
            }
        } catch (IOException exception) {
            Logger.warn("Failed to load ops from " + file.path(), exception);
        }
    }

    private synchronized void save() {
        if (file == null) return;
        try {
            file.parent().mkdirs();
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(file.write(false)))) {
                out.writeInt(VERSION);
                out.writeInt(levels.size());
                for (Map.Entry<String, Integer> entry : levels.entrySet()) {
                    out.writeUTF(entry.getKey());
                    out.writeInt(entry.getValue());
                }
            }
        } catch (IOException exception) {
            Logger.warn("Failed to save ops to " + file.path(), exception);
        }
    }

    private static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }
}
