// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.graphics;

import dev.kopibox.pocket.world.World;

/**
 * Maps between world-space coordinates and virtual screen pixels.
 *
 * <p>Ported unchanged from the desktop client. The camera follows the player
 * horizontally and vertically; "window" size here is the virtual render size
 * used by the pocket edition, which keeps a 720px-tall view like the desktop
 * 1280x720 window and extends the width to fill the device aspect ratio.</p>
 */
public final class Camera {

    /**
     * The number of screen pixels per world unit.
     */
    public static final float SCALE = 4.0f;

    private final float centerX;
    private final float centerY;
    private final int windowWidth;
    private final int windowHeight;

    /**
     * Creates a camera for one frame.
     *
     * @param centerX      the world-space x coordinate to center on
     * @param centerY      the world-space y coordinate to center on
     * @param windowWidth  the virtual view width in pixels
     * @param windowHeight the virtual view height in pixels
     */
    public Camera(float centerX, float centerY, int windowWidth, int windowHeight) {
        this.centerX = centerX;
        this.centerY = centerY;
        this.windowWidth = windowWidth;
        this.windowHeight = windowHeight;
    }

    public float screenX(float worldX) {
        return (worldX - centerX) * SCALE + windowWidth * 0.5f;
    }

    public float screenY(float worldY) {
        return (worldY - centerY) * SCALE + windowHeight * 0.5f;
    }

    public float worldX(float screenX) {
        return (screenX - windowWidth * 0.5f) / SCALE + centerX;
    }

    public float worldY(float screenY) {
        return (screenY - windowHeight * 0.5f) / SCALE + centerY;
    }

    public float tileScreenSize() {
        return World.TILE_SIZE * SCALE;
    }

    public int minTileX() {
        return World.tileIndex(worldX(0.0f)) - 1;
    }

    public int maxTileX() {
        return World.tileIndex(worldX(windowWidth)) + 1;
    }

    public int minTileY() {
        return World.tileIndex(worldY(0.0f)) - 1;
    }

    public int maxTileY() {
        return World.tileIndex(worldY(windowHeight)) + 1;
    }
}
