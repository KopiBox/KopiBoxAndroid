// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.graphics;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;
import dev.kopibox.pocket.audio.SoundManager;
import dev.kopibox.pocket.client.particle.Particle;
import dev.kopibox.pocket.client.particle.ParticleSystem;
import dev.kopibox.pocket.net.LanProtocol;
import dev.kopibox.pocket.ui.Chat;
import dev.kopibox.pocket.ui.DeathScreen;
import dev.kopibox.pocket.ui.HealthBar;
import dev.kopibox.pocket.ui.Hotbar;
import dev.kopibox.pocket.ui.Inventory;
import dev.kopibox.pocket.ui.InventoryMenu;
import dev.kopibox.pocket.ui.JoinLanScreen;
import dev.kopibox.pocket.ui.LoadWorldScreen;
import dev.kopibox.pocket.ui.NewWorldScreen;
import dev.kopibox.pocket.ui.PauseMenu;
import dev.kopibox.pocket.ui.SettingsMenu;
import dev.kopibox.pocket.world.BlockType;
import dev.kopibox.pocket.world.GameMode;
import dev.kopibox.pocket.world.Player;
import dev.kopibox.pocket.world.World;
import dev.kopibox.pocket.world.WorldStore;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The LibGDX renderer for KopiBox Pocket Edition.
 *
 * <p>Ported from the desktop OpenGL renderer. The original drew textured
 * quads through a custom GLSL shader with a top-left origin; this port draws
 * the same quads through a {@link SpriteBatch} using a y-down orthographic
 * camera, so all original layout code (which addresses pixels from the top
 * left) is unchanged. Textures use nearest-neighbor filtering to keep the
 * pixel-art look, and are drawn through vertically flipped
 * {@link TextureRegion}s so they appear upright in the y-down space.</p>
 */
public final class Renderer implements Disposable {

    public static final float CLEAR_RED = 0.45f;
    public static final float CLEAR_GREEN = 0.72f;
    public static final float CLEAR_BLUE = 0.92f;

    private static final float HIGHLIGHT_ALPHA = 0.18f;
    private static final float SLOT_BORDER_INSET = 3.0f;

    private final SpriteBatch batch;
    private final Texture solid;
    private final TextureRegion solidRegion;
    private final Map<BlockType, TextureRegion> blockRegions = new EnumMap<>(BlockType.class);

    private final TextureRegion playerIdle;
    private final TextureRegion playerIdleFlip;
    private final TextureRegion playerWalk1;
    private final TextureRegion playerWalk1Flip;
    private final TextureRegion playerWalk2;
    private final TextureRegion playerWalk2Flip;

    private final TextureRegion buttonRegion;
    private final TextureRegion logoRegion;
    private final TextureRegion heartFullRegion;
    private final TextureRegion heartHalfRegion;
    private final TextureRegion heartEmptyRegion;

    private boolean disposed;
    private float pressedX = Float.NaN;
    private float pressedY = Float.NaN;

    /** Sets the virtual point currently held down, for menu button feedback. */
    public void setPressedPoint(float x, float y) {
        pressedX = x;
        pressedY = y;
    }

    /** Clears the pressed point so no button is highlighted. */
    public void clearPressedPoint() {
        pressedX = Float.NaN;
        pressedY = Float.NaN;
    }

    private boolean pressedAt(float x, float y, float width, float height) {
        return pressedX >= x && pressedX < x + width
                && pressedY >= y && pressedY < y + height;
    }

    /** Initializes the renderer and loads all textures. */
    public Renderer() {
        batch = new SpriteBatch();

        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(1f, 1f, 1f, 1f);
        pixmap.fill();
        solid = new Texture(pixmap);
        pixmap.dispose();
        solidRegion = region(solid);

        for (BlockType type : BlockType.values()) {
            if (type.isAir()) {
                continue;
            }
            blockRegions.put(type, load(type.texturePath()));
        }

        playerIdle = load("player/idle.png");
        playerWalk1 = load("player/walk1.png");
        playerWalk2 = load("player/walk2.png");
        playerIdleFlip = flipped(playerIdle);
        playerWalk1Flip = flipped(playerWalk1);
        playerWalk2Flip = flipped(playerWalk2);

        buttonRegion = load("ui/button_borderless.png");
        logoRegion = load("ui/logo.png");
        heartFullRegion = load("ui/heart_full.png");
        heartHalfRegion = load("ui/heart_half.png");
        heartEmptyRegion = load("ui/heart_empty.png");
    }

    /** Loads a texture with pixel-art (nearest) filtering, in a y-upright region. */
    private static TextureRegion load(String path) {
        Texture texture = new Texture(Gdx.files.internal(path));
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        return region(texture);
    }

    /**
     * Wraps a texture in a region flipped vertically, so the image renders
     * upright in the y-down coordinate system.
     */
    private static TextureRegion region(Texture texture) {
        TextureRegion region = new TextureRegion(texture);
        region.flip(false, true);
        return region;
    }

    /** Clones a region and mirrors it horizontally (for facing left). */
    private static TextureRegion flipped(TextureRegion source) {
        TextureRegion region = new TextureRegion(source);
        region.flip(true, false);
        return region;
    }

    /** Begins a frame with the given y-down projection. */
    public void begin(Matrix4 projection) {
        batch.setProjectionMatrix(projection);
        batch.begin();
    }

    /** Ends a frame. */
    public void end() {
        batch.end();
    }

    // ------------------------------------------------------------------
    // Primitives
    // ------------------------------------------------------------------

    /** Draws a tinted solid rectangle. */
    public void drawSolid(float x, float y, float width, float height,
                          float tintRed, float tintGreen, float tintBlue, float tintAlpha) {
        batch.setColor(tintRed, tintGreen, tintBlue, tintAlpha);
        batch.draw(solidRegion, x, y, width, height);
    }

    /** Draws a tinted textured quad. */
    public void drawRegion(TextureRegion region, float x, float y, float width, float height,
                           float tintRed, float tintGreen, float tintBlue, float tintAlpha) {
        batch.setColor(tintRed, tintGreen, tintBlue, tintAlpha);
        batch.draw(region, x, y, width, height);
    }

