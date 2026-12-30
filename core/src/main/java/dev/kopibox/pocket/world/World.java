package dev.kopibox.pocket.world;

import com.badlogic.gdx.files.FileHandle;
import dev.kopibox.pocket.util.Logger;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public final class World {
    public static final int TILE_SIZE = 16;
    public static final int WIDTH = 200;
    public static final int HEIGHT = 100;
    public static final int MIN_X = -WIDTH / 2;
    public static final int MAX_X = MIN_X + WIDTH - 1;
    public static final int MIN_Y = -30;
    public static final int MAX_Y = MIN_Y + HEIGHT - 1;
    public static final float GROUND_Y = 0.0f;
    public static final int BEDROCK_Y = 24;
    public static final int FLAT_SURFACE_Y = -1;
    private static final int DIRT_DEPTH = 4;
    private static final int FORMAT_VERSION = 1;
    private static final byte[] MAGIC = new byte[] {'K', 'B', 'W', '1'};
    private static final BlockType[] BLOCK_TYPES = BlockType.values();

    private final BlockType[][] blocks = new BlockType[WIDTH][HEIGHT];

    public World() { this(false); }
    public World(boolean flat) { generate(flat); }

    public static World loadOrCreate(FileHandle file) { return loadOrCreate(file, false); }
    public static World loadOrCreate(FileHandle file, boolean flat) {
        if (file != null && file.exists()) {
            try {
                World world = load(file);
                Logger.info("Loaded world from {}.", file.path());
                return world;
            } catch (Exception exception) {
                Logger.error("Failed to load world from " + file.path() + ", generating a new world.", exception);
            }
        }
        World world = new World(flat);
        world.save(file);
        return world;
    }

    public static World load(FileHandle file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(file.read()))) {
            byte[] magic = new byte[MAGIC.length];
            in.readFully(magic);
            if (magic.length != MAGIC.length) throw new IOException("Invalid world file magic");
            for (int i = 0; i < MAGIC.length; i++) { if (magic[i] != MAGIC[i]) throw new IOException("Invalid world file magic"); }
            int version = in.readInt();
            if (version != FORMAT_VERSION) throw new IOException("Unsupported world format version: " + version);
            int minX = in.readInt(); int minY = in.readInt(); int width = in.readInt(); int height = in.readInt();
            if (minX != MIN_X || minY != MIN_Y || width != WIDTH || height != HEIGHT) {
                throw new IOException("World size/bounds do not match this build (" + width + "x" + height + " @ " + minX + "," + minY + ")");
            }
            int paletteSize = in.readInt();
            if (paletteSize < 0 || paletteSize > 1024) throw new IOException("Invalid block palette size: " + paletteSize);
            BlockType[] palette = new BlockType[paletteSize];
            for (int i = 0; i < paletteSize; i++) {
                String name = in.readUTF();
                BlockType type; try { type = BlockType.valueOf(name); } catch (IllegalArgumentException ex) { type = BlockType.AIR; Logger.warn("Unknown block type '{}' in world file, using AIR.", name); }
                palette[i] = type;
            }
            World world = new World();
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    int id = in.readUnsignedByte();
                    BlockType type = (id >= 0 && id < palette.length) ? palette[id] : BlockType.AIR;
                    world.blocks[x][y] = type == null ? BlockType.AIR : type;
                }
            }
            return world;
        }
    }

    public void save(FileHandle file) {
        if (file == null) return;
        try {
            file.parent().mkdirs();
            FileHandle temp = file.parent().child(file.name() + ".tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(temp.write(false)))) {
                out.write(MAGIC);
                out.writeInt(FORMAT_VERSION);
                out.writeInt(MIN_X); out.writeInt(MIN_Y); out.writeInt(WIDTH); out.writeInt(HEIGHT);
                BlockType[] palette = BlockType.values();
                out.writeInt(palette.length);
                for (BlockType type : palette) out.writeUTF(type.name());
                Map<BlockType, Integer> ids = new HashMap<>();
                for (int i = 0; i < palette.length; i++) ids.put(palette[i], i);
                for (int y = 0; y < HEIGHT; y++) {
                    for (int x = 0; x < WIDTH; x++) {
                        BlockType type = blocks[x][y];
                        Integer id = ids.get(type);
                        out.writeByte(id == null ? 0 : id);
                    }
                }
            }
            temp.moveTo(file);
            Logger.info("Saved world to {}.", file.path());
        } catch (Exception exception) {
            try {
                file.parent().mkdirs();
                try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(file.write(false)))) {
                    out.write(MAGIC);
                    out.writeInt(FORMAT_VERSION);
                    out.writeInt(MIN_X); out.writeInt(MIN_Y); out.writeInt(WIDTH); out.writeInt(HEIGHT);
                    BlockType[] palette = BlockType.values();
                    out.writeInt(palette.length);
                    for (BlockType type : palette) out.writeUTF(type.name());
                    Map<BlockType, Integer> ids = new HashMap<>();
                    for (int i = 0; i < palette.length; i++) ids.put(palette[i], i);
                    for (int y = 0; y < HEIGHT; y++) {
                        for (int x = 0; x < WIDTH; x++) {
                            BlockType type = blocks[x][y];
                            Integer id = ids.get(type);
                            out.writeByte(id == null ? 0 : id);
                        }
                    }
                }
                Logger.info("Saved world to {}.", file.path());
            } catch (Exception fallbackException) {
                Logger.error("Failed to save world to " + file.path(), fallbackException);
            }
        }
    }

    private void generate(boolean flat) {
        for (int x = 0; x < WIDTH; x++) {
            int tileX = MIN_X + x;
            for (int y = 0; y < HEIGHT; y++) {
                int tileY = MIN_Y + y;
                blocks[x][y] = generatedBlock(tileX, tileY, flat);
            }
        }
        if (!flat) generateTrees();
    }

    private void generateTrees() {
        for (int tileX = MIN_X + 3; tileX <= MAX_X - 3; tileX++) {
            int surface = surfaceY(tileX, false);
            if (surface < MIN_Y + 8 || surface > BEDROCK_Y - 8) continue;
            int roll = floorMod(hash(tileX, surface, 99), 100);
            if (roll > 8) continue;
            if (hasNearbyLog(tileX, surface)) continue;
            if (blockAt(tileX, surface) != BlockType.GRASS || !blockAt(tileX, surface - 1).isAir()) continue;
            int trunkHeight = 3 + floorMod(hash(tileX, surface, 7), 3);
            if (!canPlaceTree(tileX, surface, trunkHeight)) continue;
            placeTree(tileX, surface, trunkHeight);
            tileX += 2;
        }
    }
    private boolean hasNearbyLog(int tileX, int surfaceY) {
        for (int dx = -3; dx <= 3; dx++) for (int dy = -1; dy <= 4; dy++) if (blockAt(tileX + dx, surfaceY - dy) == BlockType.WOOD_LOG) return true;
        return false;
    }
    private boolean canPlaceTree(int tileX, int surfaceY, int trunkHeight) {
        for (int dy = 1; dy <= trunkHeight + 2; dy++) { int ty = surfaceY - dy; if (!isWithinBounds(tileX, ty) || !blockAt(tileX, ty).isAir()) return false; }
        for (int dx = -2; dx <= 2; dx++) for (int dy = trunkHeight - 1; dy <= trunkHeight + 2; dy++) {
            int tx = tileX + dx; int ty = surfaceY - dy; if (!isWithinBounds(tx, ty)) return false;
            BlockType existing = blockAt(tx, ty); if (!existing.isAir() && existing != BlockType.LEAVES) return false;
        }
        return true;
    }
    private void placeTree(int tileX, int surfaceY, int trunkHeight) {
        for (int i = 1; i <= trunkHeight; i++) setBlock(tileX, surfaceY - i, BlockType.WOOD_LOG);
        int top = surfaceY - trunkHeight;
        for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 1; dy++) {
            int tx = tileX + dx; int ty = top + dy; if (!isWithinBounds(tx, ty) || !blockAt(tx, ty).isAir()) continue;
            int dist = Math.abs(dx) + Math.abs(dy); if (dist > 3) continue;
            if (Math.abs(dx) == 2 && Math.abs(dy) == 2) continue;
            if (Math.abs(dx) == 2 && dy == 1 && floorMod(hash(tx, ty, 3), 2) == 0) continue;
            setBlock(tx, ty, BlockType.LEAVES);
        }
        setBlockIfAir(tileX, top - 2, BlockType.LEAVES); setBlockIfAir(tileX - 1, top - 2, BlockType.LEAVES); setBlockIfAir(tileX + 1, top - 2, BlockType.LEAVES);
    }
    private void setBlock(int tileX, int tileY, BlockType type) { if (isWithinBounds(tileX, tileY)) blocks[tileX - MIN_X][tileY - MIN_Y] = type; }
    private void setBlockIfAir(int tileX, int tileY, BlockType type) { if (isWithinBounds(tileX, tileY) && blockAt(tileX, tileY).isAir()) setBlock(tileX, tileY, type); }

    public BlockType blockAt(int tileX, int tileY) {
        if (!isWithinBounds(tileX, tileY)) return BlockType.AIR;
        BlockType type = blocks[tileX - MIN_X][tileY - MIN_Y];
        return type == null ? BlockType.AIR : type;
    }

    private static BlockType generatedBlock(int tileX, int tileY, boolean flat) {
        if (tileY > MAX_Y) return BlockType.BEDROCK;
        if (tileY < MIN_Y) return BlockType.AIR;
        int surfaceY = surfaceY(tileX, flat);
        if (tileY < surfaceY) return BlockType.AIR;
        if (tileY == surfaceY) return BlockType.GRASS;
        if (tileY <= surfaceY + DIRT_DEPTH) return BlockType.DIRT;
        if (tileY < BEDROCK_Y) return flat ? BlockType.STONE : stoneOrOre(tileX, tileY);
        return BlockType.BEDROCK;
    }
    private static BlockType stoneOrOre(int tileX, int tileY) {
        int roll = floorMod(hash(tileX, tileY, 17), 1000);
        int depth = tileY;
        if (depth >= 16 && roll < 6) return BlockType.DIAMOND_ORE;
        if (depth >= 10 && roll < 14) return BlockType.GOLD_ORE;
        if (depth >= 4 && roll < 34) return BlockType.IRON_ORE;
        if (depth >= 0 && roll < 70) return BlockType.COAL_ORE;
        return BlockType.STONE;
    }
    private static int floorMod(int value, int mod) { return ((value % mod) + mod) % mod; }
    private static int hash(int x, int y, int salt) { int h = x * 374761393 + y * 668265263 + salt * 2147483647; h = (h ^ (h >>> 13)) * 1274126177; return h ^ (h >>> 16); }
    public static int surfaceY(int tileX) { return surfaceY(tileX, false); }
    public static int surfaceY(int tileX, boolean flat) {
        if (flat) return FLAT_SURFACE_Y;
        double h = 0.0; h += Math.sin(tileX * 0.18) * 2.2; h += Math.sin(tileX * 0.07 + 1.3) * 2.8; h += Math.sin(tileX * 0.33 + 0.4) * 0.8;
        int height = (int) Math.round(h);
        return -1 - height;
    }
    public boolean isWithinBounds(int tileX, int tileY) { return tileX >= MIN_X && tileX <= MAX_X && tileY >= MIN_Y && tileY <= MAX_Y; }
    public boolean isSolid(int tileX, int tileY) {
        if (!isWithinBounds(tileX, tileY)) return tileY >= MIN_Y && tileY <= MAX_Y;
        return blockAt(tileX, tileY).isSolid();
    }
    public boolean isSolidAt(float worldX, float worldY) { return isSolid(tileIndex(worldX), tileIndex(worldY)); }
    public boolean placeBlock(int tileX, int tileY, BlockType type) {
        if (type == null || type.isAir() || !isWithinBounds(tileX, tileY)) return false;
        if (!blockAt(tileX, tileY).isAir()) return false;
        blocks[tileX - MIN_X][tileY - MIN_Y] = type; return true;
    }
    public boolean breakBlock(int tileX, int tileY) { return breakBlock(tileX, tileY, false); }
    public boolean breakBlock(int tileX, int tileY, boolean canBreakBedrock) {
        if (!isWithinBounds(tileX, tileY)) return false;
        BlockType current = blockAt(tileX, tileY);
        if (current.isAir() || (!canBreakBedrock && current == BlockType.BEDROCK)) return false;
        blocks[tileX - MIN_X][tileY - MIN_Y] = BlockType.AIR; return true;
    }
    public static int tileIndex(float worldCoordinate) { return (int) Math.floor(worldCoordinate / TILE_SIZE); }
    public void applyBlock(int tileX, int tileY, BlockType type) { if (!isWithinBounds(tileX, tileY)) return; blocks[tileX - MIN_X][tileY - MIN_Y] = type == null ? BlockType.AIR : type; }

    /** @return a compact snapshot of all blocks, for LAN world sync. */
    public byte[] encodeSnapshotBytes() {
        byte[] snapshot = new byte[WIDTH * HEIGHT];
        int index = 0;
        for (int tileY = MIN_Y; tileY <= MAX_Y; tileY++) {
            for (int tileX = MIN_X; tileX <= MAX_X; tileX++) {
                snapshot[index++] = (byte) blockAt(tileX, tileY).ordinal();
            }
        }
        return snapshot;
    }

    /** @return a world populated from a world snapshot. */
    public static World fromSnapshotBytes(byte[] snapshot) {
        World world = new World();
        world.applySnapshotBytes(snapshot);
        return world;
    }

    /** Replaces all blocks with those in a world snapshot. */
    public void applySnapshotBytes(byte[] snapshot) {
        if (snapshot == null || snapshot.length != WIDTH * HEIGHT) {
            throw new IllegalArgumentException("Invalid world snapshot length.");
        }
        int index = 0;
        for (int tileY = MIN_Y; tileY <= MAX_Y; tileY++) {
            for (int tileX = MIN_X; tileX <= MAX_X; tileX++) {
                int ordinal = snapshot[index++] & 0xFF;
                if (ordinal >= BLOCK_TYPES.length) {
                    throw new IllegalArgumentException("Invalid block in world snapshot.");
                }
                blocks[tileX - MIN_X][tileY - MIN_Y] = BLOCK_TYPES[ordinal];
            }
        }
    }
}