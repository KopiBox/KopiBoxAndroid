// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.world;

import java.util.function.IntConsumer;

/**
 * The player character. It walks with A/D, jumps with W, and collides with
 * world blocks.
 */
public final class Player {

    public static final float SIZE = 16.0f;
    public static final float WALK_SPEED = 96.0f;

    /** One health point is half a heart. */
    public static final int MAX_HEALTH = 20;
    public static final int MIN_NAME_LENGTH = 3;
    public static final int MAX_NAME_LENGTH = 20;

    /** Falls of at most this many blocks are harmless. */
    public static final int SAFE_FALL_BLOCKS = 4;

    private static final float GRAVITY = 1000.0f;
    private static final float JUMP_VELOCITY = -320.0f;
    private static final float MAX_FALL_SPEED = 900.0f;
    private static final float SAFE_FALL_DISTANCE = SAFE_FALL_BLOCKS * (float) World.TILE_SIZE;
    private static final float EPSILON = 0.001f;
    private static final float WALK_FRAME_SECONDS = 0.15f;
    private static final float DAMAGE_FLASH_SECONDS = 0.18f;

    private static final int VERTICAL_FREE = 0;
    private static final int VERTICAL_LANDED = 1;
    private static final int VERTICAL_CEILING = 2;

    private float x;
    private float y;
    private float velocityY;
    private float walkAnimationSeconds;
    private boolean grounded;
    private boolean walking;
    private boolean facingRight = true;
    private int health = MAX_HEALTH;
    private IntConsumer damageListener;
    private float fallStartY;
    private float fallDistance;
    private float damageFlashSeconds;
    private final float spawnX;
    private final float spawnY;
    private final String name;
    private GameMode gameMode = GameMode.SURVIVAL;
    private boolean flying;

    /**
     * Creates a player at the given world position.
     *
     * @param x the world-space x coordinate of the top-left corner
     * @param y the world-space y coordinate of the top-left corner
     */
    public Player(float x, float y) {
        this(x, y, "Player");
    }

    /** Creates a player with the supplied display name. */
    public Player(float x, float y, String name) {
        if (name == null || name.codePointCount(0, name.length()) < MIN_NAME_LENGTH
                || name.codePointCount(0, name.length()) > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Player name must be 3 to 20 characters long.");
        }
        this.x = x;
        this.y = y;
        this.spawnX = x;
        this.spawnY = y;
        this.name = name;
        this.grounded = true;
        this.fallStartY = y;
    }

    /**
     * Applies horizontal movement, gravity, and tile collisions for one
     * frame.
     *
     * @param deltaSeconds time elapsed since the previous update
     * @param left         whether A is held
     * @param right        whether D is held
     * @param world        the world to collide with
     */
    public void update(double deltaSeconds, boolean left, boolean right, World world) {
        update(deltaSeconds, left, right, false, false, world);
    }

    public void update(double deltaSeconds, boolean left, boolean right,
                       boolean up, boolean down, World world) {
        float delta = (float) deltaSeconds;
        damageFlashSeconds = Math.max(0.0f, damageFlashSeconds - delta);
        boolean wasGrounded = grounded;
        float previousY = y;

        float directionX = 0.0f;
        if (left) {
            directionX -= 1.0f;
        }
        if (right) {
            directionX += 1.0f;
        }

        if (directionX != 0.0f) {
            x += directionX * WALK_SPEED * delta;
            resolveHorizontal(world, directionX);
            facingRight = directionX > 0.0f;
        }

        walking = directionX != 0.0f;
        if (walking) {
            walkAnimationSeconds += delta;
        } else {
            walkAnimationSeconds = 0.0f;
        }

        if (flying) {
            float directionY = (up ? -1.0f : 0.0f) + (down ? 1.0f : 0.0f);
            y += directionY * WALK_SPEED * delta;
            velocityY = 0.0f;
            grounded = false;
            return;
        }

        velocityY = Math.min(velocityY + GRAVITY * delta, MAX_FALL_SPEED);

        grounded = false;
        int verticalResult = moveVertically(world, velocityY * delta);
        if (verticalResult != VERTICAL_FREE) {
            velocityY = 0.0f;
        }
        if (verticalResult == VERTICAL_LANDED) {
            grounded = true;
        }

        if (!wasGrounded && grounded) {
            fallDistance = Math.max(0.0f, y - fallStartY);
            applyLandingDamage();
        }
        if (grounded) {
            fallStartY = y;
            fallDistance = 0.0f;
        } else {
            if (wasGrounded) {
                fallStartY = previousY;
            }
            fallDistance = Math.max(0.0f, y - fallStartY);
        }

        if (gameMode == GameMode.SURVIVAL
                && y > (World.MAX_Y + 2) * (float) World.TILE_SIZE) {
            damage(MAX_HEALTH);
        }
    }

