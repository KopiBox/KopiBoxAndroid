// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.client.particle;

/**
 * A small visual particle spawned when blocks are placed or broken.
 */
public final class Particle {

    private float x;
    private float y;
    private float velocityX;
    private float velocityY;
    private float lifeSeconds;
    private final float maxLifeSeconds;
    private final float size;
    private final float red;
    private final float green;
    private final float blue;

    public Particle(float x, float y,
                    float velocityX, float velocityY,
                    float lifeSeconds, float size,
                    float red, float green, float blue) {
        this.x = x;
        this.y = y;
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.lifeSeconds = lifeSeconds;
        this.maxLifeSeconds = lifeSeconds;
        this.size = size;
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    public void update(float deltaSeconds) {
        lifeSeconds -= deltaSeconds;
        velocityY += 420.0f * deltaSeconds;
        x += velocityX * deltaSeconds;
        y += velocityY * deltaSeconds;
        velocityX *= (float) Math.pow(0.02, deltaSeconds);
    }

    public boolean isAlive() {
        return lifeSeconds > 0.0f;
    }

    public float alpha() {
        return Math.max(0.0f, lifeSeconds / maxLifeSeconds);
    }

    public float x() { return x; }
    public float y() { return y; }
    public float size() { return size; }
    public float red() { return red; }
    public float green() { return green; }
    public float blue() { return blue; }
}
