// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Input.TextInputListener;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.IntMap;
import com.badlogic.gdx.utils.ScreenUtils;
import dev.kopibox.pocket.audio.SoundManager;
import dev.kopibox.pocket.client.PlayerSave;
import dev.kopibox.pocket.client.particle.ParticleSystem;
import dev.kopibox.pocket.controls.Hud;
import dev.kopibox.pocket.graphics.Camera;
import dev.kopibox.pocket.net.LanClient;
import dev.kopibox.pocket.net.LanProtocol;
import dev.kopibox.pocket.server.CommandExecutor;
import dev.kopibox.pocket.server.LanServer;
import dev.kopibox.pocket.server.OperatorStore;
import dev.kopibox.pocket.graphics.Renderer;
import dev.kopibox.pocket.util.Haptics;
import dev.kopibox.pocket.ui.Chat;
import dev.kopibox.pocket.ui.Hotbar;
import dev.kopibox.pocket.ui.Inventory;
import dev.kopibox.pocket.ui.InventoryMenu;
import dev.kopibox.pocket.ui.JoinLanScreen;
import dev.kopibox.pocket.ui.LoadWorldScreen;
import dev.kopibox.pocket.ui.NewWorldScreen;
import dev.kopibox.pocket.ui.PauseMenu;
import dev.kopibox.pocket.ui.SettingsMenu;
import dev.kopibox.pocket.ui.DeathScreen;
import dev.kopibox.pocket.util.Logger;
import dev.kopibox.pocket.util.PlayerPreferences;
import dev.kopibox.pocket.world.BlockType;
import dev.kopibox.pocket.world.GameMode;
import dev.kopibox.pocket.world.Player;
import dev.kopibox.pocket.world.PlayerData;
import dev.kopibox.pocket.world.World;
import dev.kopibox.pocket.world.WorldMetadata;
import dev.kopibox.pocket.world.WorldStore;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * KopiBox Pocket Edition entry point.
 *
 * <p>Ports the desktop game loop to a LibGDX {@code render()} loop. The
 * desktop version rendered a 1280x720 window with a top-left origin; this
 * version renders into a virtual view of the same 720-pixel height, extended
 * horizontally to the device's aspect ratio, using a y-down orthographic
 * camera so all original layout code is unchanged.</p>
 *
 * <p>Controls: a virtual W/A/S/D pad (bottom-left) drives movement, action
 * buttons (bottom-right) map the original left/right mouse buttons, E and
 * Escape keys, and world taps place blocks (quick tap) or mine them (press
 * and hold), mirroring the desktop click actions.</p>
 */
public class Main extends ApplicationAdapter implements InputProcessor {

    private static final String NAME = "KopiBox Pocket Edition";
    private static final String VERSION = "0.1.0";

    /** The reference virtual view height, matching the desktop window. */
    private static final float REFERENCE_HEIGHT = 720.0f;
    /** The minimum virtual view width, matching the desktop window. */
    private static final float MIN_REFERENCE_WIDTH = 1280.0f;

    /** A touch shorter than this places a block; holding it mines instead. */
    private static final long HOLD_NANOS = 300_000_000L;
    /** While held, world actions and PLACE/MINE buttons repeat at this rate. */
    private static final long REPEAT_NANOS = 250_000_000L;
    /** Holding an inventory slot for this long quick-moves the stack. */
    private static final long QUICK_MOVE_NANOS = 350_000_000L;
    /** Double-tapping W within this window toggles flight in building mode. */
    private static final double DOUBLE_PRESS_SECONDS = 0.3;
    /** Largest step for physics, matching the desktop frame clamp. */
    private static final double MAX_FRAME_TIME = 0.05;
    /** The world and player state auto-save at least this often. */
    private static final long AUTO_SAVE_NANOS = 30_000_000_000L;
    /** How often the local player's position is broadcast in LAN play. */
    private static final long LAN_MOVE_INTERVAL_NANOS = 50_000_000L;
    /** How often player data (inventory, health, position) is synced. */
    private static final long LAN_DATA_INTERVAL_NANOS = 1_000_000_000L;
    /** How long a pending LAN block action stays valid. */
    private static final long PENDING_LAN_ACTION_NANOS = 3_000_000_000L;

    private enum State {
        TITLE, NEW_WORLD, LOAD_WORLD, JOIN_LAN, SETTINGS, PLAYING
    }

    // --- rendering -----------------------------------------------------
    private Renderer renderer;
    private SoundManager sounds;
    private final Haptics haptics;
    private OrthographicCamera glCamera;
    private Camera viewCamera;
    private Hud hud;
    private int virtualWidth = 1280;
    private int virtualHeight = 720;
    private float minTouchTarget = 76.0f;
    private float fps;

    // --- touch tracking -------------------------------------------------
    private final IntMap<Hud.Button> pointerButtons = new IntMap<>();
    private final IntMap<WorldPress> worldPresses = new IntMap<>();
    private final IntMap<InventoryPress> inventoryPresses = new IntMap<>();
    private final Set<Hud.Button> activeButtons = Hud.newActiveSet();
    private long placeButtonLastNanos;
    private long mineButtonLastNanos;

    // --- menu/screens state ---------------------------------------------
    private State state = State.TITLE;
    private State settingsFrom = State.TITLE;
    private String playerName = PlayerPreferences.DEFAULT_NAME;
    private String settingsHint = "";
    private NewWorldScreen newWorldScreen;
    private LoadWorldScreen loadWorldScreen;
    private JoinLanScreen joinLanScreen;
    private JoinAttempt joinAttempt;

    // --- play session ----------------------------------------------------
    private WorldStore.WorldEntry worldEntry;
    private World world;
    private Player player;
    private Hotbar hotbar;
    private Inventory inventory;
    private ParticleSystem particles;
    private Chat chat;
    private long lastAutoSaveNanos;
    private LanServer lanServer;
    private LanClient lanClient;
    private PendingLanAction pendingLanAction;
    private long lastLanMoveNanos;
    private long lastLanDataNanos;
    private long lastHostDataRevision;
    private boolean paused;
    private boolean chatOpen;
    private boolean debugVisible;
    private boolean inventoryOpen;
    private Renderer.InventoryDrag drag;
    private float dragX;
    private float dragY;

    // --- input bookkeeping -------------------------------------------------
    /** Last tapped world tile, used by the tile highlight and PLACE/MINE. */
    private int cursorTileX;
    private int cursorTileY;
    private boolean cursorValid;
    private double lastWPress = Double.NEGATIVE_INFINITY;
    private float pressedX = Float.NaN;
    private float pressedY = Float.NaN;
    private int loadDragPointer = -1;
    private float loadDragStartY;
    private int loadDragStartOffset;
    private boolean loadDragMoved;

    /** A finger held on the world area: quick tap places, holding mines. */
    private static final class WorldPress {
        int tileX;
        int tileY;
        final long startNanos;
        long lastActionNanos;
        boolean breakMode;

        WorldPress(int tileX, int tileY, long startNanos) {
            this.tileX = tileX;
            this.tileY = tileY;
            this.startNanos = startNanos;
        }
    }

    /** A finger held on an inventory slot: tap picks/drops, holding quick-moves. */
    private static final class InventoryPress {
        final boolean fromInventory;
        final int index;
        final long startNanos;
        boolean acted;

        InventoryPress(boolean fromInventory, int index, long startNanos) {
            this.fromInventory = fromInventory;
            this.index = index;
            this.startNanos = startNanos;
        }
    }

    /** A local block action awaiting the host's authoritative echo. */
    private static final class PendingLanAction {
        final int x;
        final int y;
        final boolean place;
        final BlockType type;
        final int slot;
        final long createdNanos = System.nanoTime();

        PendingLanAction(int x, int y, boolean place, BlockType type, int slot) {
            this.x = x;
            this.y = y;
            this.place = place;
            this.type = type;
            this.slot = slot;
        }
    }

    /** Background LAN connection attempt, polled by the render loop. */
    private static final class JoinAttempt {
        volatile boolean done;
        volatile boolean cancelled;
        volatile LanClient client;
        volatile String error;
    }

    // ---------------------------------------------------------------------
    // Lifecycle
    // ---------------------------------------------------------------------

    /** Creates the game without haptic feedback. */
    public Main() {
        this(Haptics.NONE);
    }

    /**
     * Creates the game with platform-provided haptic feedback.
     *
     * @param haptics the platform's vibration implementation, or
     *                {@link Haptics#NONE}
     */
    public Main(Haptics haptics) {
        this.haptics = haptics == null ? Haptics.NONE : haptics;
    }