    /**
     * Converts the drop since leaving the ground into health points. Only the
     * portion beyond {@link #SAFE_FALL_BLOCKS} blocks hurts, one health point
     * (half a heart) per extra block.
     */
    private void applyLandingDamage() {
        int extraBlocks = (int) ((fallDistance - SAFE_FALL_DISTANCE) / World.TILE_SIZE);
        if (extraBlocks > 0) {
            damage(extraBlocks);
        }
    }

    /**
     * Starts a jump if the player is standing on a solid block.
     *
     * @return {@code true} when a jump actually started
     */
    public boolean jump() {
        if (!grounded) {
            return false;
        }

        velocityY = JUMP_VELOCITY;
        grounded = false;
        fallStartY = y;
        fallDistance = 0.0f;
        return true;
    }

    /**
     * Moves the player vertically in small steps so a fast fall cannot pass
     * through a one-tile-thick platform.
     *
     * @return {@link #VERTICAL_LANDED}, {@link #VERTICAL_CEILING}, or
     *         {@link #VERTICAL_FREE}
     */
    private int moveVertically(World world, float deltaY) {
        int steps = Math.max(1,
                (int) Math.ceil(Math.abs(deltaY) / (World.TILE_SIZE * 0.5f)));
        float step = deltaY / steps;

        for (int i = 0; i < steps; i++) {
            y += step;
            if (step > 0.0f && landIfFloorBelow(world)) {
                return VERTICAL_LANDED;
            }
            if (step < 0.0f && stopIfCeilingAbove(world)) {
                return VERTICAL_CEILING;
            }
        }

        return VERTICAL_FREE;
    }

    private boolean landIfFloorBelow(World world) {
        int footTileY = World.tileIndex(y + SIZE - EPSILON);
        if (!rowHasFloor(world, footTileY)) {
            return false;
        }

        y = footTileY * World.TILE_SIZE - SIZE;
        return true;
    }

    private boolean stopIfCeilingAbove(World world) {
        int headTileY = World.tileIndex(y);
        if (!rowHasCeiling(world, headTileY)) {
            return false;
        }

        y = (headTileY + 1) * World.TILE_SIZE;
        return true;
    }

    /** Top support: any solid block counts, including platforms. */
    private boolean rowHasFloor(World world, int tileY) {
        int firstTileX = World.tileIndex(x + EPSILON);
        int lastTileX = World.tileIndex(x + SIZE - EPSILON);

        for (int tileX = firstTileX; tileX <= lastTileX; tileX++) {
            if (world.isSolid(tileX, tileY)) {
                return true;
            }
        }

        return false;
    }

    /** Bottom/side blocking: platforms don't block from below or the side. */
    private boolean rowHasCeiling(World world, int tileY) {
        int firstTileX = World.tileIndex(x + EPSILON);
        int lastTileX = World.tileIndex(x + SIZE - EPSILON);

        for (int tileX = firstTileX; tileX <= lastTileX; tileX++) {
            BlockType block = world.blockAt(tileX, tileY);
            if (block.isSolid() && !block.isPlatform()) {
                return true;
            }
            if (!world.isWithinBounds(tileX, tileY) && tileY >= World.MIN_Y && tileY <= World.MAX_Y) {
                return true;
            }
        }

        return false;
    }

    private void resolveHorizontal(World world, float directionX) {
        int firstTileY = World.tileIndex(y + EPSILON);
        int lastTileY = World.tileIndex(y + SIZE - EPSILON);

        if (directionX > 0.0f) {
            int tileX = World.tileIndex(x + SIZE - EPSILON);
            for (int tileY = firstTileY; tileY <= lastTileY; tileY++) {
                BlockType block = world.blockAt(tileX, tileY);
                if (block.isSolid() && !block.isPlatform()) {
                    x = tileX * World.TILE_SIZE - SIZE;
                    return;
                }
                if (!world.isWithinBounds(tileX, tileY) && tileY >= World.MIN_Y && tileY <= World.MAX_Y) {
                    x = tileX * World.TILE_SIZE - SIZE;
                    return;
                }
            }
        } else {
            int tileX = World.tileIndex(x + EPSILON);
            for (int tileY = firstTileY; tileY <= lastTileY; tileY++) {
                BlockType block = world.blockAt(tileX, tileY);
                if (block.isSolid() && !block.isPlatform()) {
                    x = (tileX + 1) * World.TILE_SIZE;
                    return;
                }
                if (!world.isWithinBounds(tileX, tileY) && tileY >= World.MIN_Y && tileY <= World.MAX_Y) {
                    x = (tileX + 1) * World.TILE_SIZE;
                    return;
                }
            }
        }
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float width() {
        return SIZE;
    }

    public float height() {
        return SIZE;
    }

    public float centerX() {
        return x + SIZE * 0.5f;
    }

    public float centerY() {
        return y + SIZE * 0.5f;
    }

    public void setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        this.fallStartY = y;
        this.fallDistance = 0.0f;
        this.velocityY = 0.0f;
    }