    /** Draws bitmap-font text. */
    public void drawText(String text, float x, float y, int scale,
                         float tintRed, float tintGreen, float tintBlue, float tintAlpha) {
        float cursorX = x;
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            for (int row = 0; row < BitmapFont.GLYPH_HEIGHT; row++) {
                for (int column = 0; column < BitmapFont.GLYPH_WIDTH; column++) {
                    if (BitmapFont.isPixelSet(character, column, row)) {
                        drawSolid(cursorX + column * scale, y + row * scale,
                                scale, scale, tintRed, tintGreen, tintBlue, tintAlpha);
                    }
                }
            }
            cursorX += (BitmapFont.GLYPH_WIDTH + BitmapFont.GLYPH_SPACING) * scale;
        }
    }

    /** Draws a menu button with an optional pressed highlight. */
    public void drawButton(String label, float x, float y, float width, float height, boolean pressed) {
        drawButton(label, x, y, width, height, 1.0f, 1.0f, 1.0f, pressed);
    }

    public void drawButton(String label, float x, float y, float width, float height,
                           float red, float green, float blue, boolean pressed) {
        drawButton(label, x, y, width, height, 2, red, green, blue, pressed);
    }

    /** Draws a menu button whose label uses the given font scale. */
    public void drawButton(String label, float x, float y, float width, float height,
                           int textScale, boolean pressed) {
        drawButton(label, x, y, width, height, textScale, 1.0f, 1.0f, 1.0f, pressed);
    }

    public void drawButton(String label, float x, float y, float width, float height,
                           int textScale, float red, float green, float blue, boolean pressed) {
        float tint = (pressed || pressedAt(x, y, width, height)) ? 1.15f : 1.0f;
        drawRegion(buttonRegion, x, y, width, height,
                red * tint, green * tint, blue * tint, 1.0f);
        float textX = x + (width - BitmapFont.textWidth(label, textScale)) / 2.0f;
        float textY = y + (height - BitmapFont.textHeight(textScale)) / 2.0f;
        drawText(label, textX, textY, textScale, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    /** Draws a selectable option button. */
    public void drawOptionButton(String label, float x, float y, float width, float height,
                                boolean selected, boolean pressed) {
        float base = selected ? 1.0f : (pressed ? 1.05f : 0.72f);
        float green = selected ? 0.96f : base;
        float blue = selected ? 0.72f : base;
        drawRegion(buttonRegion, x, y, width, height, base, green, blue, 1.0f);
        if (selected) {
            drawSolid(x + 4, y + height - 6, width - 8, 3, 0.45f, 0.86f, 0.35f, 1.0f);
        }
        int scale = 2;
        float textX = x + (width - BitmapFont.textWidth(label, scale)) / 2.0f;
        float textY = y + (height - BitmapFont.textHeight(scale)) / 2.0f;
        drawText(label, textX, textY, scale, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    public static boolean contains(float pointX, float pointY, float x, float y, float width, float height) {
        return pointX >= x && pointX < x + width && pointY >= y && pointY < y + height;
    }

    // ------------------------------------------------------------------
    // World rendering
    // ------------------------------------------------------------------

    /** Draws the visible blocks. */
    public void drawWorld(Camera camera, World world) {
        float tileScreenSize = camera.tileScreenSize();
        for (int tileY = camera.minTileY(); tileY <= camera.maxTileY(); tileY++) {
            for (int tileX = camera.minTileX(); tileX <= camera.maxTileX(); tileX++) {
                BlockType block = world.blockAt(tileX, tileY);
                if (block.isAir()) {
                    continue;
                }
                drawRegion(blockRegions.get(block),
                        camera.screenX(tileX * (float) World.TILE_SIZE),
                        camera.screenY(tileY * (float) World.TILE_SIZE),
                        tileScreenSize, tileScreenSize,
                        1.0f, 1.0f, 1.0f, 1.0f);
            }
        }
    }

    /** Draws the other players in a LAN world. */
    public void drawRemotePlayers(Camera camera, List<LanProtocol.PlayerState> remotePlayers,
                                  int localPlayerId, Player localPlayer) {
        if (remotePlayers == null || remotePlayers.isEmpty()) {
            return;
        }
        int frame = (int) ((System.nanoTime() / 220_000_000L) & 1L);
        for (LanProtocol.PlayerState state : remotePlayers) {
            if (state == null || state.id() == localPlayerId) {
                continue;
            }
            TextureRegion sprite = playerRegion(state.walking(), frame, state.facingRight());
            float spriteWidth = sprite.getRegionWidth() * Camera.SCALE;
            float spriteHeight = sprite.getRegionHeight() * Camera.SCALE;
            float bodyWidth = localPlayer.width() * Camera.SCALE;
            float bodyHeight = localPlayer.height() * Camera.SCALE;
            float drawX = camera.screenX(state.x())
                    - (spriteWidth - bodyWidth) * 0.5f;
            float drawY = camera.screenY(state.y()) + bodyHeight - spriteHeight;

            drawRegion(sprite, drawX, drawY, spriteWidth, spriteHeight,
                    0.68f, 0.82f, 1.0f, 1.0f);

            String name = state.name() == null ? "Player" : state.name();
            drawText(name, drawX + (spriteWidth - BitmapFont.textWidth(name, 1)) * 0.5f,
                    drawY - BitmapFont.textHeight(1) - 2,
                    1, 0.85f, 0.93f, 1.0f, 1.0f);
        }
    }

    /** Draws the animated local player. */
    public void drawPlayer(Camera camera, Player player) {
        TextureRegion sprite = playerRegion(player.isWalking(), player.walkFrame(), player.isFacingRight());
        float spriteWidth = sprite.getRegionWidth() * Camera.SCALE;
        float spriteHeight = sprite.getRegionHeight() * Camera.SCALE;

        // Keep the sprite's bottom centered on the player's collision box.
        float drawX = camera.screenX(player.x())
                - (spriteWidth - player.width() * Camera.SCALE) * 0.5f;
        float drawY = camera.screenY(player.y())
                + player.height() * Camera.SCALE - spriteHeight;

        float red = 1.0f;
        float green = player.isDamageFlashing() ? 0.25f : 1.0f;
        float blue = player.isDamageFlashing() ? 0.25f : 1.0f;
        drawRegion(sprite, drawX, drawY, spriteWidth, spriteHeight, red, green, blue, 1.0f);
    }

    private TextureRegion playerRegion(boolean walking, int frame, boolean facingRight) {
        TextureRegion normal;
        TextureRegion flipped;
        if (!walking) {
            normal = playerIdle;
            flipped = playerIdleFlip;
        } else if (frame == 0) {
            normal = playerWalk1;
            flipped = playerWalk1Flip;
        } else {
            normal = playerWalk2;
            flipped = playerWalk2Flip;
        }
        return facingRight ? normal : flipped;
    }

    /** Draws block particles. */
    public void drawParticles(Camera camera, ParticleSystem particles) {
        for (Particle particle : particles.particles()) {
            float size = particle.size() * (Camera.SCALE / 4.0f);
            drawSolid(camera.screenX(particle.x() - particle.size() * 0.5f),
                    camera.screenY(particle.y() - particle.size() * 0.5f),
                    size, size,
                    particle.red(), particle.green(), particle.blue(), particle.alpha());
        }
    }

    /** Highlights the block under the touch cursor. */
    public void drawTileHighlight(Camera camera, int tileX, int tileY) {
        drawSolid(camera.screenX(tileX * (float) World.TILE_SIZE),
                camera.screenY(tileY * (float) World.TILE_SIZE),
                camera.tileScreenSize(), camera.tileScreenSize(),
                1.0f, 1.0f, 1.0f, HIGHLIGHT_ALPHA);
    }

    // ------------------------------------------------------------------
    // HUD rendering
    // ------------------------------------------------------------------

    /** Draws the item hotbar. */
    public void drawHotbar(Hotbar hotbar, int windowWidth, int windowHeight) {
        for (int index = 0; index < hotbar.size(); index++) {
            float slotX = hotbar.slotX(index, windowWidth);
            float slotY = hotbar.slotY(index, windowHeight);
            boolean selected = index == hotbar.selectedIndex();

            if (selected) {
                drawSolid(slotX, slotY, Hotbar.SLOT_SIZE, Hotbar.SLOT_SIZE,
                        1.0f, 0.92f, 0.45f, 1.0f);
            } else {
                drawSolid(slotX, slotY, Hotbar.SLOT_SIZE, Hotbar.SLOT_SIZE,
                        0.05f, 0.05f, 0.05f, 0.85f);
            }

            drawSolid(slotX + SLOT_BORDER_INSET, slotY + SLOT_BORDER_INSET,
                    Hotbar.SLOT_SIZE - SLOT_BORDER_INSET * 2.0f,
                    Hotbar.SLOT_SIZE - SLOT_BORDER_INSET * 2.0f,
                    0.12f, 0.12f, 0.14f, 0.85f);

            if (hotbar.count(index) > 0) {
                float iconX = slotX + (Hotbar.SLOT_SIZE - Hotbar.ICON_SIZE) * 0.5f;
                float iconY = slotY + (Hotbar.SLOT_SIZE - Hotbar.ICON_SIZE) * 0.5f;
                drawRegion(blockRegions.get(hotbar.item(index)), iconX, iconY,
                        Hotbar.ICON_SIZE, Hotbar.ICON_SIZE, 1.0f, 1.0f, 1.0f, 1.0f);
                drawText(Integer.toString(hotbar.count(index)), slotX + 4, slotY + 4,
                        1, 1.0f, 1.0f, 1.0f, 1.0f);
            }
        }
        float buttonX = hotbar.slotX(hotbar.size() - 1, windowWidth) + Hotbar.SLOT_SIZE + Hotbar.SLOT_GAP;
        float buttonY = hotbar.startY(windowHeight);
        drawSolid(buttonX, buttonY, Hotbar.SLOT_SIZE, Hotbar.SLOT_SIZE,
                0.05f, 0.05f, 0.05f, 0.9f);
        drawText("...", buttonX + 18, buttonY + 19, 2, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    /** Draws the survival health hearts. */
    public void drawHealth(Player player, int windowWidth, int windowHeight) {
        float x = HealthBar.startX(windowWidth);
        float y = HealthBar.startY(windowHeight);
        float size = HealthBar.HEART_SIZE;
        float gap = HealthBar.HEART_GAP;

        for (int heart = 0; heart < HealthBar.MAX_HEARTS; heart++) {
            int heartStart = heart * 2;
            TextureRegion texture;
            if (player.health() >= heartStart + 2) {
                texture = heartFullRegion;
            } else if (player.health() == heartStart + 1) {
                texture = heartHalfRegion;
            } else {
                texture = heartEmptyRegion;
            }
            drawRegion(texture, x + heart * (size + gap), y, size, size, 1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    /**
     * Draws recent chat messages above the hotbar. While the native chat
     * dialog is open, the full history stays visible behind it.
     */
    public void drawChatMessages(Chat chat, int width, int height, boolean chatOpen) {
        List<Chat.Message> messages = chat.visibleMessages(chatOpen);
        if (messages.isEmpty()) {
            return;
        }
        float x = 16.0f;
        float bottomY = height - Hotbar.BOTTOM_MARGIN - Hotbar.SLOT_SIZE - 16.0f;
        float lineHeight = 20.0f;
        int messageCount = messages.size();
        float panelHeight = messageCount * lineHeight + 12.0f;
        drawSolid(x - 8, bottomY - panelHeight,
                Math.min(width - 32.0f, 720.0f), panelHeight,
                0.0f, 0.0f, 0.0f, chatOpen ? 0.58f : 0.35f);

        for (int index = 0; index < messageCount; index++) {
            Chat.Message message = messages.get(index);
            float alpha = 1.0f;
            if (!chatOpen) {
                long age = System.nanoTime() - message.createdNanos();
                long fadeStart = Chat.MESSAGE_VISIBLE_NANOS - 2_000_000_000L;
                if (age > fadeStart) {
                    alpha = Math.max(0.0f, 1.0f - (float) (age - fadeStart) / 2_000_000_000L);
                }
            }
            drawText(message.text(), x, bottomY - (messageCount - index) * lineHeight,
                    2, 1.0f, 1.0f, 1.0f, alpha);
        }
    }

    // ------------------------------------------------------------------
    // Overlays
    // ------------------------------------------------------------------

    /** Draws the F3-style debug overlay. */
    public void drawDebugOverlay(Camera camera, World world, Player player, Hotbar hotbar,
                                 float fps, int windowWidth, int windowHeight,
                                 boolean cursorValid, int cursorTileX, int cursorTileY,
                                 String lanStatus) {
        List<String> lines = new ArrayList<>();
        lines.add("KopiBox Pocket v0.1.0");
        lines.add(String.format("FPS: %.0f", fps));
        lines.add(String.format("XYZ: %.2f / %.2f", player.x(), player.y()));
        lines.add("Health: " + player.health() + " / " + player.maxHealth());
        lines.add("Mode: " + player.gameMode().name().toLowerCase()
                + (player.isFlying() ? " (flying)" : ""));
        lines.add(String.format("Fall: %.2f", player.fallDistance()));
        lines.add(String.format("Tile: %d %d", World.tileIndex(player.x()), World.tileIndex(player.y())));
        lines.add("Block: " + hotbar.selectedItem().name());
        lines.add("State: " + (player.isWalking() ? "walking" : "idle"));
        lines.add(String.format("View: %dx%d (%dx%d)", windowWidth, windowHeight,
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));

        if (cursorValid) {
            lines.add("Cursor tile: " + cursorTileX + " " + cursorTileY
                    + " (" + world.blockAt(cursorTileX, cursorTileY).name() + ")");
        }
        if (lanStatus != null) {
            lines.add("LAN: " + lanStatus);
        }

        int scale = 2;
        int padding = 6;
        int lineHeight = BitmapFont.textHeight(scale) + 4;
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, BitmapFont.textWidth(line, scale));
        }
        int x = 8;
        int y = 8;
        drawSolid(x - padding, y - padding,
                width + padding * 2, lines.size() * lineHeight + padding * 2 - 2,
                0.0f, 0.0f, 0.0f, 0.45f);
        for (int i = 0; i < lines.size(); i++) {
            drawText(lines.get(i), x, y + i * lineHeight, scale, 1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    /** Draws the pause menu overlay, including the LAN status and toggle. */
    public void drawPauseMenu(int windowWidth, int windowHeight,
                              boolean lanOpen, boolean lanClient) {
        drawSolid(0, 0, windowWidth, windowHeight, 0.0f, 0.0f, 0.0f, 0.45f);

        float panelX = PauseMenu.panelX(windowWidth);
        float panelY = PauseMenu.panelY(windowHeight);
        drawSolid(panelX, panelY, PauseMenu.panelWidth(), PauseMenu.panelHeight(),
                0.10f, 0.10f, 0.12f, 0.92f);
        drawSolid(panelX, panelY, PauseMenu.panelWidth(), 2,
                1.0f, 1.0f, 1.0f, 0.15f);

        String title = "Paused";
        int titleScale = 3;
        drawText(title,
                (windowWidth - BitmapFont.textWidth(title, titleScale)) / 2.0f,
                panelY + 24,
                titleScale, 1.0f, 1.0f, 1.0f, 1.0f);

        drawButton("Resume", PauseMenu.resumeX(windowWidth), PauseMenu.resumeY(windowHeight),
                PauseMenu.BUTTON_WIDTH, PauseMenu.BUTTON_HEIGHT, false);
        drawButton("Settings", PauseMenu.settingsX(windowWidth), PauseMenu.settingsY(windowHeight),
                PauseMenu.BUTTON_WIDTH, PauseMenu.BUTTON_HEIGHT, false);
        String lanButton = lanClient ? "Connected" : lanOpen ? "Close LAN" : "Open to LAN";
        drawButton(lanButton, PauseMenu.lanX(windowWidth), PauseMenu.lanY(windowHeight),
                PauseMenu.BUTTON_WIDTH, PauseMenu.BUTTON_HEIGHT, false);
        drawButton("Save & Title", PauseMenu.quitX(windowWidth), PauseMenu.quitY(windowHeight),
                PauseMenu.BUTTON_WIDTH, PauseMenu.BUTTON_HEIGHT, false);

        String status = lanClient ? "Connected to server"
                : lanOpen ? "LAN world is open" : "LAN world is closed";
        drawText(status,
                (windowWidth - BitmapFont.textWidth(status, 1)) / 2.0f,
                panelY + PauseMenu.panelHeight() - 46,
                1, 0.65f, 0.85f, 0.70f, 1.0f);
        String hint = "Tap outside to resume";
        drawText(hint,
                (windowWidth - BitmapFont.textWidth(hint, 2)) / 2.0f,
                panelY + PauseMenu.panelHeight() - 28,
                2, 0.85f, 0.85f, 0.85f, 1.0f);
    }

    /** Draws the death screen overlay. */
    public void drawDeathScreen(int windowWidth, int windowHeight) {
        drawSolid(0, 0, windowWidth, windowHeight, 0.12f, 0.0f, 0.0f, 0.62f);
        float panelX = DeathScreen.panelX(windowWidth);
        float panelY = DeathScreen.panelY(windowHeight);
        drawSolid(panelX, panelY, DeathScreen.panelWidth(), DeathScreen.panelHeight(),
                0.10f, 0.06f, 0.07f, 0.96f);
        String title = "You died!";
        int titleScale = 3;
        drawText(title, (windowWidth - BitmapFont.textWidth(title, titleScale)) / 2.0f,
                panelY + 28, titleScale, 1.0f, 0.35f, 0.35f, 1.0f);
        drawButton("Respawn", DeathScreen.respawnX(windowWidth), DeathScreen.respawnY(windowHeight),
                DeathScreen.BUTTON_WIDTH, DeathScreen.BUTTON_HEIGHT, false);
        drawButton("Save & Quit", DeathScreen.quitX(windowWidth), DeathScreen.quitY(windowHeight),
                DeathScreen.BUTTON_WIDTH, DeathScreen.BUTTON_HEIGHT, false);
    }

    // ------------------------------------------------------------------
    // Inventory
    // ------------------------------------------------------------------

    /** Draws the inventory screen with an optional carried stack. */
    public void drawInventory(Hotbar hotbar, Inventory inventory, int windowWidth, int windowHeight,
                              InventoryDrag drag, float dragX, float dragY) {
        float panelX = InventoryMenu.panelX(windowWidth);
        float panelY = InventoryMenu.panelY(windowHeight);
        drawSolid(0, 0, windowWidth, windowHeight, 0.0f, 0.0f, 0.0f, 0.45f);
        drawSolid(panelX, panelY, InventoryMenu.PANEL_WIDTH, InventoryMenu.PANEL_HEIGHT,
                0.10f, 0.10f, 0.12f, 0.96f);
        String title = "Inventory";
        drawText(title, (windowWidth - BitmapFont.textWidth(title, 3)) / 2.0f, panelY + 18,
                3, 1.0f, 1.0f, 1.0f, 1.0f);
        drawText("Main inventory", panelX + 28, panelY + 62, 2, 0.85f, 0.85f, 0.85f, 1.0f);

        for (int index = 0; index < inventory.size(); index++) {
            float x = InventoryMenu.inventorySlotX(windowWidth, index);
            float y = InventoryMenu.inventorySlotY(windowHeight, index);
            boolean source = drag != null && drag.fromInventory && drag.index == index;
            drawSlot(x, y, source);
            if (!source && inventory.item(index) != null && inventory.count(index) > 0) {
                drawSlotItem(inventory.item(index), inventory.count(index), x, y);
            }
        }

        drawText("Hotbar", panelX + 28, panelY + InventoryMenu.HOTBAR_LABEL_Y, 2,
                0.85f, 0.85f, 0.85f, 1.0f);
        for (int index = 0; index < hotbar.size(); index++) {
            float x = InventoryMenu.hotbarSlotX(windowWidth, index);
            float y = InventoryMenu.hotbarSlotY(windowHeight);
            boolean source = drag != null && !drag.fromInventory && drag.index == index;
            drawSlot(x, y, source);
            if (index == hotbar.selectedIndex()) {
                drawSolid(x, y, InventoryMenu.SLOT_SIZE, 2, 1.0f, 0.92f, 0.45f, 1.0f);
            }
            if (!source && hotbar.count(index) > 0) {
                drawSlotItem(hotbar.item(index), hotbar.count(index), x, y);
            }
        }

        drawText("Tap to pick up, tap to drop. Long-press moves a stack.",
                panelX + 28, panelY + InventoryMenu.PANEL_HEIGHT - 24,
                2, 0.85f, 0.85f, 0.85f, 1.0f);

        if (drag != null && drag.item != null && drag.count > 0) {
            drawRegion(blockRegions.get(drag.item), dragX - 20, dragY - 20, 40, 40, 1.0f, 1.0f, 1.0f, 0.95f);
            drawText(Integer.toString(drag.count), dragX - 22, dragY - 22, 1, 1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    private void drawSlot(float x, float y, boolean source) {
        drawSolid(x, y, InventoryMenu.SLOT_SIZE, InventoryMenu.SLOT_SIZE,
                0.06f, 0.06f, 0.08f, source ? 0.45f : 1.0f);
    }

    private void drawSlotItem(BlockType item, int count, float x, float y) {
        drawRegion(blockRegions.get(item), x + 8, y + 8, 40, 40, 1.0f, 1.0f, 1.0f, 1.0f);
        drawText(Integer.toString(count), x + 4, y + 4, 1, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    /** An item stack being moved between inventory slots. */
    public static final class InventoryDrag {
        public final boolean fromInventory;
        public final int index;
        public final BlockType item;
        public final int count;

        public InventoryDrag(boolean fromInventory, int index, BlockType item, int count) {
            this.fromInventory = fromInventory;
            this.index = index;
            this.item = item;
            this.count = count;
        }
    }

    // ------------------------------------------------------------------
    // Menu screens
    // ------------------------------------------------------------------

    /** Draws the title screen. */
    public void drawTitleScreen(int windowWidth, int windowHeight) {
        // simple ground strip for a bit of flavor
        drawSolid(0, windowHeight - 96, windowWidth, 96, 0.45f, 0.33f, 0.22f, 1.0f);
        drawSolid(0, windowHeight - 96, windowWidth, 16, 0.37f, 0.66f, 0.23f, 1.0f);

        float logoScale = Math.max(6.0f, Math.min(windowWidth / 180.0f, 10.0f));
        float logoWidth = logoRegion.getRegionWidth() * logoScale;
        float logoHeight = logoRegion.getRegionHeight() * logoScale;
        float logoX = (windowWidth - logoWidth) / 2.0f;
        float logoY = windowHeight * 0.22f - logoHeight / 2.0f;
        drawRegion(logoRegion, logoX, logoY, logoWidth, logoHeight, 1.0f, 1.0f, 1.0f, 1.0f);

        String subtitle = "Pocket Edition";
        drawText(subtitle,
                (windowWidth - BitmapFont.textWidth(subtitle, 2)) / 2.0f,
                logoY + logoHeight + 18,
                2, 0.15f, 0.15f, 0.18f, 1.0f);

        String[] labels = {"New World", "Load World", "Join Server", "Settings", "Quit"};
        for (int index = 0; index < labels.length; index++) {
            drawButton(labels[index], TitleButton.x(windowWidth),
                    TitleButton.y(windowWidth, windowHeight, index),
                    TitleButton.WIDTH, TitleButton.HEIGHT, false);
        }

        String version = "KopiBox Pocket v0.1.0";
        drawText(version, 10, windowHeight - 18, 1, 0.20f, 0.35f, 0.50f, 1.0f);
    }

    /** Title-screen button metrics (stacked vertically, centered). */
    public static final class TitleButton {
        public static final float WIDTH = 240.0f;
        public static final float HEIGHT = 48.0f;
        public static final float GAP = 16.0f;
        public static final float FIRST_Y_FRACTION = 0.44f;

        private TitleButton() {
        }

        public static float y(int windowWidth, int windowHeight, int index) {
            return windowHeight * FIRST_Y_FRACTION + index * (HEIGHT + GAP);
        }

        public static float x(int windowWidth) {
            return (windowWidth - WIDTH) / 2.0f;
        }
    }

    /** Draws the create-new-world screen. */
    public void drawNewWorldScreen(NewWorldScreen screen, int windowWidth, int windowHeight) {
        drawSolid(0, windowHeight - 96, windowWidth, 96, 0.45f, 0.33f, 0.22f, 1.0f);
        drawSolid(0, windowHeight - 96, windowWidth, 16, 0.37f, 0.66f, 0.23f, 1.0f);

        float panelX = NewWorldScreen.panelX(windowWidth);
        float panelY = NewWorldScreen.panelY(windowHeight);
        drawSolid(panelX, panelY, NewWorldScreen.PANEL_WIDTH, NewWorldScreen.PANEL_HEIGHT,
                0.10f, 0.10f, 0.12f, 0.94f);
        drawSolid(panelX, panelY, NewWorldScreen.PANEL_WIDTH, 2,
                1.0f, 1.0f, 1.0f, 0.15f);

        String title = "Create New World";
        drawText(title, (windowWidth - BitmapFont.textWidth(title, 3)) / 2.0f, panelY + 20,
                3, 1.0f, 1.0f, 1.0f, 1.0f);

        float fieldX = NewWorldScreen.nameFieldX(windowWidth);
        float fieldY = NewWorldScreen.nameFieldY(windowHeight);
        drawText("World Name (tap to type)", panelX + NewWorldScreen.INSET, panelY + NewWorldScreen.NAME_LABEL_Y,
                2, 0.88f, 0.88f, 0.88f, 1.0f);
        drawSolid(fieldX, fieldY, NewWorldScreen.FIELD_WIDTH, NewWorldScreen.FIELD_HEIGHT,
                0.04f, 0.04f, 0.05f, 1.0f);
        float border = screen.isNameFocused() ? 0.90f : 0.18f;
        float borderBlue = screen.isNameFocused() ? 0.35f : 0.18f;
        drawSolid(fieldX, fieldY, NewWorldScreen.FIELD_WIDTH, 2,
                1.0f, border, borderBlue, 1.0f);
        String nameText = screen.name().isEmpty() ? "My World" : screen.name();
        float nameAlpha = screen.name().isEmpty() ? 0.45f : 1.0f;
        drawText(nameText, fieldX + 10, fieldY + 12, 2, 1.0f, 1.0f, 1.0f, nameAlpha);

        drawText("Game Mode", panelX + NewWorldScreen.INSET, panelY + NewWorldScreen.MODE_LABEL_Y,
                2, 0.88f, 0.88f, 0.88f, 1.0f);
        drawOptionButton("Survival",
                NewWorldScreen.survivalX(windowWidth), NewWorldScreen.modeY(windowHeight),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.OPTION_HEIGHT,
                screen.gameMode() == GameMode.SURVIVAL, false);
        drawOptionButton("Building",
                NewWorldScreen.buildingX(windowWidth), NewWorldScreen.modeY(windowHeight),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.OPTION_HEIGHT,
                screen.gameMode() == GameMode.BUILDING, false);

        drawText("World Type", panelX + NewWorldScreen.INSET, panelY + NewWorldScreen.TERRAIN_LABEL_Y,
                2, 0.88f, 0.88f, 0.88f, 1.0f);
        drawOptionButton("Terrain",
                NewWorldScreen.terrainX(windowWidth), NewWorldScreen.terrainY(windowHeight),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.OPTION_HEIGHT,
                !screen.flat(), false);
        drawOptionButton("Flat",
                NewWorldScreen.flatX(windowWidth), NewWorldScreen.terrainY(windowHeight),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.OPTION_HEIGHT,
                screen.flat(), false);

        drawButton("Create World", NewWorldScreen.createX(windowWidth), NewWorldScreen.actionY(windowHeight),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.ACTION_HEIGHT, false);
        drawButton("Back", NewWorldScreen.backX(windowWidth), NewWorldScreen.actionY(windowHeight),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.ACTION_HEIGHT, false);
    }

    /** Draws the load-world screen. */
    public void drawLoadWorldScreen(LoadWorldScreen screen, int windowWidth, int windowHeight) {
        drawSolid(0, windowHeight - 96, windowWidth, 96, 0.45f, 0.33f, 0.22f, 1.0f);
        drawSolid(0, windowHeight - 96, windowWidth, 16, 0.37f, 0.66f, 0.23f, 1.0f);

        float panelX = LoadWorldScreen.panelX(windowWidth);
        float panelY = LoadWorldScreen.panelY(windowHeight);
        drawSolid(panelX, panelY, LoadWorldScreen.PANEL_WIDTH, LoadWorldScreen.PANEL_HEIGHT,
                0.10f, 0.10f, 0.12f, 0.94f);
        drawSolid(panelX, panelY, LoadWorldScreen.PANEL_WIDTH, 2,
                1.0f, 1.0f, 1.0f, 0.15f);

        String title = "Load World";
        drawText(title, (windowWidth - BitmapFont.textWidth(title, 3)) / 2.0f, panelY + 20,
                3, 1.0f, 1.0f, 1.0f, 1.0f);

        if (screen.isEmpty()) {
            String message = "No worlds found.";
            drawText(message, (windowWidth - BitmapFont.textWidth(message, 2)) / 2.0f,
                    panelY + 170, 2, 0.9f, 0.9f, 0.9f, 1.0f);
            String hint = "Create one from the title screen.";
            drawText(hint, (windowWidth - BitmapFont.textWidth(hint, 2)) / 2.0f,
                    panelY + 198, 2, 0.75f, 0.75f, 0.75f, 1.0f);
        } else {
            for (int row = 0; row < screen.visibleCount(); row++) {
                WorldStore.WorldEntry world = screen.worldAt(row);
                if (world == null) {
                    continue;
                }
                float rowX = LoadWorldScreen.rowX(windowWidth);
                float rowY = LoadWorldScreen.rowY(windowHeight, row);
                boolean selected = screen.scrollOffset() + row == screen.selectedIndex();
                float bg = selected ? 0.24f : 0.08f;
                drawSolid(rowX, rowY, LoadWorldScreen.LIST_WIDTH, LoadWorldScreen.ROW_HEIGHT,
                        bg, bg, selected ? 0.16f : bg, 0.96f);
                drawSolid(rowX, rowY, LoadWorldScreen.LIST_WIDTH, 2,
                        1.0f, 1.0f, 1.0f, selected ? 0.25f : 0.08f);
                drawText(world.name(), rowX + 12, rowY + 8, 2, 1.0f, 1.0f, 1.0f, 1.0f);
                String modeName = world.metadata().gameMode().name().toLowerCase();
                String details = modeName + (world.metadata().flat() ? ", flat" : ", terrain");
                drawText(details, rowX + 12, rowY + 26, 1, 0.78f, 0.78f, 0.78f, 1.0f);
                String lastPlayed = "Last played: " + LoadWorldScreen.lastPlayedText(world.lastPlayed());
                drawText(lastPlayed, rowX + 12, rowY + 39, 1, 0.68f, 0.68f, 0.68f, 1.0f);
                drawRowDeleteButton(LoadWorldScreen.deleteButtonX(windowWidth),
                        LoadWorldScreen.deleteButtonY(windowHeight, row));
            }
            if (screen.maxScroll() > 0) {
                float trackX = LoadWorldScreen.rowX(windowWidth)
                        + LoadWorldScreen.LIST_WIDTH + 6.0f;
                float trackY = LoadWorldScreen.rowY(windowHeight, 0);
                float trackHeight = screen.visibleCount()
                        * (LoadWorldScreen.ROW_HEIGHT + LoadWorldScreen.ROW_GAP)
                        - LoadWorldScreen.ROW_GAP;
                drawSolid(trackX, trackY, 4, trackHeight, 1.0f, 1.0f, 1.0f, 0.15f);
                float thumbHeight = trackHeight * LoadWorldScreen.MAX_VISIBLE_WORLDS
                        / (float) screen.worlds().size();
                float thumbY = trackY + (trackHeight - thumbHeight)
                        * screen.scrollOffset() / (float) screen.maxScroll();
                drawSolid(trackX, thumbY, 4, thumbHeight, 1.0f, 1.0f, 1.0f, 0.55f);
            }
            String hint = screen.maxScroll() > 0
                    ? "Tap to play. Swipe or scroll. X deletes."
                    : "Tap a world to play. X deletes.";
            drawText(hint, (windowWidth - BitmapFont.textWidth(hint, 1)) / 2.0f,
                    panelY + LoadWorldScreen.HINT_Y, 1, 0.72f, 0.72f, 0.72f, 1.0f);
        }

        drawButton("Back", LoadWorldScreen.backX(windowWidth), LoadWorldScreen.backY(windowHeight),
                LoadWorldScreen.BUTTON_WIDTH, LoadWorldScreen.BUTTON_HEIGHT, false);
        drawDeleteConfirmation(screen, windowWidth, windowHeight);
    }

    private void drawRowDeleteButton(float x, float y) {
        float size = LoadWorldScreen.DELETE_BUTTON_SIZE;
        drawSolid(x, y, size, size, 0.46f, 0.10f, 0.10f, 1.0f);
        drawText("X", x + (size - BitmapFont.textWidth("X", 2)) / 2.0f,
                y + (size - BitmapFont.textHeight(2)) / 2.0f,
                2, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    private void drawDeleteConfirmation(LoadWorldScreen screen, int windowWidth, int windowHeight) {
        WorldStore.WorldEntry world = screen.pendingDeleteWorld();
        if (world == null) {
            return;
        }
        float x = LoadWorldScreen.confirmX(windowWidth);
        float y = LoadWorldScreen.confirmY(windowHeight);

        drawSolid(0, 0, windowWidth, windowHeight, 0.0f, 0.0f, 0.0f, 0.55f);
        drawSolid(x, y, LoadWorldScreen.CONFIRM_WIDTH, LoadWorldScreen.CONFIRM_HEIGHT,
                0.14f, 0.09f, 0.11f, 0.98f);
        drawSolid(x, y, LoadWorldScreen.CONFIRM_WIDTH, 2,
                1.0f, 0.55f, 0.55f, 0.35f);

        String title = "Delete World?";
        drawText(title, (windowWidth - BitmapFont.textWidth(title, 3)) / 2.0f, y + 18,
                3, 1.0f, 1.0f, 1.0f, 1.0f);

        String name = world.name();
        if (name.length() > 17) {
            name = name.substring(0, 17) + "...";
        }
        String prompt = "Delete " + name + "?";
        drawText(prompt, x + 20, y + 52, 2, 1.0f, 1.0f, 1.0f, 1.0f);
        drawText("This cannot be undone.", x + 20, y + 76, 1,
                0.82f, 0.72f, 0.72f, 1.0f);

        drawButton("Delete", LoadWorldScreen.confirmDeleteX(windowWidth),
                LoadWorldScreen.confirmButtonY(windowHeight),
                LoadWorldScreen.CONFIRM_BUTTON_WIDTH, LoadWorldScreen.CONFIRM_BUTTON_HEIGHT,
                1.0f, 0.42f, 0.42f, false);
        drawButton("Cancel", LoadWorldScreen.confirmCancelX(windowWidth),
                LoadWorldScreen.confirmButtonY(windowHeight),
                LoadWorldScreen.CONFIRM_BUTTON_WIDTH, LoadWorldScreen.CONFIRM_BUTTON_HEIGHT, false);
    }

    /** Draws the join-LAN-server screen. */
    public void drawJoinLanScreen(JoinLanScreen screen, int windowWidth, int windowHeight) {
        drawSolid(0, windowHeight - 96, windowWidth, 96, 0.45f, 0.33f, 0.22f, 1.0f);
        drawSolid(0, windowHeight - 96, windowWidth, 16, 0.37f, 0.66f, 0.23f, 1.0f);

        float panelX = JoinLanScreen.panelX(windowWidth);
        float panelY = JoinLanScreen.panelY(windowHeight);
        drawSolid(panelX, panelY, JoinLanScreen.PANEL_WIDTH, JoinLanScreen.PANEL_HEIGHT,
                0.10f, 0.10f, 0.12f, 0.94f);
        drawSolid(panelX, panelY, JoinLanScreen.PANEL_WIDTH, 2, 1.0f, 1.0f, 1.0f, 0.15f);

        String title = "Join Server";
        drawText(title, (windowWidth - BitmapFont.textWidth(title, 3)) / 2.0f,
                panelY + 20, 3, 1.0f, 1.0f, 1.0f, 1.0f);

        drawText("Host Address (tap to type)", panelX + JoinLanScreen.INSET,
                panelY + JoinLanScreen.ADDRESS_LABEL_Y,
                2, 0.88f, 0.88f, 0.88f, 1.0f);
        float fieldX = JoinLanScreen.fieldX(windowWidth);
        float fieldY = JoinLanScreen.fieldY(windowHeight);
        drawSolid(fieldX, fieldY, JoinLanScreen.FIELD_WIDTH, JoinLanScreen.FIELD_HEIGHT,
                0.04f, 0.04f, 0.05f, 1.0f);
        drawSolid(fieldX, fieldY, JoinLanScreen.FIELD_WIDTH, 2,
                1.0f, screen.isAddressFocused() ? 0.35f : 0.18f, 0.35f, 1.0f);
        String address = screen.address().isEmpty() ? JoinLanScreen.DEFAULT_ADDRESS : screen.address();
        drawText(address, fieldX + 10, fieldY + 12, 2, 1.0f, 1.0f, 1.0f, 1.0f);

        drawButton("Join", JoinLanScreen.joinX(windowWidth), JoinLanScreen.actionY(windowHeight),
                JoinLanScreen.OPTION_WIDTH, JoinLanScreen.ACTION_HEIGHT, false);
        drawButton("Back", JoinLanScreen.backX(windowWidth), JoinLanScreen.actionY(windowHeight),
                JoinLanScreen.OPTION_WIDTH, JoinLanScreen.ACTION_HEIGHT, false);

        String status = screen.error();
        if (!status.isEmpty()) {
            String line = status.length() > 64 ? status.substring(0, 64) : status;
            drawText(line, panelX + JoinLanScreen.INSET, panelY + JoinLanScreen.STATUS_Y,
                    1, 1.0f, 0.45f, 0.40f, 1.0f);
        }
        String hint = "IP[:port], e.g. 192.168.1.5:25565";
        drawText(hint, panelX + JoinLanScreen.INSET, panelY + JoinLanScreen.HINT_Y,
                1, 0.75f, 0.75f, 0.80f, 1.0f);
    }

    /** Draws the settings screen. */
    public void drawSettingsScreen(SoundManager sounds, String playerName, String settingsHint,
                                   int windowWidth, int windowHeight) {
        drawSolid(0, windowHeight - 96, windowWidth, 96, 0.45f, 0.33f, 0.22f, 1.0f);
        drawSolid(0, windowHeight - 96, windowWidth, 16, 0.37f, 0.66f, 0.23f, 1.0f);

        float panelX = SettingsMenu.panelX(windowWidth);
        float panelY = SettingsMenu.panelY(windowHeight);
        drawSolid(panelX, panelY, SettingsMenu.PANEL_WIDTH, SettingsMenu.PANEL_HEIGHT,
                0.10f, 0.10f, 0.12f, 0.94f);
        drawSolid(panelX, panelY, SettingsMenu.PANEL_WIDTH, 2,
                1.0f, 1.0f, 1.0f, 0.15f);

        String title = "Settings";
        drawText(title, (windowWidth - BitmapFont.textWidth(title, 3)) / 2.0f, panelY + 24,
                3, 1.0f, 1.0f, 1.0f, 1.0f);

        float volumeY = SettingsMenu.volumeY(windowHeight);
        float buttonX = SettingsMenu.buttonX(windowWidth);
        drawButton("-", buttonX, volumeY,
                SettingsMenu.VOLUME_BUTTON_WIDTH, SettingsMenu.BUTTON_HEIGHT, false);
        String volumeLabel = "Volume: " + sounds.volumePercent() + "%";
        drawText(volumeLabel,
                (windowWidth - BitmapFont.textWidth(volumeLabel, 2)) / 2.0f,
                volumeY + (SettingsMenu.BUTTON_HEIGHT - BitmapFont.textHeight(2)) / 2.0f,
                2, 1.0f, 1.0f, 1.0f, 1.0f);
        drawButton("+", buttonX + SettingsMenu.BUTTON_WIDTH - SettingsMenu.VOLUME_BUTTON_WIDTH,
                volumeY, SettingsMenu.VOLUME_BUTTON_WIDTH, SettingsMenu.BUTTON_HEIGHT, false);

        String nameLabel = "Name: " + (playerName == null ? "" : playerName);
        int nameScale = BitmapFont.textWidth(nameLabel, 2) <= SettingsMenu.BUTTON_WIDTH - 16 ? 2 : 1;
        drawButton(nameLabel, buttonX, SettingsMenu.playerNameY(windowHeight),
                SettingsMenu.BUTTON_WIDTH, SettingsMenu.BUTTON_HEIGHT, nameScale, false);

        drawButton("Back", buttonX, SettingsMenu.backY(windowHeight),
                SettingsMenu.BUTTON_WIDTH, SettingsMenu.BUTTON_HEIGHT, false);

        String hint = settingsHint == null || settingsHint.isEmpty()
                ? "Name takes effect on new worlds and LAN joins"
                : settingsHint;
        drawText(hint, (windowWidth - BitmapFont.textWidth(hint, 1)) / 2.0f,
                panelY + SettingsMenu.PANEL_HEIGHT - 28, 1, 0.82f, 0.82f, 0.82f, 1.0f);
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        batch.dispose();
        solid.dispose();
        for (BlockType type : BlockType.values()) {
            TextureRegion region = blockRegions.get(type);
            if (region != null) {
                region.getTexture().dispose();
            }
        }
        playerIdle.getTexture().dispose();
        playerWalk1.getTexture().dispose();
        playerWalk2.getTexture().dispose();
        buttonRegion.getTexture().dispose();
        logoRegion.getTexture().dispose();
        heartFullRegion.getTexture().dispose();
        heartHalfRegion.getTexture().dispose();
        heartEmptyRegion.getTexture().dispose();
    }
}