    @Override
    public void create() {
        playerName = PlayerPreferences.loadName();
        renderer = new Renderer();
        sounds = new SoundManager();
        hud = new Hud();
        glCamera = new OrthographicCamera();
        viewCamera = new Camera(0.0f, 0.0f, virtualWidth, virtualHeight);
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        Gdx.input.setInputProcessor(this);
        // Route BACK to keyDown instead of letting the system finish the
        // Activity. On Android 16+ (targetSdk 36), predictive back otherwise
        // stops dispatching KEYCODE_BACK to libGDX entirely.
        Gdx.input.setCatchKey(Input.Keys.BACK, true);
    }

    @Override
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        float aspect = (float) width / (float) height;
        virtualHeight = Math.round(REFERENCE_HEIGHT);
        virtualWidth = Math.round(REFERENCE_HEIGHT * aspect);
        if (virtualWidth < MIN_REFERENCE_WIDTH) {
            virtualWidth = Math.round(MIN_REFERENCE_WIDTH);
            virtualHeight = Math.round(MIN_REFERENCE_WIDTH / aspect);
        }
        glCamera.setToOrtho(true, virtualWidth, virtualHeight);
        viewCamera = new Camera(player == null ? 0.0f : player.centerX(),
                player == null ? 0.0f : player.centerY(), virtualWidth, virtualHeight);
        float scaleX = virtualWidth / (float) width;
        float scaleY = virtualHeight / (float) height;
        // 48dp minimum touch target in virtual units, capped to keep the HUD
        // from colliding with the hotbar on very high-density displays.
        float dpToVirtual = Math.max(1.0f, Gdx.graphics.getDensity()) * scaleY;
        minTouchTarget = Math.max(76.0f, Math.min(96.0f, 48.0f * dpToVirtual));
        hud.layout(virtualWidth, virtualHeight,
                Gdx.graphics.getSafeInsetLeft() * scaleX,
                Gdx.graphics.getSafeInsetRight() * scaleX,
                Gdx.graphics.getSafeInsetTop() * scaleY,
                Gdx.graphics.getSafeInsetBottom() * scaleY,
                minTouchTarget);
    }

    /**
     * Saves the active world when the app is backgrounded and shows the
     * pause menu on return.
     */
    @Override
    public void pause() {
        if (state == State.PLAYING && world != null) {
            saveAll();
            paused = true;
            // Native dialogs and overlays can be dismissed by the system while
            // backgrounded without invoking their canceled() callback. Clear
            // them so returning never leaves an un-dismissable overlay.
            chatOpen = false;
            if (chat != null) {
                chat.clearInput();
            }
            inventoryOpen = false;
            drag = null;
            clearTouches();
        }
    }

    @Override
    public void resume() {
        // Nothing to restore: textures are managed and reloaded by LibGDX.
    }

    @Override
    public void dispose() {
        if (state == State.PLAYING && world != null) {
            saveAll();
        }
        closeLan();
        if (renderer != null) {
            renderer.dispose();
        }
        if (sounds != null) {
            sounds.dispose();
        }
    }

    // ---------------------------------------------------------------------
    // Main loop
    // ---------------------------------------------------------------------

    @Override
    public void render() {
        float deltaSeconds = Math.min(Gdx.graphics.getDeltaTime(), (float) MAX_FRAME_TIME);
        if (deltaSeconds > 0.0f) {
            float instantFps = 1.0f / deltaSeconds;
            fps = fps <= 0.0f ? instantFps : fps * 0.9f + instantFps * 0.1f;
        }
        renderer.setPressedPoint(pressedX, pressedY);

        switch (state) {
            case TITLE:
                renderTitle();
                break;
            case NEW_WORLD:
                renderNewWorld();
                break;
            case LOAD_WORLD:
                renderLoadWorld();
                break;
            case JOIN_LAN:
                renderJoinLan();
                break;
            case SETTINGS:
                renderSettings();
                break;
            case PLAYING:
                updatePlaying(deltaSeconds);
                renderPlaying();
                break;
        }
    }

    private void renderTitle() {
        ScreenUtils.clear(Renderer.CLEAR_RED, Renderer.CLEAR_GREEN, Renderer.CLEAR_BLUE, 1.0f);
        renderer.begin(glCamera.combined);
        renderer.drawTitleScreen(virtualWidth, virtualHeight);
        renderer.end();
    }

    private void renderNewWorld() {
        ScreenUtils.clear(Renderer.CLEAR_RED, Renderer.CLEAR_GREEN, Renderer.CLEAR_BLUE, 1.0f);
        renderer.begin(glCamera.combined);
        renderer.drawNewWorldScreen(newWorldScreen, virtualWidth, virtualHeight);
        renderer.end();
    }

    private void renderLoadWorld() {
        ScreenUtils.clear(Renderer.CLEAR_RED, Renderer.CLEAR_GREEN, Renderer.CLEAR_BLUE, 1.0f);
        renderer.begin(glCamera.combined);
        renderer.drawLoadWorldScreen(loadWorldScreen, virtualWidth, virtualHeight);
        renderer.end();
    }

    private void renderJoinLan() {
        JoinAttempt attempt = joinAttempt;
        if (attempt != null && attempt.done) {
            joinAttempt = null;
            if (attempt.client != null) {
                startLanWorld(attempt.client);
                return;
            }
            joinLanScreen.setError(attempt.error);
        }
        ScreenUtils.clear(Renderer.CLEAR_RED, Renderer.CLEAR_GREEN, Renderer.CLEAR_BLUE, 1.0f);
        renderer.begin(glCamera.combined);
        renderer.drawJoinLanScreen(joinLanScreen, virtualWidth, virtualHeight);
        renderer.end();
    }

    private void renderSettings() {
        ScreenUtils.clear(Renderer.CLEAR_RED, Renderer.CLEAR_GREEN, Renderer.CLEAR_BLUE, 1.0f);
        renderer.begin(glCamera.combined);
        renderer.drawSettingsScreen(sounds, playerName, settingsHint, virtualWidth, virtualHeight);
        renderer.end();
    }

    private void updatePlaying(float deltaSeconds) {
        long now = System.nanoTime();
        processLanEvents();
        boolean alive = player.isAlive();
        if (!alive && inventoryOpen) {
            // Clear the item-in-hand when the player dies with the inventory
            // open, so only the death screen remains.
            closeInventory();
        }
        // Like the desktop game, multiplayer keeps running behind the pause
        // menu and chat so other players stay in sync.
        boolean multiplayer = lanClient != null || lanServer != null;
        boolean frozen = (!multiplayer && (paused || chatOpen)) || inventoryOpen || !alive;
        boolean allowActions = !paused && !chatOpen && !inventoryOpen && alive;

        if (allowActions) {
            handleWorldPresses(now);
            handleActionButtons(now);
        } else {
            worldPresses.clear();
        }

        handleInventoryPresses(now);

        if (!frozen) {
            boolean moveLeft = allowActions && (isHeld(Hud.Button.A) || Gdx.input.isKeyPressed(Input.Keys.A));
            boolean moveRight = allowActions && (isHeld(Hud.Button.D) || Gdx.input.isKeyPressed(Input.Keys.D));
            boolean moveUp = allowActions && (isHeld(Hud.Button.W) || Gdx.input.isKeyPressed(Input.Keys.W));
            boolean moveDown = allowActions && (isHeld(Hud.Button.S) || Gdx.input.isKeyPressed(Input.Keys.S));
            player.update(deltaSeconds, moveLeft, moveRight, moveUp, moveDown, world);
            particles.update(deltaSeconds);
            if (now - lastAutoSaveNanos >= AUTO_SAVE_NANOS) {
                saveAll();
                if (lanClient == null) {
                    chat.addMessage("System", "Saved.");
                }
            }
        }
        updateLanMovement();
    }

    // ---------------------------------------------------------------------
    // LAN multiplayer, chat and slash commands
    // ---------------------------------------------------------------------

    /** Applies authoritative events (chat, player data, block changes). */
    private void processLanEvents() {
        if (lanServer != null) {
            for (Object event : lanServer.drainEvents()) {
                if (event instanceof LanProtocol.ChatMessage message) {
                    chat.addMessage(message.sender(), message.message());
                } else if (event instanceof LanProtocol.PlayerDataSync sync
                        && sync.data().name().equalsIgnoreCase(player.name())
                        && sync.revision() > lastHostDataRevision) {
                    lastHostDataRevision = sync.revision();
                    PlayerSave.apply(sync.data(), player, hotbar, inventory);
                }
            }
            return;
        }
        if (lanClient == null) {
            return;
        }
        for (Object event : lanClient.drainEvents()) {
            if (event instanceof LanProtocol.ChatMessage message) {
                chat.addMessage(message.sender(), message.message());
            } else if (event instanceof LanProtocol.PlayerDataSync sync) {
                PlayerSave.apply(sync.data(), player, hotbar, inventory);
                lanClient.acknowledgeRevision(sync.revision());
            } else if (event instanceof LanProtocol.BlockChange change) {
                applyLanBlockChange(change);
            }
        }
    }

    /** Applies a host-echoed block change and resolves a pending local action. */
    private void applyLanBlockChange(LanProtocol.BlockChange change) {
        int tileX = change.x();
        int tileY = change.y();
        BlockType before = world.blockAt(tileX, tileY);
        if (before == change.type()) {
            return;
        }
        world.applyBlock(tileX, tileY, change.type());
        if (change.type().isAir()) {
            particles.spawnBlockBreak(tileX, tileY, before);
            sounds.playBreak();
        } else {
            particles.spawnBlockPlace(tileX, tileY, change.type());
            sounds.playPlace();
        }

        PendingLanAction pending = pendingLanAction;
        if (pending == null) {
            return;
        }
        if (System.nanoTime() - pending.createdNanos > PENDING_LAN_ACTION_NANOS) {
            pendingLanAction = null;
            return;
        }
        if (pending.x != tileX || pending.y != tileY) {
            return;
        }
        boolean survival = player.gameMode() == GameMode.SURVIVAL;
        if (pending.place && survival && change.type() == pending.type
                && before.isAir() && pending.slot >= 0 && pending.slot < hotbar.size()) {
            if (hotbar.count(pending.slot) > 0) {
                hotbar.setCount(pending.slot, hotbar.count(pending.slot) - 1);
            }
        } else if (!pending.place && survival && change.type().isAir()) {
            collectBlockDrop(before);
        }
        pendingLanAction = null;
    }

    /** Broadcasts the local player's position and periodically syncs player data. */
    private void updateLanMovement() {
        long now = System.nanoTime();
        if (now - lastLanMoveNanos < LAN_MOVE_INTERVAL_NANOS) {
            return;
        }
        lastLanMoveNanos = now;
        if (lanServer != null) {
            lanServer.updateLocalPlayer(player);
            if (now - lastLanDataNanos >= LAN_DATA_INTERVAL_NANOS) {
                lastLanDataNanos = now;
                lanServer.updateLocalPlayerData(
                        PlayerSave.capture(player, hotbar, inventory),
                        lastHostDataRevision);
            }
        } else if (lanClient != null) {
            lanClient.sendMove(player);
            if (now - lastLanDataNanos >= LAN_DATA_INTERVAL_NANOS) {
                lastLanDataNanos = now;
                lanClient.sendPlayerData(PlayerSave.capture(player, hotbar, inventory));
            }
        }
    }

    /** @return other players' states for rendering, excluding the local player */
    private List<LanProtocol.PlayerState> remotePlayerStates() {
        if (lanServer != null) {
            return lanServer.remotePlayers();
        }
        if (lanClient != null) {
            return lanClient.playerStates();
        }
        return new ArrayList<>();
    }

    private int localPlayerId() {
        if (lanClient != null) {
            return lanClient.clientId();
        }
        return lanServer != null ? 0 : -1;
    }

    /** Opens or closes the local LAN world from the pause menu. */
    private void toggleLan() {
        if (lanServer != null) {
            if (player != null && hotbar != null && inventory != null) {
                lanServer.updateLocalPlayerData(
                        PlayerSave.capture(player, hotbar, inventory),
                        lastHostDataRevision);
            }
            lanServer.close();
            lanServer = null;
            pendingLanAction = null;
            saveAll();
            chat.addMessage("System", "LAN world closed.");
            return;
        }
        if (lanClient != null) {
            chat.addMessage("System", "LAN clients cannot host a world.");
            return;
        }
        try {
            lanServer = new LanServer(world, worldEntry.directory(),
                    player.x(), player.y(), player.name(), player.gameMode(),
                    LanProtocol.DEFAULT_PORT);
            lastHostDataRevision = 0L;
            lastLanMoveNanos = 0L;
            lastLanDataNanos = 0L;
            chat.addMessage("System", "LAN world open on port " + lanServer.port() + ".");
            if (lanServer.operators().level(player.name()) <= 0) {
                lanServer.operators().set(player.name(), OperatorStore.DEFAULT_OP_LEVEL);
            }
            chat.addMessage("System", "You are now a server operator (level "
                    + lanServer.operators().level(player.name()) + ").");
        } catch (IOException exception) {
            Logger.warn("Could not open LAN world.", exception);
            chat.addMessage("System", "Could not open LAN world on port "
                    + LanProtocol.DEFAULT_PORT + ".");
        }
    }

    /** Closes any active LAN client or host, saving player data first. */
    private void closeLan() {
        if (lanClient != null) {
            if (player != null && hotbar != null && inventory != null) {
                lanClient.sendPlayerData(PlayerSave.capture(player, hotbar, inventory));
            }
            lanClient.close();
            lanClient = null;
        }
        if (lanServer != null) {
            if (player != null && hotbar != null && inventory != null) {
                lanServer.updateLocalPlayerData(
                        PlayerSave.capture(player, hotbar, inventory),
                        lastHostDataRevision);
            }
            lanServer.close();
            lanServer = null;
        }
        pendingLanAction = null;
    }

    /** Begins a play session using a world snapshot received from a LAN host. */
    private void startLanWorld(LanClient client) {
        closeLan();
        worldEntry = null;
        world = client.world();
        hotbar = new Hotbar(BlockType.GRASS, BlockType.DIRT, BlockType.STONE, BlockType.COBBLESTONE,
                BlockType.GRAVEL, BlockType.WOOD_PLANKS, BlockType.WOOD_LOG, BlockType.SAND, BlockType.LEAVES);
        inventory = new Inventory();
        PlayerData data = client.playerData();
        player = new Player(data.x(), data.y(), playerName);
        PlayerSave.apply(data, player, hotbar, inventory);
        player.setDamageListener(amount -> {
            sounds.playHurt();
            haptics.buzz(40);
        });
        particles = new ParticleSystem();
        chat = new Chat();
        chat.addMessage("System", "Connected to " + client.hostName() + ".");
        lanClient = client;
        lastAutoSaveNanos = System.nanoTime();
        lastLanMoveNanos = 0L;
        lastLanDataNanos = 0L;
        lastHostDataRevision = 0L;
        pendingLanAction = null;
        paused = false;
        chatOpen = false;
        debugVisible = false;
        inventoryOpen = false;
        drag = null;
        cursorValid = false;
        clearTouches();
        state = State.PLAYING;
    }

    /** Opens the native text input dialog for chat and slash commands. */
    private void openChat() {
        if (state != State.PLAYING || !player.isAlive() || paused || inventoryOpen || chatOpen) {
            return;
        }
        chatOpen = true;
        chat.clearInput();
        clearTouches();
        Gdx.input.getTextInput(new TextInputListener() {
            @Override
            public void input(String text) {
                if (state == State.PLAYING && chatOpen) {
                    chat.clearInput();
                    if (text != null) {
                        chat.append(text);
                    }
                    submitChat();
                }
                chatOpen = false;
                chat.clearInput();
            }

            @Override
            public void canceled() {
                chatOpen = false;
                chat.clearInput();
            }
        }, "Chat", "", "Message or /command");
    }

    /** Submits the composed chat line, routing commands to the server. */
    private void submitChat() {
        String message = chat.takeInput().trim();
        if (message.isEmpty()) {
            return;
        }
        if (message.startsWith("/")) {
            if (lanClient != null) {
                // The host executes commands and replies via chat.
                lanClient.sendChat(message);
                return;
            }
            handleChatCommand(message);
        } else if (lanClient != null) {
            lanClient.sendChat(message);
        } else if (lanServer != null) {
            lanServer.broadcastChat(player.name(), message);
        } else {
            chat.addMessage(player.name(), message);
        }
    }

    /** Runs slash commands locally in singleplayer or on the LAN host. */
    private void handleChatCommand(String message) {
        if (lanServer != null) {
            // Route host commands through the server so they can target remote players.
            lanServer.executeConsoleCommand(message);
            return;
        }
        final OperatorStore ops = null;
        CommandExecutor.execute(message, new CommandExecutor.Context() {
            @Override public String senderName() { return player.name(); }
            @Override public boolean isConsole() { return false; }
            @Override public boolean isLanHost() { return false; }
            @Override public int permissionLevel() { return 4; } // singleplayer owner
            @Override public OperatorStore operators() { return ops; }
            @Override public void reply(String m) { chat.addMessage("System", m); }
            @Override public void broadcastSystem(String m) { chat.addMessage("System", m); }
            @Override public boolean setGameMode(GameMode mode, String targetName) {
                if (targetName == null || targetName.trim().isEmpty()
                        || targetName.equalsIgnoreCase(player.name())) {
                    player.setGameMode(mode);
                    return true;
                }
                chat.addMessage("System", "You can only change your own game mode in this version.");
                return false;
            }
            @Override public void give(BlockType type, int count) {
                hotbar.setItem(hotbar.selectedIndex(), type, Math.min(count, 999));
            }
            @Override public void give(BlockType type, int count, String target) {
                if (target != null && !target.equalsIgnoreCase(player.name())) {
                    reply("You can only give items to yourself in singleplayer.");
                    return;
                }
                give(type, count);
            }
            @Override public void teleport(float x, float y) { player.setPosition(x, y); }
            @Override public void teleport(float x, float y, String target) {
                if (target != null && !target.equalsIgnoreCase(player.name())) {
                    reply("You can only teleport yourself in singleplayer.");
                    return;
                }
                teleport(x, y);
            }
            @Override public void clearInventory() {
                for (int i = 0; i < hotbar.size(); ++i) {
                    hotbar.setCount(i, 0);
                }
                inventory.clear();
            }
            @Override public void clearInventory(String target) {
                if (target != null && !target.equalsIgnoreCase(player.name())) {
                    reply("You can only clear your own inventory in singleplayer.");
                    return;
                }
                clearInventory();
            }
            @Override public void stopServer() { reply("/stop is for dedicated servers."); }
            @Override public boolean opTarget(String name, int level) { return false; }
            @Override public boolean deopTarget(String name) { return false; }
            @Override public Integer targetLevel(String name) { return 0; }
        });
    }

    /** Launches a background connection attempt from the Join Server screen. */
    private void startJoinAttempt() {
        if (joinAttempt != null) {
            return;
        }
        final String host;
        final int port;
        try {
            host = joinLanScreen.host();
            port = joinLanScreen.port();
        } catch (IllegalArgumentException exception) {
            joinLanScreen.setError(exception.getMessage());
            return;
        }
        final JoinAttempt attempt = new JoinAttempt();
        joinAttempt = attempt;
        joinLanScreen.setError("Connecting...");
        Thread thread = new Thread(() -> {
            LanClient client = null;
            String error = null;
            try {
                client = LanClient.connect(host, port, playerName);
            } catch (LanClient.ConnectionRejectedException exception) {
                error = exception.getMessage();
            } catch (IOException | IllegalArgumentException exception) {
                String detail = exception.getMessage() == null
                        ? "error" : exception.getMessage().replaceAll("\\s+", " ");
                error = "Connection failed: " + detail;
            }
            if (attempt.cancelled && client != null) {
                client.close();
                client = null;
            }
            attempt.client = client;
            attempt.error = error;
            attempt.done = true;
        }, "KopiBox-LAN-Join");
        thread.setDaemon(true);
        thread.start();
    }

    /** Leaves the Join Server screen and cancels any in-flight connection. */
    private void leaveJoinLan() {
        if (joinAttempt != null) {
            joinAttempt.cancelled = true;
            joinAttempt = null;
        }
        state = State.TITLE;
    }

    private void renderPlaying() {
        viewCamera = new Camera(player.centerX(), player.centerY(), virtualWidth, virtualHeight);

        ScreenUtils.clear(Renderer.CLEAR_RED, Renderer.CLEAR_GREEN, Renderer.CLEAR_BLUE, 1.0f);
        renderer.begin(glCamera.combined);
        renderer.drawWorld(viewCamera, world);
        renderer.drawRemotePlayers(viewCamera, remotePlayerStates(), localPlayerId(), player);
        renderer.drawPlayer(viewCamera, player);
        renderer.drawParticles(viewCamera, particles);

        boolean showControls = player.isAlive() && !paused && !inventoryOpen && !chatOpen;
        if (showControls && cursorValid) {
            renderer.drawTileHighlight(viewCamera, cursorTileX, cursorTileY);
        }

        renderer.drawHotbar(hotbar, virtualWidth, virtualHeight);
        if (player.gameMode() == GameMode.SURVIVAL) {
            renderer.drawHealth(player, virtualWidth, virtualHeight);
        }
        if (debugVisible) {
            String lanStatus = lanClient != null ? "client (" + lanClient.hostName() + ")"
                    : lanServer != null ? "host port " + lanServer.port() : "offline";
            renderer.drawDebugOverlay(viewCamera, world, player, hotbar, fps,
                    virtualWidth, virtualHeight, cursorValid, cursorTileX, cursorTileY, lanStatus);
        }
        if (!player.isAlive()) {
            renderer.drawDeathScreen(virtualWidth, virtualHeight);
        } else if (paused) {
            renderer.drawPauseMenu(virtualWidth, virtualHeight, lanServer != null, lanClient != null);
        }
        renderer.drawChatMessages(chat, virtualWidth, virtualHeight, chatOpen);
        if (inventoryOpen) {
            renderer.drawInventory(hotbar, inventory, virtualWidth, virtualHeight, drag, dragX, dragY);
        }
        if (showControls) {
            hud.draw(renderer, activeButtons);
        }
        renderer.end();
    }

    // ---------------------------------------------------------------------
    // Per-frame input follow-up
    // ---------------------------------------------------------------------

    /** Applies hold-to-mine and mining repeats for held world presses. */
    private void handleWorldPresses(long now) {
        for (WorldPress press : worldPresses.values()) {
            long age = now - press.startNanos;
            if (!press.breakMode) {
                if (age >= HOLD_NANOS) {
                    press.breakMode = true;
                    press.lastActionNanos = now;
                    breakBlockAt(press.tileX, press.tileY);
                }
            } else if (now - press.lastActionNanos >= REPEAT_NANOS) {
                press.lastActionNanos = now;
                breakBlockAt(press.tileX, press.tileY);
            }
        }
    }

    /** Repeats PLACE/MINE actions on the targeted tile while held. */
    private void handleActionButtons(long now) {
        if (activeButtons.contains(Hud.Button.PLACE)) {
            if (placeButtonLastNanos == 0L || now - placeButtonLastNanos >= REPEAT_NANOS) {
                placeButtonLastNanos = now;
                if (cursorValid) {
                    placeBlockAt(cursorTileX, cursorTileY);
                }
            }
        } else {
            placeButtonLastNanos = 0L;
        }
        if (activeButtons.contains(Hud.Button.MINE)) {
            if (mineButtonLastNanos == 0L || now - mineButtonLastNanos >= REPEAT_NANOS) {
                mineButtonLastNanos = now;
                if (cursorValid) {
                    breakBlockAt(cursorTileX, cursorTileY);
                }
            }
        } else {
            mineButtonLastNanos = 0L;
        }
    }

    /** Turns long inventory slot presses into stack quick-moves. */
    private void handleInventoryPresses(long now) {
        if (!inventoryOpen || paused || chatOpen || player == null || !player.isAlive()) {
            return;
        }
        Iterator<IntMap.Entry<InventoryPress>> iterator = inventoryPresses.iterator();
        while (iterator.hasNext()) {
            InventoryPress press = iterator.next().value;
            if (press.acted || now - press.startNanos < QUICK_MOVE_NANOS) {
                continue;
            }
            if (drag != null) {
                // Another finger is already carrying a stack: cancel this
                // press rather than letting it quick-move after the drop.
                iterator.remove();
                continue;
            }
            press.acted = true;
            if (press.fromInventory) {
                quickMoveFromInventory(press.index);
            } else {
                quickMoveFromHotbar(press.index);
            }
        }
    }

    // ---------------------------------------------------------------------
    // World actions (ported from the desktop Game#handleMouse)
    // ---------------------------------------------------------------------

    /** Places the selected block, like the desktop left click. */
    private void placeBlockAt(int tileX, int tileY) {
        if (overlapsPlayer(player, tileX, tileY)) {
            return;
        }
        BlockType selected = hotbar.selectedItem();
        boolean survival = player.gameMode() == GameMode.SURVIVAL;
        boolean hasItem = hotbar.selectedCount() > 0;
        if (hasItem && lanClient != null) {
            // The host is authoritative; wait for the echoed BLOCK_CHANGE.
            pendingLanAction = new PendingLanAction(tileX, tileY, true, selected, hotbar.selectedIndex());
            lanClient.sendBlockAction(tileX, tileY, true, selected);
        } else if (hasItem && world.placeBlock(tileX, tileY, selected)) {
            if (survival) {
                hotbar.consumeSelected();
            }
            particles.spawnBlockPlace(tileX, tileY, selected);
            sounds.playPlace();
            haptics.buzz(15);
            if (lanServer != null) {
                lanServer.broadcastBlockChange(tileX, tileY, selected);
            }
        }
    }

    /** Breaks a block, like the desktop right click. */
    private void breakBlockAt(int tileX, int tileY) {
        BlockType broken = world.blockAt(tileX, tileY);
        boolean survival = player.gameMode() == GameMode.SURVIVAL;
        if (lanClient != null) {
            if (broken != null && !broken.isAir() && broken != BlockType.BEDROCK) {
                pendingLanAction = new PendingLanAction(tileX, tileY, false, broken, hotbar.selectedIndex());
                lanClient.sendBlockAction(tileX, tileY, false, broken);
            }
            return;
        }
        if (world.breakBlock(tileX, tileY, !survival)) {
            particles.spawnBlockBreak(tileX, tileY, broken);
            sounds.playBreak();
            haptics.buzz(25);
            if (survival) {
                collectBlockDrop(broken);
            }
            if (lanServer != null) {
                lanServer.broadcastBlockChange(tileX, tileY, BlockType.AIR);
            }
        }
    }

    /** Adds a broken block's drop to the inventory, then the hotbar. */
    private void collectBlockDrop(BlockType broken) {
        if (broken == null) {
            return;
        }
        BlockType drop = broken.dropType();
        if (drop == null) {
            return;
        }
        int remaining = inventory.add(drop, 1);
        if (remaining > 0) {
            hotbar.add(drop, remaining);
        }
    }

    private static boolean overlapsPlayer(Player player, int tileX, int tileY) {
        float tileLeft = (float) tileX * 16.0f;
        float tileTop = (float) tileY * 16.0f;
        float tileRight = tileLeft + 16.0f;
        float tileBottom = tileTop + 16.0f;
        return tileRight > player.x() && tileLeft < player.x() + player.width()
                && tileBottom > player.y() && tileTop < player.y() + player.height();
    }

    // ---------------------------------------------------------------------
    // Inventory (tap to pick/drop, long-press to quick-move)
    // ---------------------------------------------------------------------

    private void quickMoveFromInventory(int index) {
        BlockType item = inventory.item(index);
        int count = inventory.count(index);
        if (item == null || count <= 0) {
            return;
        }
        int moved = count - hotbar.add(item, count);
        if (moved > 0) {
            inventory.set(index, item, count - moved);
        }
    }

    private void quickMoveFromHotbar(int index) {
        if (hotbar.count(index) <= 0) {
            return;
        }
        BlockType item = hotbar.item(index);
        int count = hotbar.count(index);
        int moved = count - inventory.add(item, count);
        if (moved > 0) {
            hotbar.setItem(index, item, count - moved);
        }
    }

    /** Handles a completed tap on an inventory or hotbar row slot. */
    private void tapInventorySlot(boolean fromInventory, int index) {
        if (drag == null) {
            if (!fromInventory) {
                hotbar.select(index);
            }
            if (fromInventory && inventory.item(index) != null && inventory.count(index) > 0) {
                drag = new Renderer.InventoryDrag(true, index, inventory.item(index), inventory.count(index));
            } else if (!fromInventory && hotbar.count(index) > 0) {
                drag = new Renderer.InventoryDrag(false, index, hotbar.item(index), hotbar.count(index));
            }
            return;
        }
        if (drag.fromInventory == fromInventory && drag.index == index) {
            // Dropped back on its own slot.
            drag = null;
            return;
        }
        if (fromInventory) {
            dropToInventory(drag, index);
        } else {
            dropToHotbar(drag, index);
        }
        drag = null;
    }

    private void dropToInventory(Renderer.InventoryDrag drag, int targetIndex) {
        BlockType targetItem = inventory.item(targetIndex);
        int targetCount = inventory.count(targetIndex);
        if (targetItem == drag.item
                && targetCount + drag.count <= Inventory.MAX_STACK_SIZE) {
            inventory.set(targetIndex, drag.item, targetCount + drag.count);
            clearDragSource(drag);
            return;
        }
        if (drag.fromInventory) {
            inventory.set(drag.index, targetItem, targetCount);
        } else {
            hotbar.setItem(drag.index, targetItem, targetCount);
        }
        inventory.set(targetIndex, drag.item, drag.count);
    }

    private void dropToHotbar(Renderer.InventoryDrag drag, int targetIndex) {
        BlockType targetItem = hotbar.count(targetIndex) > 0 ? hotbar.item(targetIndex) : null;
        int targetCount = hotbar.count(targetIndex);
        if (targetItem == drag.item
                && targetCount + drag.count <= Hotbar.MAX_STACK_SIZE) {
            hotbar.setItem(targetIndex, drag.item, targetCount + drag.count);
            clearDragSource(drag);
            return;
        }
        if (drag.fromInventory) {
            inventory.set(drag.index, targetItem, targetCount);
        } else {
            hotbar.setItem(drag.index, targetItem, targetCount);
        }
        hotbar.setItem(targetIndex, drag.item, drag.count);
    }

    private void clearDragSource(Renderer.InventoryDrag drag) {
        if (drag.fromInventory) {
            inventory.set(drag.index, null, 0);
        } else {
            hotbar.setItem(drag.index, null, 0);
        }
    }

    private void openInventory() {
        inventoryOpen = true;
        drag = null;
        inventoryPresses.clear();
        worldPresses.clear();
    }

    private void closeInventory() {
        inventoryOpen = false;
        drag = null;
        inventoryPresses.clear();
    }

    // ---------------------------------------------------------------------
    // Session management
    // ---------------------------------------------------------------------

    /** Starts (or resumes) the world described by the given entry. */
    private void startWorld(WorldStore.WorldEntry entry) {
        closeLan();
        worldEntry = entry;
        WorldMetadata metadata = entry.metadata();
        world = World.loadOrCreate(entry.worldFile(), metadata.flat());

        hotbar = new Hotbar(BlockType.GRASS, BlockType.DIRT, BlockType.STONE, BlockType.COBBLESTONE,
                BlockType.GRAVEL, BlockType.WOOD_PLANKS, BlockType.WOOD_LOG, BlockType.SAND, BlockType.LEAVES);
        inventory = new Inventory();

        int spawnSurfaceY = World.surfaceY(0, metadata.flat());
        player = new Player(0.0f, spawnSurfaceY * 16.0f - 16.0f, playerName);
        PlayerData fallback = PlayerData.defaults(playerName, player.x(), player.y(), metadata.gameMode());
        PlayerSave.apply(PlayerSave.load(entry.directory(), playerName, fallback),
                player, hotbar, inventory);
        player.setDamageListener(amount -> {
            sounds.playHurt();
            haptics.buzz(40);
        });

        particles = new ParticleSystem();
        chat = new Chat();
        chat.addMessage("System", "Welcome to " + entry.name() + "!");
        chat.addMessage("System", "Tap to place, hold to mine.");

        WorldStore.markPlayed(entry);
        lastAutoSaveNanos = System.nanoTime();

        paused = false;
        chatOpen = false;
        debugVisible = false;
        inventoryOpen = false;
        drag = null;
        cursorValid = false;
        clearTouches();
        state = State.PLAYING;
    }

    /** Saves the world and player state, like the desktop quit path. */
    private void saveAll() {
        if (worldEntry == null || world == null || player == null || hotbar == null || inventory == null) {
            return;
        }
        world.save(worldEntry.worldFile());
        PlayerSave.save(worldEntry.directory(), PlayerSave.capture(player, hotbar, inventory));
        WorldStore.markPlayed(worldEntry);
        lastAutoSaveNanos = System.nanoTime();
    }

    /** Returns to the title screen, saving the active world first. */
    private void quitToTitle() {
        saveAll();
        closeLan();
        worldEntry = null;
        world = null;
        player = null;
        hotbar = null;
        inventory = null;
        particles = null;
        chat = null;
        paused = false;
        chatOpen = false;
        inventoryOpen = false;
        drag = null;
        cursorValid = false;
        clearTouches();
        state = State.TITLE;
    }

    private void clearTouches() {
        pointerButtons.clear();
        worldPresses.clear();
        inventoryPresses.clear();
        activeButtons.clear();
        placeButtonLastNanos = 0L;
        mineButtonLastNanos = 0L;
        cursorValid = false;
        lastWPress = Double.NEGATIVE_INFINITY;
        loadDragPointer = -1;
        loadDragMoved = false;
        pressedX = Float.NaN;
        pressedY = Float.NaN;
    }

    // ---------------------------------------------------------------------
    // InputProcessor: multi-touch routing
    // ---------------------------------------------------------------------

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        float vx = toVirtualX(screenX);
        float vy = toVirtualY(screenY);
        pressedX = vx;
        pressedY = vy;
        if (state != State.PLAYING) {
            haptics.buzz(6);
        }
        switch (state) {
            case TITLE:
                touchDownTitle(vx, vy);
                break;
            case NEW_WORLD:
                touchDownNewWorld(vx, vy);
                break;
            case LOAD_WORLD:
                touchDownLoadWorld(vx, vy, pointer);
                break;
            case JOIN_LAN:
                touchDownJoinLan(vx, vy);
                break;
            case SETTINGS:
                touchDownSettings(vx, vy);
                break;
            case PLAYING:
                touchDownPlaying(vx, vy, pointer, button);
                break;
        }
        return true;
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        clearPressedPoint();
        if (state == State.LOAD_WORLD) {
            touchUpLoadWorld(toVirtualX(screenX), toVirtualY(screenY), pointer);
            return true;
        }
        if (state != State.PLAYING) {
            return true;
        }
        Hud.Button held = pointerButtons.remove(pointer);
        if (held != null && held != Hud.Button.NONE && !pointerButtons.containsValue(held, false)) {
            activeButtons.remove(held);
        }

        WorldPress press = worldPresses.remove(pointer);
        if (press != null) {
            // A quick tap places a block; long presses already mined.
            if (!press.breakMode) {
                placeBlockAt(press.tileX, press.tileY);
            }
        }

        InventoryPress inventoryPress = inventoryPresses.remove(pointer);
        if (inventoryPress != null && inventoryOpen && !inventoryPress.acted) {
            if (drag == null) {
                tapInventorySlot(inventoryPress.fromInventory, inventoryPress.index);
            } else {
                float vx = toVirtualX(screenX);
                float vy = toVirtualY(screenY);
                int invIndex = InventoryMenu.inventorySlotAt(vx, vy, virtualWidth, virtualHeight);
                int hotbarIndex = invIndex < 0
                        ? InventoryMenu.hotbarSlotAt(vx, vy, virtualWidth, virtualHeight, hotbar.size())
                        : -1;
                if (invIndex >= 0) {
                    tapInventorySlot(true, invIndex);
                } else if (hotbarIndex >= 0) {
                    tapInventorySlot(false, hotbarIndex);
                }
            }
        }
        return true;
    }

    private void clearPressedPoint() {
        pressedX = Float.NaN;
        pressedY = Float.NaN;
    }

    @Override
    public boolean touchCancelled(int screenX, int screenY, int pointer, int button) {
        // The system cancelled this pointer (e.g. palm rejection): release it
        // without triggering the quick-tap place action.
        clearPressedPoint();
        if (loadDragPointer == pointer) {
            loadDragPointer = -1;
            loadDragMoved = false;
        }
        if (state != State.PLAYING) {
            return true;
        }
        Hud.Button held = pointerButtons.remove(pointer);
        if (held != null && !pointerButtons.containsValue(held, false)) {
            activeButtons.remove(held);
        }
        worldPresses.remove(pointer);
        inventoryPresses.remove(pointer);
        return true;
    }

    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        if (state == State.LOAD_WORLD) {
            touchDragLoadWorld(toVirtualY(screenY), pointer);
            return true;
        }
        if (state != State.PLAYING) {
            return true;
        }
        float vx = toVirtualX(screenX);
        float vy = toVirtualY(screenY);

        Hud.Button held = pointerButtons.get(pointer);
        if (held != null) {
            // Let a finger slide between d-pad directions without lifting.
            switch (held) {
                case W:
                case A:
                case S:
                case D: {
                    Hud.Button slid = hud.dpadButtonAt(vx, vy);
                    if (slid != Hud.Button.NONE && slid != held) {
                        if (!pointerButtons.containsValue(held, false)) {
                            activeButtons.remove(held);
                        }
                        pointerButtons.put(pointer, slid);
                        activeButtons.add(slid);
                        if (slid == Hud.Button.W) {
                            onUpJustPressed();
                        }
                    }
                    break;
                }
                default:
                    break;
            }
        }

        WorldPress press = worldPresses.get(pointer);
        if (press != null) {
            press.tileX = World.tileIndex(viewCamera.worldX(vx));
            press.tileY = World.tileIndex(viewCamera.worldY(vy));
            cursorTileX = press.tileX;
            cursorTileY = press.tileY;
        }

        InventoryPress inventoryPress = inventoryPresses.get(pointer);
        if (inventoryPress != null) {
            boolean stillOnSlot = inventoryPress.fromInventory
                    ? InventoryMenu.inventorySlotAt(vx, vy, virtualWidth, virtualHeight) == inventoryPress.index
                    : InventoryMenu.hotbarSlotAt(vx, vy, virtualWidth, virtualHeight, hotbar.size()) == inventoryPress.index;
            if (!stillOnSlot) {
                inventoryPress.acted = true;
            }
        }

        if (inventoryOpen) {
            dragX = vx;
            dragY = vy;
        }
        return true;
    }

    // --- per-state touch routing -----------------------------------------

    private void touchDownTitle(float vx, float vy) {
        float buttonX = Renderer.TitleButton.x(virtualWidth);
        for (int index = 0; index < 5; index++) {
            float y = Renderer.TitleButton.y(virtualWidth, virtualHeight, index);
            if (Renderer.contains(vx, vy, buttonX, y, Renderer.TitleButton.WIDTH, Renderer.TitleButton.HEIGHT)) {
                switch (index) {
                    case 0:
                        newWorldScreen = new NewWorldScreen();
                        state = State.NEW_WORLD;
                        break;
                    case 1:
                        loadWorldScreen = new LoadWorldScreen();
                        state = State.LOAD_WORLD;
                        break;
                    case 2:
                        joinLanScreen = new JoinLanScreen();
                        joinAttempt = null;
                        state = State.JOIN_LAN;
                        break;
                    case 3:
                        settingsFrom = State.TITLE;
                        settingsHint = "";
                        state = State.SETTINGS;
                        break;
                    case 4:
                        Gdx.app.exit();
                        break;
                }
                return;
            }
        }
    }

    private void touchDownJoinLan(float vx, float vy) {
        int w = virtualWidth;
        int h = virtualHeight;
        if (Renderer.contains(vx, vy, JoinLanScreen.fieldX(w), JoinLanScreen.fieldY(h),
                JoinLanScreen.FIELD_WIDTH, JoinLanScreen.FIELD_HEIGHT)) {
            promptForServerAddress();
            return;
        }
        if (Renderer.contains(vx, vy, JoinLanScreen.joinX(w), JoinLanScreen.actionY(h),
                JoinLanScreen.OPTION_WIDTH, JoinLanScreen.ACTION_HEIGHT)) {
            if (joinAttempt == null) {
                startJoinAttempt();
            }
            return;
        }
        if (Renderer.contains(vx, vy, JoinLanScreen.backX(w), JoinLanScreen.actionY(h),
                JoinLanScreen.OPTION_WIDTH, JoinLanScreen.ACTION_HEIGHT)) {
            leaveJoinLan();
        }
    }

    /** Opens the native text-input dialog for the LAN server address. */
    private void promptForServerAddress() {
        final JoinLanScreen screen = joinLanScreen;
        Gdx.input.getTextInput(new TextInputListener() {
            @Override
            public void input(String text) {
                if (state == State.JOIN_LAN && joinLanScreen == screen) {
                    screen.setAddress(text == null ? "" : text);
                    screen.setAddressFocused(false);
                }
            }

            @Override
            public void canceled() {
                screen.setAddressFocused(false);
            }
        }, "Server Address", joinLanScreen.address(), "IP[:port]");
    }

    private void touchDownNewWorld(float vx, float vy) {
        int w = virtualWidth;
        int h = virtualHeight;
        if (Renderer.contains(vx, vy, NewWorldScreen.nameFieldX(w), NewWorldScreen.nameFieldY(h),
                NewWorldScreen.FIELD_WIDTH, NewWorldScreen.FIELD_HEIGHT)) {
            newWorldScreen.setNameFocused(true);
            promptForWorldName();
            return;
        }
        if (Renderer.contains(vx, vy, NewWorldScreen.survivalX(w), NewWorldScreen.modeY(h),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.OPTION_HEIGHT)) {
            newWorldScreen.setGameMode(GameMode.SURVIVAL);
            return;
        }
        if (Renderer.contains(vx, vy, NewWorldScreen.buildingX(w), NewWorldScreen.modeY(h),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.OPTION_HEIGHT)) {
            newWorldScreen.setGameMode(GameMode.BUILDING);
            return;
        }
        if (Renderer.contains(vx, vy, NewWorldScreen.terrainX(w), NewWorldScreen.terrainY(h),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.OPTION_HEIGHT)) {
            newWorldScreen.setFlat(false);
            return;
        }
        if (Renderer.contains(vx, vy, NewWorldScreen.flatX(w), NewWorldScreen.terrainY(h),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.OPTION_HEIGHT)) {
            newWorldScreen.setFlat(true);
            return;
        }
        if (Renderer.contains(vx, vy, NewWorldScreen.createX(w), NewWorldScreen.actionY(h),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.ACTION_HEIGHT)) {
            createNewWorld();
            return;
        }
        if (Renderer.contains(vx, vy, NewWorldScreen.backX(w), NewWorldScreen.actionY(h),
                NewWorldScreen.OPTION_WIDTH, NewWorldScreen.ACTION_HEIGHT)) {
            state = State.TITLE;
        }
    }

    /** Opens the native text-input dialog for the world name. */
    private void promptForWorldName() {
        final NewWorldScreen screen = newWorldScreen;
        Gdx.input.getTextInput(new TextInputListener() {
            @Override
            public void input(String text) {
                if (state == State.NEW_WORLD && newWorldScreen == screen) {
                    screen.clear();
                    screen.append(text == null ? "" : text);
                    screen.setNameFocused(false);
                }
            }

            @Override
            public void canceled() {
                screen.setNameFocused(false);
            }
        }, "World Name", newWorldScreen.name(), "Enter a world name");
    }

    private void createNewWorld() {
        String name = newWorldScreen.name().trim().isEmpty()
                ? "New World" : newWorldScreen.name().trim();
        WorldStore.WorldEntry entry = WorldStore.createWorld(
                name, newWorldScreen.gameMode(), newWorldScreen.flat());
        startWorld(entry);
    }

    private void touchDownLoadWorld(float vx, float vy, int pointer) {
        int w = virtualWidth;
        int h = virtualHeight;
        if (loadWorldScreen.isConfirmingDelete()) {
            if (Renderer.contains(vx, vy, LoadWorldScreen.confirmDeleteX(w), LoadWorldScreen.confirmButtonY(h),
                    LoadWorldScreen.CONFIRM_BUTTON_WIDTH, LoadWorldScreen.CONFIRM_BUTTON_HEIGHT)) {
                deletePendingWorld();
            } else if (Renderer.contains(vx, vy, LoadWorldScreen.confirmCancelX(w), LoadWorldScreen.confirmButtonY(h),
                    LoadWorldScreen.CONFIRM_BUTTON_WIDTH, LoadWorldScreen.CONFIRM_BUTTON_HEIGHT)) {
                loadWorldScreen.cancelDelete();
            }
            return;
        }
        if (Renderer.contains(vx, vy, LoadWorldScreen.backX(w), LoadWorldScreen.backY(h),
                LoadWorldScreen.BUTTON_WIDTH, LoadWorldScreen.BUTTON_HEIGHT)) {
            state = State.TITLE;
            return;
        }
        // Defer list interactions to touchUp so a vertical swipe scrolls
        // instead of immediately opening the world under the finger.
        loadDragPointer = pointer;
        loadDragStartY = vy;
        loadDragStartOffset = loadWorldScreen.scrollOffset();
        loadDragMoved = false;
    }

    private void touchDragLoadWorld(float vy, int pointer) {
        if (loadDragPointer != pointer || loadWorldScreen.isConfirmingDelete()) {
            return;
        }
        float deltaY = vy - loadDragStartY;
        if (!loadDragMoved && Math.abs(deltaY) < 10.0f) {
            return;
        }
        loadDragMoved = true;
        int rows = Math.round(-deltaY / (LoadWorldScreen.ROW_HEIGHT + LoadWorldScreen.ROW_GAP));
        loadWorldScreen.setScrollOffset(loadDragStartOffset + rows);
    }

    private void touchUpLoadWorld(float vx, float vy, int pointer) {
        if (loadDragPointer != pointer) {
            return;
        }
        boolean moved = loadDragMoved;
        loadDragPointer = -1;
        loadDragMoved = false;
        if (moved || loadWorldScreen.isConfirmingDelete()) {
            return;
        }
        int w = virtualWidth;
        int h = virtualHeight;
        int deleteRow = loadWorldScreen.deleteButtonAt(vx, vy, w, h);
        if (deleteRow >= 0) {
            WorldStore.WorldEntry world = loadWorldScreen.worldAt(deleteRow);
            if (world != null) {
                loadWorldScreen.requestDelete(world);
            }
            return;
        }
        int row = loadWorldScreen.rowAt(vx, vy, w, h);
        if (row >= 0) {
            WorldStore.WorldEntry world = loadWorldScreen.worldAt(row);
            if (world != null) {
                loadWorldScreen.select(loadWorldScreen.scrollOffset() + row);
                startWorld(world);
            }
        }
    }

    private void deletePendingWorld() {
        WorldStore.WorldEntry world = loadWorldScreen.pendingDeleteWorld();
        if (world == null) {
            return;
        }
        if (WorldStore.deleteWorld(world)) {
            loadWorldScreen.removeWorld(world);
        } else {
            loadWorldScreen.cancelDelete();
        }
    }

    private void touchDownSettings(float vx, float vy) {
        int w = virtualWidth;
        int h = virtualHeight;
        float volumeY = SettingsMenu.volumeY(h);
        if (Renderer.contains(vx, vy, SettingsMenu.buttonX(w), volumeY,
                SettingsMenu.VOLUME_BUTTON_WIDTH, SettingsMenu.BUTTON_HEIGHT)) {
            sounds.changeVolume(-10);
            return;
        }
        if (Renderer.contains(vx, vy,
                SettingsMenu.buttonX(w) + SettingsMenu.BUTTON_WIDTH - SettingsMenu.VOLUME_BUTTON_WIDTH,
                volumeY, SettingsMenu.VOLUME_BUTTON_WIDTH, SettingsMenu.BUTTON_HEIGHT)) {
            sounds.changeVolume(10);
            return;
        }
        if (Renderer.contains(vx, vy, SettingsMenu.buttonX(w), SettingsMenu.playerNameY(h),
                SettingsMenu.BUTTON_WIDTH, SettingsMenu.BUTTON_HEIGHT)) {
            promptForPlayerName();
            return;
        }
        if (Renderer.contains(vx, vy, SettingsMenu.buttonX(w), SettingsMenu.backY(h),
                SettingsMenu.BUTTON_WIDTH, SettingsMenu.BUTTON_HEIGHT)) {
            state = settingsFrom == State.PLAYING ? State.PLAYING : State.TITLE;
        }
    }

    /** Opens the native text-input dialog for the local player's display name. */
    private void promptForPlayerName() {
        Gdx.input.getTextInput(new TextInputListener() {
            @Override
            public void input(String text) {
                if (state != State.SETTINGS) {
                    return;
                }
                if (!PlayerPreferences.validName(text)) {
                    settingsHint = "Name must be 3-20 characters long";
                    return;
                }
                playerName = text.trim();
                PlayerPreferences.saveName(playerName);
                settingsHint = "Name saved: " + playerName;
            }

            @Override
            public void canceled() {
            }
        }, "Player Name", playerName, "3-20 characters");
    }

    private void touchDownPlaying(float vx, float vy, int pointer, int button) {
        // The death screen takes precedence, like the desktop flow.
        if (!player.isAlive()) {
            if (Renderer.contains(vx, vy, DeathScreen.respawnX(virtualWidth), DeathScreen.respawnY(virtualHeight),
                    DeathScreen.BUTTON_WIDTH, DeathScreen.BUTTON_HEIGHT)) {
                player.respawn();
                clearTouches();
            } else if (Renderer.contains(vx, vy, DeathScreen.quitX(virtualWidth), DeathScreen.quitY(virtualHeight),
                    DeathScreen.BUTTON_WIDTH, DeathScreen.BUTTON_HEIGHT)) {
                quitToTitle();
            }
            return;
        }

        if (paused) {
            if (Renderer.contains(vx, vy, PauseMenu.resumeX(virtualWidth), PauseMenu.resumeY(virtualHeight),
                    PauseMenu.BUTTON_WIDTH, PauseMenu.BUTTON_HEIGHT)) {
                paused = false;
                clearTouches();
            } else if (Renderer.contains(vx, vy, PauseMenu.settingsX(virtualWidth), PauseMenu.settingsY(virtualHeight),
                    PauseMenu.BUTTON_WIDTH, PauseMenu.BUTTON_HEIGHT)) {
                settingsFrom = State.PLAYING;
                settingsHint = "";
                state = State.SETTINGS;
            } else if (Renderer.contains(vx, vy, PauseMenu.lanX(virtualWidth), PauseMenu.lanY(virtualHeight),
                    PauseMenu.BUTTON_WIDTH, PauseMenu.BUTTON_HEIGHT)) {
                toggleLan();
            } else if (Renderer.contains(vx, vy, PauseMenu.quitX(virtualWidth), PauseMenu.quitY(virtualHeight),
                    PauseMenu.BUTTON_WIDTH, PauseMenu.BUTTON_HEIGHT)) {
                quitToTitle();
            } else if (!Renderer.contains(vx, vy, PauseMenu.panelX(virtualWidth), PauseMenu.panelY(virtualHeight),
                    PauseMenu.panelWidth(), PauseMenu.panelHeight())) {
                paused = false;
                clearTouches();
            }
            return;
        }

        if (chatOpen) {
            return;
        }

        if (inventoryOpen) {
            touchDownInventory(vx, vy, pointer);
            return;
        }

        // Virtual HUD buttons (multi-touch: each pointer holds its own button).
        Hud.Button hudButton = hud.buttonAt(vx, vy);
        if (hudButton != Hud.Button.NONE) {
            pointerButtons.put(pointer, hudButton);
            activeButtons.add(hudButton);
            onHudButtonPressed(hudButton);
            return;
        }

        // Hotbar: select slots; the extra "..." slot opens the inventory.
        if (hotbar.contains(vx, vy, virtualWidth, virtualHeight)) {
            int slot = hotbar.slotAt(vx, vy, virtualWidth, virtualHeight);
            if (slot == hotbar.size()) {
                openInventory();
            } else if (slot >= 0) {
                hotbar.select(slot);
            }
            return;
        }

        // Otherwise this is a world interaction at the tapped tile. Keep the
        // tile itself as the target so walking does not slide the highlight
        // and PLACE/MINE repeats across the world.
        int tileX = World.tileIndex(viewCamera.worldX(vx));
        int tileY = World.tileIndex(viewCamera.worldY(vy));
        cursorTileX = tileX;
        cursorTileY = tileY;
        cursorValid = true;
        if (button == 1) {
            // Desktop convenience: right click breaks immediately.
            breakBlockAt(tileX, tileY);
            return;
        }
        worldPresses.put(pointer, new WorldPress(tileX, tileY, System.nanoTime()));
    }

    private void touchDownInventory(float vx, float vy, int pointer) {
        if (!Renderer.contains(vx, vy, InventoryMenu.panelX(virtualWidth), InventoryMenu.panelY(virtualHeight),
                InventoryMenu.PANEL_WIDTH, InventoryMenu.PANEL_HEIGHT)) {
            closeInventory();
            return;
        }
        dragX = vx;
        dragY = vy;
        int invIndex = InventoryMenu.inventorySlotAt(vx, vy, virtualWidth, virtualHeight);
        int hotbarIndex = invIndex < 0
                ? InventoryMenu.hotbarSlotAt(vx, vy, virtualWidth, virtualHeight, hotbar.size())
                : -1;
        if (invIndex >= 0) {
            inventoryPresses.put(pointer, new InventoryPress(true, invIndex, System.nanoTime()));
        } else if (hotbarIndex >= 0) {
            inventoryPresses.put(pointer, new InventoryPress(false, hotbarIndex, System.nanoTime()));
        }
    }

    /** Handles one-shot HUD actions; held states are polled elsewhere. */
    private void onHudButtonPressed(Hud.Button button) {
        switch (button) {
            case W:
                onUpJustPressed();
                break;
            case INV:
                openInventory();
                break;
            case CHAT:
                openChat();
                break;
            case PAUSE:
                paused = true;
                clearTouches();
                break;
            case DBG:
                debugVisible = !debugVisible;
                break;
            default:
                break;
        }
    }

    /**
     * Handles the W key just being pressed: double-tap toggles flight in
     * building mode, a single press jumps.
     */
    private void onUpJustPressed() {
        if (state != State.PLAYING || paused || chatOpen || inventoryOpen || !player.isAlive()) {
            return;
        }
        double currentTime = System.nanoTime() / 1.0E9;
        if (player.gameMode() == GameMode.BUILDING
                && currentTime - lastWPress <= DOUBLE_PRESS_SECONDS) {
            player.toggleFlying();
            lastWPress = Double.NEGATIVE_INFINITY;
        } else {
            lastWPress = currentTime;
            if (!player.isFlying() && player.jump()) {
                sounds.playJump();
                haptics.buzz(10);
            }
        }
    }

    // ---------------------------------------------------------------------
    // InputProcessor: keyboard (desktop + physical keyboards)
    // ---------------------------------------------------------------------

    @Override
    public boolean keyDown(int keycode) {
        switch (state) {
            case PLAYING:
                switch (keycode) {
                    case Input.Keys.E:
                        if (player.isAlive() && !paused && !chatOpen) {
                            if (inventoryOpen) {
                                closeInventory();
                            } else {
                                openInventory();
                            }
                        }
                        return true;
                    case Input.Keys.ESCAPE:
                    case Input.Keys.BACK:
                        if (chatOpen) {
                            chatOpen = false;
                            chat.clearInput();
                        } else if (inventoryOpen) {
                            closeInventory();
                        } else if (player.isAlive()) {
                            paused = !paused;
                            if (paused) {
                                clearTouches();
                            }
                        }
                        return true;
                    case Input.Keys.T:
                        openChat();
                        return true;
                    case Input.Keys.F3:
                        debugVisible = !debugVisible;
                        return true;
                    case Input.Keys.W:
                        onUpJustPressed();
                        return true;
                    case Input.Keys.NUM_1:
                        hotbar.select(0);
                        return true;
                    case Input.Keys.NUM_2:
                        hotbar.select(1);
                        return true;
                    case Input.Keys.NUM_3:
                        hotbar.select(2);
                        return true;
                    case Input.Keys.NUM_4:
                        hotbar.select(3);
                        return true;
                    case Input.Keys.NUM_5:
                        hotbar.select(4);
                        return true;
                    case Input.Keys.NUM_6:
                        hotbar.select(5);
                        return true;
                    case Input.Keys.NUM_7:
                        hotbar.select(6);
                        return true;
                    case Input.Keys.NUM_8:
                        hotbar.select(7);
                        return true;
                    case Input.Keys.NUM_9:
                        hotbar.select(8);
                        return true;
                    default:
                        return false;
                }
            case TITLE:
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                    Gdx.app.exit();
                    return true;
                }
                return false;
            case NEW_WORLD:
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                    state = State.TITLE;
                    return true;
                }
                return false;
            case LOAD_WORLD:
                if (loadWorldScreen.isConfirmingDelete()) {
                    if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                        loadWorldScreen.cancelDelete();
                        return true;
                    }
                    if (keycode == Input.Keys.ENTER) {
                        deletePendingWorld();
                        return true;
                    }
                    return false;
                }
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                    state = State.TITLE;
                    return true;
                }
                if (keycode == Input.Keys.DOWN) {
                    loadWorldScreen.selectNext();
                    return true;
                }
                if (keycode == Input.Keys.UP) {
                    loadWorldScreen.selectPrevious();
                    return true;
                }
                if (keycode == Input.Keys.ENTER) {
                    WorldStore.WorldEntry selected = loadWorldScreen.selectedWorld();
                    if (selected != null) {
                        startWorld(selected);
                    }
                    return true;
                }
                if (keycode == Input.Keys.DEL || keycode == Input.Keys.FORWARD_DEL) {
                    WorldStore.WorldEntry selected = loadWorldScreen.selectedWorld();
                    if (selected != null) {
                        loadWorldScreen.requestDelete(selected);
                    }
                    return true;
                }
                return false;
            case JOIN_LAN:
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                    leaveJoinLan();
                    return true;
                }
                if (keycode == Input.Keys.ENTER && joinAttempt == null) {
                    startJoinAttempt();
                    return true;
                }
                return false;
            case SETTINGS:
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                    state = settingsFrom == State.PLAYING ? State.PLAYING : State.TITLE;
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    @Override
    public boolean keyUp(int keycode) {
        return false;
    }

    @Override
    public boolean keyTyped(char character) {
        return false;
    }

    @Override
    public boolean mouseMoved(int screenX, int screenY) {
        return false;
    }

    @Override
    public boolean scrolled(float amountX, float amountY) {
        if (state == State.LOAD_WORLD && !loadWorldScreen.isConfirmingDelete()) {
            loadWorldScreen.addScroll(-amountY);
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private boolean isHeld(Hud.Button button) {
        return activeButtons.contains(button);
    }

    private float toVirtualX(int screenX) {
        return virtualWidth * screenX / (float) Gdx.graphics.getWidth();
    }

    private float toVirtualY(int screenY) {
        return virtualHeight * screenY / (float) Gdx.graphics.getHeight();
    }
}