    /** Returns the player's display name. */
    public String name() {
        return name;
    }

    /**
     * Returns whether the player is moving horizontally and should use the
     * walk animation.
     *
     * @return {@code true} if the player is walking
     */
    public boolean isWalking() {
        return walking;
    }

    /**
     * Returns the current walk animation frame, alternating between the two
     * walk sprites.
     *
     * @return {@code 0} or {@code 1}
     */
    public int walkFrame() {
        return (int) (walkAnimationSeconds / WALK_FRAME_SECONDS) % 2;
    }

    /**
     * Returns whether the player is facing right.
     *
     * @return {@code true} when facing right
     */
    public boolean isFacingRight() {
        return facingRight;
    }

    /**
     * Returns whether the player is standing on a solid block.
     *
     * @return {@code true} when grounded
     */
    public boolean isGrounded() {
        return grounded;
    }

    /**
     * Returns how far the player has fallen since the last landing.
     *
     * @return fall distance in world units
     */
    public float fallDistance() {
        return fallDistance;
    }

    /**
     * Returns current health, where 2 points equals one full heart.
     *
     * @return health in the range {@code 0..20}
     */
    public int health() {
        return health;
    }

    /**
     * Returns maximum health.
     *
     * @return {@link #MAX_HEALTH}
     */
    public int maxHealth() {
        return MAX_HEALTH;
    }

    /**
     * Returns whether the player still has health.
     *
     * @return {@code true} while health is above zero
     */
    public boolean isAlive() {
        return health > 0;
    }

    /**
     * Applies damage, clamped at zero health.
     *
     * @param amount the number of health points to remove
     * @return the amount actually removed
     */
    public int damage(int amount) {
        if (amount <= 0 || gameMode == GameMode.BUILDING) {
            return 0;
        }
        int before = health;
        health = Math.max(0, health - amount);
        int removed = before - health;
        if (removed > 0 && damageListener != null) {
            damageListener.accept(removed);
        }
        if (removed > 0) {
            damageFlashSeconds = DAMAGE_FLASH_SECONDS;
        }
        return removed;
    }

    public boolean isDamageFlashing() {
        return damageFlashSeconds > 0.0f;
    }

    /** Returns the player to the original spawn point with full health. */
    public void respawn() {
        x = spawnX;
        y = spawnY;
        velocityY = 0.0f;
        grounded = true;
        walking = false;
        fallStartY = spawnY;
        fallDistance = 0.0f;
        damageFlashSeconds = 0.0f;
        resetHealth();
    }

    public GameMode gameMode() { return gameMode; }

    public void setGameMode(GameMode gameMode) {
        this.gameMode = gameMode;
        if (gameMode == GameMode.SURVIVAL) {
            flying = false;
        } else {
            resetHealth();
        }
    }

    public boolean isFlying() { return flying; }

    /** Toggles flight, which is only available in building mode. */
    public boolean toggleFlying() {
        if (gameMode != GameMode.BUILDING) {
            return false;
        }
        flying = !flying;
        velocityY = 0.0f;
        return flying;
    }

    /**
     * Registers a callback for successful damage. This lets presentation code
     * react to damage without the player depending on a particular damage
     * source.
     *
     * @param listener receives the number of health points removed, or
     *                 {@code null} to remove the callback
     */
    public void setDamageListener(IntConsumer listener) {
        damageListener = listener;
    }

    /**
     * Restores health, clamped at maximum health.
     *
     * @param amount the number of health points to restore
     * @return the amount actually restored
     */
    public int heal(int amount) {
        if (amount <= 0) {
            return 0;
        }
        int before = health;
        health = Math.min(MAX_HEALTH, health + amount);
        return health - before;
    }

    /**
     * Sets health directly, clamped to {@code 0..20}.
     *
     * @param value the new health value
     */
    public void setHealth(int value) {
        health = Math.max(0, Math.min(MAX_HEALTH, value));
    }

    /**
     * Restores the player to full health.
     */
    public void resetHealth() {
        health = MAX_HEALTH;
    }
}
