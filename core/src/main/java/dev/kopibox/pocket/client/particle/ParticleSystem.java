// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.client.particle;

import dev.kopibox.pocket.world.BlockType;
import dev.kopibox.pocket.world.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Spawns and updates simple block particles.
 */
public final class ParticleSystem {

    private final List<Particle> particles = new ArrayList<>();

    public void spawnBlockBreak(int tileX, int tileY, BlockType type) {
        spawn(tileX, tileY, type, 14, 18.0f, 75.0f, 0.35f, 0.65f);
    }

    public void spawnBlockPlace(int tileX, int tileY, BlockType type) {
        spawn(tileX, tileY, type, 8, 10.0f, 45.0f, 0.20f, 0.40f);
    }

    private void spawn(int tileX, int tileY, BlockType type,
                       int count, float minSpeed, float maxSpeed,
                       float minLife, float maxLife) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float baseX = tileX * World.TILE_SIZE + World.TILE_SIZE * 0.5f;
        float baseY = tileY * World.TILE_SIZE + World.TILE_SIZE * 0.5f;
        float r = type.particleRed() / 255.0f;
        float g = type.particleGreen() / 255.0f;
        float b = type.particleBlue() / 255.0f;

        for (int i = 0; i < count; i++) {
            float angle = (float) (random.nextDouble() * Math.PI * 2.0);
            float speed = minSpeed + random.nextFloat() * (maxSpeed - minSpeed);
            float vx = (float) Math.cos(angle) * speed;
            float vy = (float) Math.sin(angle) * speed - 35.0f;
            float life = minLife + random.nextFloat() * (maxLife - minLife);
            float size = 1.5f + random.nextFloat() * 2.5f;
            float shade = 0.75f + random.nextFloat() * 0.35f;
            float px = baseX + (random.nextFloat() - 0.5f) * World.TILE_SIZE * 0.7f;
            float py = baseY + (random.nextFloat() - 0.5f) * World.TILE_SIZE * 0.7f;
            particles.add(new Particle(px, py, vx, vy, life, size,
                    clamp(r * shade), clamp(g * shade), clamp(b * shade)));
        }
    }

    private static float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    public void update(double deltaSeconds) {
        float delta = (float) deltaSeconds;
        Iterator<Particle> iterator = particles.iterator();
        while (iterator.hasNext()) {
            Particle particle = iterator.next();
            particle.update(delta);
            if (!particle.isAlive()) {
                iterator.remove();
            }
        }
    }

    public List<Particle> particles() {
        return particles;
    }
}
