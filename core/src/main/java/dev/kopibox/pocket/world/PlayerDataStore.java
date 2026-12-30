package dev.kopibox.pocket.world;

import com.badlogic.gdx.files.FileHandle;
import dev.kopibox.pocket.util.Logger;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class PlayerDataStore {
    public static final String PLAYER_DATA_FOLDER = "player-data";
    private static final int VERSION = 2;
    private static final int LEGACY_VERSION = 1;
    private PlayerDataStore() {}

    public static FileHandle directory(FileHandle worldDirectory) {
        return worldDirectory.child(PLAYER_DATA_FOLDER);
    }
    public static FileHandle file(FileHandle worldDirectory, String name) {
        return directory(worldDirectory).child(safeFileName(name) + ".dat");
    }

    public static void save(FileHandle worldDirectory, PlayerData data) {
        if (worldDirectory == null || data == null) return;
        FileHandle fh = file(worldDirectory, data.name());
        try {
            fh.parent().mkdirs();
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(fh.write(false)))) {
                out.writeInt(VERSION);
                write(out, data);
            }
        } catch (Exception exception) {
            Logger.warn("Failed to save player data to {}", fh.path(), exception.toString());
        }
    }

    public static PlayerData load(FileHandle worldDirectory, String name, PlayerData fallback) {
        if (worldDirectory == null) return fallback;
        FileHandle fh = file(worldDirectory, name);
        if (fh.exists()) {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(fh.read()))) {
                int version = in.readInt();
                if (version == VERSION) return read(in, name);
                Logger.warn("Unknown player data version {} in {}", version, fh.path());
            } catch (Exception exception) {
                Logger.warn("Failed to load player data from {}", fh.path(), exception.toString());
            }
        }
        FileHandle legacy = worldDirectory.child(WorldStore.PLAYER_FILE_NAME);
        if (legacy.exists()) {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(legacy.read()))) {
                if (in.readInt() == LEGACY_VERSION) {
                    PlayerData data = readLegacy(in, name);
                    save(worldDirectory, data);
                    return data;
                }
            } catch (Exception exception) {
                Logger.warn("Failed to migrate legacy player data from {}", legacy.path(), exception.toString());
            }
        }
        return fallback;
    }

    public static void write(DataOutput out, PlayerData data) throws IOException {
        out.writeUTF(data.name());
        out.writeFloat(data.x());
        out.writeFloat(data.y());
        out.writeInt(data.health());
        out.writeUTF(data.gameMode().name());
        out.writeInt(data.hotbar().size());
        for (PlayerData.Slot slot : data.hotbar()) writeSlot(out, slot);
        out.writeInt(data.inventory().size());
        for (PlayerData.Slot slot : data.inventory()) writeSlot(out, slot);
    }

    public static PlayerData read(DataInput in, String defaultName) throws IOException {
        String name = in.readUTF();
        if (name.isEmpty()) name = defaultName;
        float x = in.readFloat();
        float y = in.readFloat();
        int health = in.readInt();
        GameMode gameMode = readGameMode(in.readUTF());
        int hotbarSize = in.readInt();
        if (hotbarSize < 0 || hotbarSize > 64) throw new IOException("Invalid hotbar size: " + hotbarSize);
        List<PlayerData.Slot> hotbar = new ArrayList<>(hotbarSize);
        for (int index = 0; index < hotbarSize; index++) hotbar.add(readSlot(in));
        int inventorySize = in.readInt();
        if (inventorySize < 0 || inventorySize > 256) throw new IOException("Invalid inventory size: " + inventorySize);
        List<PlayerData.Slot> inventory = new ArrayList<>(inventorySize);
        for (int index = 0; index < inventorySize; index++) inventory.add(readSlot(in));
        return new PlayerData(name, x, y, health, gameMode, hotbar, inventory);
    }

    private static PlayerData readLegacy(DataInputStream in, String name) throws IOException {
        float x = in.readFloat();
        float y = in.readFloat();
        int health = in.readInt();
        GameMode gameMode = readGameMode(in.readUTF());
        int hotbarSize = in.readInt();
        List<PlayerData.Slot> hotbar = new ArrayList<>(hotbarSize);
        for (int index = 0; index < hotbarSize; index++) {
            BlockType type = readBlockType(in.readUTF());
            int count = in.readInt();
            hotbar.add(new PlayerData.Slot(type, count));
        }
        int inventorySize = in.readInt();
        List<PlayerData.Slot> inventory = new ArrayList<>(inventorySize);
        for (int index = 0; index < inventorySize; index++) {
            boolean present = in.readBoolean();
            BlockType type = present ? readBlockType(in.readUTF()) : null;
            int count = in.readInt();
            inventory.add(new PlayerData.Slot(type, count));
        }
        return new PlayerData(name, x, y, health, gameMode, hotbar, inventory);
    }

    private static void writeSlot(DataOutput out, PlayerData.Slot slot) throws IOException {
        out.writeUTF(slot == null ? "" : slot.item());
        out.writeInt(slot == null ? 0 : slot.count());
    }
    private static PlayerData.Slot readSlot(DataInput in) throws IOException {
        String item = in.readUTF();
        int count = in.readInt();
        return new PlayerData.Slot(readBlockType(item), count);
    }
    private static GameMode readGameMode(String value) {
        try { return GameMode.valueOf(value); } catch (Exception e) { return GameMode.SURVIVAL; }
    }
    private static BlockType readBlockType(String value) {
        try { return BlockType.valueOf(value); } catch (Exception e) { return null; }
    }
    private static String safeFileName(String name) {
        String value = name == null ? "" : name.trim();
        StringBuilder safe = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            boolean allowed = Character.isLetterOrDigit(character) || character == '_' || character == '-' || character == '.';
            safe.append(allowed ? character : '_');
        }
        String fileName = safe.toString();
        if (fileName.isEmpty() || fileName.equals(".") || fileName.equals("..")) return "Player";
        return fileName;
    }
}