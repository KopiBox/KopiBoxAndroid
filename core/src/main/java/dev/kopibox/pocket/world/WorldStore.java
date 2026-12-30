package dev.kopibox.pocket.world;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import dev.kopibox.pocket.util.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class WorldStore {
    public static final String WORLDS_FOLDER = "worlds";
    public static final String WORLD_FILE_NAME = "world.dat";
    public static final String PLAYER_FILE_NAME = "player.dat";
    private WorldStore() {}

    public static final class WorldEntry {
        private final WorldMetadata metadata;
        private final FileHandle directory;
        WorldEntry(WorldMetadata metadata, FileHandle directory) { this.metadata = metadata; this.directory = directory; }
        public String name() { return metadata.name(); }
        public WorldMetadata metadata() { return metadata; }
        public long lastPlayed() { return metadata.lastPlayed(); }
        public FileHandle directory() { return directory; }
        public FileHandle worldFile() { return directory.child(WORLD_FILE_NAME); }
        public FileHandle playerFile() { return directory.child(PLAYER_FILE_NAME); }
        public FileHandle metadataFile() { return directory.child(WorldMetadata.FILE_NAME); }
    }

    public static FileHandle worldsFolder() { return Gdx.files.local(WORLDS_FOLDER); }

    public static List<WorldEntry> listWorlds() {
        List<WorldEntry> worlds = new ArrayList<>();
        FileHandle root = worldsFolder();
        if (root.exists() && root.isDirectory()) {
            for (FileHandle directory : root.list()) {
                if (directory == null || !directory.isDirectory()) continue;
                boolean hasWorldFile = directory.child(WORLD_FILE_NAME).exists();
                boolean hasMetadata = directory.child(WorldMetadata.FILE_NAME).exists();
                if (!hasWorldFile && !hasMetadata) continue;
                worlds.add(entryFor(directory));
            }
            FileHandle legacyFile = root.child(WORLD_FILE_NAME);
            if (legacyFile.exists()) worlds.add(entryFor(root));
        }
        worlds.sort(Comparator.comparing(WorldEntry::name, String.CASE_INSENSITIVE_ORDER));
        return worlds;
    }

    public static WorldEntry createWorld(String displayName, GameMode gameMode, boolean flat) {
        String name = displayName == null ? "" : displayName.trim();
        if (name.trim().isEmpty()) name = "New World";
        WorldMetadata metadata = new WorldMetadata(name, gameMode, flat);
        FileHandle root = worldsFolder();
        String slug = folderNameFor(name);
        FileHandle directory = root.child(slug);
        int suffix = 2;
        while (directory.exists()) { directory = root.child(slug + "-" + suffix); suffix++; }
        metadata.save(directory.child(WorldMetadata.FILE_NAME));
        Logger.info("Created world '{}' in {}.", name, directory.path());
        return new WorldEntry(metadata, directory);
    }

    public static void markPlayed(WorldEntry world) {
        if (world == null) return;
        WorldMetadata updated = world.metadata().withLastPlayed(System.currentTimeMillis());
        try { updated.save(world.metadataFile()); } catch (RuntimeException exception) {
            Logger.warn("Failed to update last played time for {}", world.name(), exception.toString());
        }
    }

    public static boolean deleteWorld(WorldEntry world) {
        if (world == null) return false;
        FileHandle root = worldsFolder();
        FileHandle directory = world.directory();
        try {
            if (directory.path().equals(root.path())) {
                directory.child(WORLD_FILE_NAME).delete();
                directory.child(PLAYER_FILE_NAME).delete();
                directory.child(WorldMetadata.FILE_NAME).delete();
            } else {
                directory.deleteDirectory();
            }
            Logger.info("Deleted world '{}' from {}.", world.name(), directory.path());
            return true;
        } catch (Exception exception) {
            Logger.error("Failed to delete world '" + world.name() + "' from " + directory.path(), exception);
            return false;
        }
    }

    private static WorldEntry entryFor(FileHandle directory) {
        WorldMetadata metadata = WorldMetadata.load(directory.child(WorldMetadata.FILE_NAME), defaultNameFor(directory));
        if (metadata.lastPlayed() <= 0L) {
            metadata = metadata.withLastPlayed(lastModified(directory.child(WORLD_FILE_NAME), directory.child(PLAYER_FILE_NAME)));
        }
        return new WorldEntry(metadata, directory);
    }

    private static long lastModified(FileHandle... files) {
        long latest = 0L;
        for (FileHandle file : files) {
            try { if (file != null && file.exists()) latest = Math.max(latest, file.lastModified()); }
            catch (Exception exception) { Logger.debug("Could not read modification time for {}", file == null ? "null" : file.path()); }
        }
        return latest;
    }

    private static String defaultNameFor(FileHandle directory) {
        String fileName = directory.name();
        return WORLDS_FOLDER.equals(fileName) ? "world" : fileName;
    }

    private static String folderNameFor(String displayName) {
        String slug = displayName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-_ ]", "").trim().replaceAll("\\s+", "-");
        return slug.isEmpty() ? "world" : slug;
    }
}