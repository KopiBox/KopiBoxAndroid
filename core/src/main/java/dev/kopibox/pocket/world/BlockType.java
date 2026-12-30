// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.world;

/**
 * The kinds of blocks that can exist in the world.
 */
public enum BlockType {

    /** Empty space. */
    AIR(null, 0, 0, 0),

    /** A grass-covered block. */
    GRASS("block/grass-block.png", 95, 168, 58),

    /** A plain dirt block. */
    DIRT("block/dirt.png", 139, 90, 60),

    /** A plain stone block. */
    STONE("block/stone.png", 132, 134, 138),

    /** Stone with coal. */
    COAL_ORE("block/coal-ore.png", 90, 90, 90),

    /** Stone with iron. */
    IRON_ORE("block/iron-ore.png", 200, 170, 140),

    /** Stone with gold. */
    GOLD_ORE("block/gold-ore.png", 235, 210, 90),

    /** Stone with diamond. */
    DIAMOND_ORE("block/diamond-ore.png", 120, 235, 230),

    /** A gravel block. */
    GRAVEL("block/gravel.png", 138, 138, 138),

    /** A cobblestone block. */
    COBBLESTONE("block/cobblestone.png", 120, 120, 120),

    /** An indestructible bedrock block. */
    BEDROCK("block/bedrock.png", 68, 68, 68),

    /** A wooden plank block. */
    WOOD_PLANKS("block/wood-planks.png", 186, 133, 84),

    /** A wooden log block. */
    WOOD_LOG("block/wood-log.png", 122, 84, 52),

    /** A sand block. */
    SAND("block/sand.png", 232, 214, 138),

    /** A leafy block. */
    LEAVES("block/leaves.png", 88, 160, 62);

    private final String texturePath;
    private final int particleRed;
    private final int particleGreen;
    private final int particleBlue;

    BlockType(String texturePath, int particleRed, int particleGreen, int particleBlue) {
        this.texturePath = texturePath;
        this.particleRed = particleRed;
        this.particleGreen = particleGreen;
        this.particleBlue = particleBlue;
    }

    /**
     * Returns the classpath texture used to draw this block.
     *
     * @return the texture path, or {@code null} for air
     */
    public String texturePath() {
        return texturePath;
    }

    public int particleRed() {
        return particleRed;
    }

    public int particleGreen() {
        return particleGreen;
    }

    public int particleBlue() {
        return particleBlue;
    }

    public boolean isAir() {
        return this == AIR;
    }

    /** @return whether this block blocks player movement */
    public boolean isSolid() {
        return this != AIR;
    }

    /** @return whether this block is a top-only platform (no side/bottom collision) */
    public boolean isPlatform() {
        return this == WOOD_LOG || this == WOOD_PLANKS || this == LEAVES || this == COBBLESTONE;
    }

    /**
     * Returns the block dropped when this one is broken in survival.
     * Bedrock and air drop nothing; grass drops dirt.
     *
     * @return the dropped block, or {@code null} for no drop
     */
    public BlockType dropType() {
        return switch (this) {
            case AIR, BEDROCK -> null;
            case GRASS -> DIRT;
            default -> this;
        };
    }

    /**
     * Returns the command/save id for this block (e.g. {@code kopibox:grass_block}).
     */
    public String id() {
        return switch (this) {
            case GRASS -> "kopibox:grass_block";
            default -> "kopibox:" + name().toLowerCase();
        };
    }

    /**
     * Resolves a block by id/name. Accepts forms like {@code grass},
     * {@code kopibox:grass_block}, or {@code minecraft:stone}.
     */
    public static BlockType fromId(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toLowerCase();
        if (normalized.isEmpty()) {
            return null;
        }
        int colon = normalized.indexOf(':');
        if (colon >= 0) {
            String namespace = normalized.substring(0, colon);
            if (!"kopibox".equals(namespace) && !"minecraft".equals(namespace)) {
                return null;
            }
            normalized = normalized.substring(colon + 1);
        }
        // common aliases
        if ("grass_block".equals(normalized)) {
            normalized = "grass";
        }
        for (BlockType type : values()) {
            if (type == AIR) {
                continue;
            }
            String typeName = type.name().toLowerCase();
            if (typeName.equals(normalized)
                    || type.id().equals("kopibox:" + normalized)
                    || (typeName + "_block").equals(normalized)) {
                return type;
            }
        }
        return null;
    }
}

