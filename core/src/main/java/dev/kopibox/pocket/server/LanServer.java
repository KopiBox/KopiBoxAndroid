// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.server;

import com.badlogic.gdx.files.FileHandle;
import dev.kopibox.pocket.util.Logger;
import dev.kopibox.pocket.net.LanProtocol;
import dev.kopibox.pocket.net.LanProtocol.PlayerDataSync;
import dev.kopibox.pocket.world.BlockType;
import dev.kopibox.pocket.world.GameMode;
import dev.kopibox.pocket.world.Player;
import dev.kopibox.pocket.world.PlayerData;
import dev.kopibox.pocket.world.PlayerDataStore;
import dev.kopibox.pocket.world.World;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;

import static dev.kopibox.pocket.net.LanProtocol.BLOCK_ACTION;
import static dev.kopibox.pocket.net.LanProtocol.BLOCK_CHANGE;
import static dev.kopibox.pocket.net.LanProtocol.CHAT;
import static dev.kopibox.pocket.net.LanProtocol.DISCONNECT;
import static dev.kopibox.pocket.net.LanProtocol.HELLO;
import static dev.kopibox.pocket.net.LanProtocol.PING;
import static dev.kopibox.pocket.net.LanProtocol.PLAYER_JOIN;
import static dev.kopibox.pocket.net.LanProtocol.PLAYER_LEAVE;
import static dev.kopibox.pocket.net.LanProtocol.PLAYER_DATA;
import static dev.kopibox.pocket.net.LanProtocol.PLAYER_MOVE;
import static dev.kopibox.pocket.net.LanProtocol.PONG;
import static dev.kopibox.pocket.net.LanProtocol.REJECT;
import static dev.kopibox.pocket.net.LanProtocol.WELCOME;

/**
 * Small host-authoritative LAN server. The host keeps the real world; clients
 * receive a snapshot on join and then live block/player/chat updates.
 */
public final class LanServer implements AutoCloseable {

    private final World world;
    private final FileHandle worldDirectory;
    private final String hostName;
    private final GameMode gameMode;
    private final float spawnX;
    private final float spawnY;
    private final boolean hostPlayer;
    private final ServerSocket serverSocket;
    private final AtomicInteger nextId = new AtomicInteger(1);
    private final ConcurrentHashMap<Integer, LanProtocol.PlayerState> players = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Connection> connections = new CopyOnWriteArrayList<>();
    private final ConcurrentLinkedQueue<Object> inbound = new ConcurrentLinkedQueue<>();
    private final Thread acceptThread;
    private final Thread keepAliveThread;
    private final OperatorStore operators;
    private final Object hostDataLock = new Object();
    private PlayerData hostData;
    private long hostRevision;
    private volatile Runnable stopHandler;
    private volatile boolean running = true;

    /** Creates a LAN host where the local player is part of the world. */
    public LanServer(World world, FileHandle worldDirectory, float spawnX, float spawnY,
                     String hostName, GameMode gameMode, int port) throws IOException {
        this(world, worldDirectory, spawnX, spawnY, hostName, gameMode, port, true);
    }

    /** Creates a headless dedicated server with no host player entity. */
    public static LanServer dedicated(World world, FileHandle worldDirectory, float spawnX, float spawnY,
                                      GameMode gameMode, int port) throws IOException {
        return new LanServer(world, worldDirectory, spawnX, spawnY,
                "Server", gameMode, port, false);
    }

    private LanServer(World world, FileHandle worldDirectory, float spawnX, float spawnY,
                      String hostName, GameMode gameMode, int port,
                      boolean hostPlayer) throws IOException {
        this.world = world;
        this.worldDirectory = worldDirectory;
        this.hostName = cleanText(hostName, 20);
        this.gameMode = gameMode == null ? GameMode.SURVIVAL : gameMode;
        this.spawnX = spawnX;
        this.spawnY = spawnY;
        this.hostPlayer = hostPlayer;
        this.operators = new OperatorStore(worldDirectory);
        if (hostPlayer) {
            this.operators.set(this.hostName, OperatorStore.DEFAULT_OP_LEVEL);
            this.players.put(0, new LanProtocol.PlayerState(
                    0, this.hostName, spawnX, spawnY, false, false));
            this.hostData = PlayerDataStore.load(worldDirectory, this.hostName,
                    PlayerData.defaults(this.hostName, spawnX, spawnY, gameMode));
        }

        this.serverSocket = new ServerSocket();
        this.serverSocket.setReuseAddress(true);
        this.serverSocket.bind(new InetSocketAddress(port));
        this.acceptThread = new Thread(this::acceptLoop,
                hostPlayer ? "KopiBox-LAN-Host" : "KopiBox-Server-Accept");
        this.acceptThread.setDaemon(true);
        this.acceptThread.start();
        this.keepAliveThread = new Thread(this::keepAliveLoop,
                hostPlayer ? "KopiBox-LAN-KeepAlive" : "KopiBox-Server-KeepAlive");
        this.keepAliveThread.setDaemon(true);
        this.keepAliveThread.start();
        Logger.info("{} opened on port {}.", hostPlayer ? "LAN world" : "Dedicated server", port());
    }

    /** @return the port the server is actually listening on */
    public int port() {
        return serverSocket.getLocalPort();
    }

    /** @return the latest known player states, including the host (id 0) */
    public List<LanProtocol.PlayerState> remotePlayers() {
        return new ArrayList<>(players.values());
    }

    public OperatorStore operators() {
        return operators;
    }

    public boolean isHostPlayer() {
        return hostPlayer;
    }

    /** @return events to apply on the host side, such as chat messages */
    public List<Object> drainEvents() {
        List<Object> events = new ArrayList<>();
        Object event;
        while ((event = inbound.poll()) != null) {
            events.add(event);
        }
        return events;
    }

    /** Updates the host player's state and broadcasts it to clients. */
    public void updateLocalPlayer(Player player) {
        if (!hostPlayer) {
            return;
        }
        LanProtocol.PlayerState state = new LanProtocol.PlayerState(
                0, hostName, player.x(), player.y(), player.isFacingRight(), player.isWalking());
        players.put(0, state);
        sendToAll(PLAYER_MOVE, out -> LanProtocol.writePlayerState(out, state), null);
    }

    /**
     * Accepts the LAN host's player data upload. Uploads that have not
     * acknowledged the latest server update are ignored so command results
     * cannot be overwritten by stale client state.
     */
    public void updateLocalPlayerData(PlayerData data, long ackRevision) {
        if (!hostPlayer || data == null) {
            return;
        }
        synchronized (hostDataLock) {
            if (ackRevision < hostRevision) {
                return;
            }
            hostData = data.withName(hostName);
        }
    }

    /** Broadcasts a block change the host already applied to its world. */
    public void broadcastBlockChange(int tileX, int tileY, BlockType type) {
        sendBlockChange(tileX, tileY, type, null);
    }

    /** Broadcasts a chat message to clients and adds it to the host's inbox. */
    public void broadcastChat(String sender, String message) {
        broadcastChat(sender, message, null);
    }

    public void setStopHandler(Runnable stopHandler) {
        this.stopHandler = stopHandler;
    }

    /** Executes a command as the server console (dedicated) or local host context. */
    public void executeConsoleCommand(String raw) {
        executeCommand(raw, null);
    }

    /** @return whether a local host player exists (LAN mode) */
    public boolean hasHostPlayer() {
        return hostPlayer;
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                Thread handler = new Thread(() -> handleConnection(socket),
                        hostPlayer ? "KopiBox-LAN-Client" : "KopiBox-Server-Client");
                handler.setDaemon(true);
                handler.start();
            } catch (SocketException exception) {
                if (running) {
                    Logger.error("LAN accept failed.", exception);
                }
                break;
            } catch (IOException exception) {
                if (running) {
                    Logger.error("LAN accept failed.", exception);
                }
            }
        }
    }

    private void handleConnection(Socket socket) {
        Connection connection = null;
        String name = "Player";
        int id = -1;
        boolean joined = false;
        try {
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(LanProtocol.READ_TIMEOUT_MILLIS);
            DataInputStream in = new DataInputStream(socket.getInputStream());
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            if (in.readUnsignedByte() != HELLO) {
                return;
            }
            int clientVersion = in.readInt();
            name = cleanText(in.readUTF(), 20);
            if (name.isEmpty()) {
                name = "Player";
            }

            LanProtocol.VersionStatus status = LanProtocol.versionStatus(
                    clientVersion, LanProtocol.PROTOCOL_VERSION);
            if (status != LanProtocol.VersionStatus.COMPATIBLE) {
                rejectVersion(out, status, clientVersion);
                return;
            }
            LanProtocol.PlayerState state;
            synchronized (players) {
                if (hasPlayerName(name)) {
                    rejectDuplicateName(out, name);
                    return;
                }
                id = nextId.getAndIncrement();
                state = new LanProtocol.PlayerState(
                        id, name, spawnX, spawnY, false, false);
                players.put(id, state);
            }
            int assignedId = id;
            PlayerData savedData = PlayerDataStore.load(worldDirectory, name,
                    PlayerData.defaults(name, spawnX, spawnY, gameMode));
            final PlayerData welcomeData = savedData;
            connection = new Connection(socket, in, out, id, savedData);
            connection.playerName = name;

            byte[] snapshot = world.encodeSnapshotBytes();
            connection.send(WELCOME, stream -> {
                stream.writeInt(assignedId);
                stream.writeFloat(spawnX);
                stream.writeFloat(spawnY);
                stream.writeInt(snapshot.length);
                stream.write(snapshot);
                stream.writeUTF(hostName);
                stream.writeUTF(gameMode.name());
                LanProtocol.writePlayerData(stream, welcomeData);
            });
            for (LanProtocol.PlayerState existing : players.values()) {
                if (existing.id() != id) {
                    connection.send(PLAYER_JOIN,
                            stream -> LanProtocol.writePlayerState(stream, existing));
                }
            }

            connections.add(connection);
            sendToAll(PLAYER_JOIN, stream -> LanProtocol.writePlayerState(stream, state), null);
            broadcastChat("System", name + " joined the LAN world.");
            joined = true;

            while (running) {
                int packet = in.readUnsignedByte();
                if (packet == PLAYER_MOVE) {
                    LanProtocol.PlayerState moved = LanProtocol.readPlayerState(in);
                    LanProtocol.PlayerState broadcast = new LanProtocol.PlayerState(
                            id, name, moved.x(), moved.y(),
                            moved.facingRight(), moved.walking());
                    players.put(id, broadcast);
                    sendToAll(PLAYER_MOVE,
                            stream -> LanProtocol.writePlayerState(stream, broadcast),
                            connection);
                } else if (packet == PLAYER_DATA) {
                    PlayerDataSync incoming = LanProtocol.readPlayerDataSync(in, name);
                    if (!connection.acceptClientData(incoming)) {
                        Logger.debug("Ignored stale player data upload from {}.", name);
                    }
                } else if (packet == CHAT) {
                    String message = cleanText(in.readUTF(), LanProtocol.MAX_CHAT_LENGTH);
                    if (!message.isEmpty()) {
                        if (message.startsWith("/")) {
                            executeCommand(message, connection);
                        } else {
                            broadcastChat(name, message);
                        }
                    }
                } else if (packet == BLOCK_ACTION) {
                    int tileX = in.readInt();
                    int tileY = in.readInt();
                    boolean place = in.readBoolean();
                    BlockType type = BlockType.fromId(cleanText(in.readUTF(), 64));
                    if (type == null || type.isAir() || (place && type == BlockType.BEDROCK)) {
                        continue;
                    }
                    boolean changed;
                    BlockType result;
                    if (place) {
                        changed = world.placeBlock(tileX, tileY, type);
                        result = type;
                    } else {
                        changed = world.breakBlock(tileX, tileY, false);
                        result = BlockType.AIR;
                    }
                    if (changed) {
                        // Echo to the sender so its client can apply the server's result.
                        sendBlockChange(tileX, tileY, result, null);
                    }
                } else if (packet == PING) {
                    connection.send(PONG, stream -> { });
                } else if (packet == PONG) {
                    // keepalive acknowledgement
                } else if (packet == DISCONNECT) {
                    String reason = cleanText(in.readUTF(), 120);
                    Logger.info("Client {} disconnected: {}", name,
                            reason.isEmpty() ? "client requested disconnect" : reason);
                    return;
                } else {
                    throw new IOException("Unknown packet: " + packet);
                }
            }
        } catch (IOException exception) {
            if (running && exception.getMessage() != null) {
                Logger.warn("LAN client connection ended: " + exception.getMessage());
            }
        } finally {
            if (connection != null) {
                final int leaveId = id;
                final String leaveName = name;
                connections.remove(connection);
                players.remove(leaveId);
                if (joined) {
                    sendToAll(PLAYER_LEAVE, stream -> stream.writeInt(leaveId), null);
                    broadcastChat("System", leaveName + " left the LAN world.");
                }
                saveConnectionData(connection);
                connection.close();
            } else {
                closeQuietly(socket);
            }
        }
    }

    private void saveConnectionData(Connection connection) {
        synchronized (connection) {
            if (connection.saved || connection.data == null) {
                return;
            }
            PlayerDataStore.save(worldDirectory, connection.data);
            connection.saved = true;
        }
    }

    /**
     * Applies an authoritative change to a player's data and pushes the result
     * to that player if online. Offline targets are only accepted if they
     * already have a saved player data file.
     */
    private boolean applyToPlayer(String targetName, UnaryOperator<PlayerData> updater,
                                  CommandExecutor.Context ctx) {
        String name = targetName == null || targetName.trim().isEmpty() ? ctx.senderName() : targetName;
        for (Connection connection : connections) {
            if (connection.playerName.equalsIgnoreCase(name)) {
                PlayerDataSync sync = connection.applyAuthoritativeUpdate(updater);
                PlayerDataStore.save(worldDirectory, sync.data());
                connection.send(PLAYER_DATA,
                        out -> LanProtocol.writePlayerDataSync(out, sync));
                return true;
            }
        }
        if (hostPlayer && hostName.equalsIgnoreCase(name)) {
            PlayerDataSync sync;
            synchronized (hostDataLock) {
                hostData = updater.apply(hostData).withName(hostName);
                sync = new PlayerDataSync(hostData, ++hostRevision);
            }
            PlayerDataStore.save(worldDirectory, sync.data());
            inbound.add(sync);
            return true;
        }
        FileHandle offlineFile = PlayerDataStore.file(worldDirectory, name);
        if (offlineFile.exists() && !offlineFile.isDirectory()) {
            PlayerData existing = PlayerDataStore.load(worldDirectory, name, null);
            if (existing != null) {
                PlayerDataStore.save(worldDirectory,
                        updater.apply(existing).withName(existing.name()));
                ctx.reply(name + " is offline; changes will apply next time they join.");
                return true;
            }
        }
        ctx.reply("Unknown player: " + name);
        return false;
    }

    /** Names are unique per world, including the host's name. */
    private boolean hasPlayerName(String name) {
        for (LanProtocol.PlayerState state : players.values()) {
            if (state.name().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private void rejectDuplicateName(DataOutputStream out, String name) throws IOException {
        out.writeByte(REJECT);
        out.writeByte(LanProtocol.REJECT_DUPLICATE_NAME);
        out.writeInt(LanProtocol.PROTOCOL_VERSION);
        out.writeUTF(cleanText(
                "A player with the name " + name + " is already connected.", 120));
        out.flush();
        Logger.warn("Rejected client with duplicate name: {}.", name);
    }

    private void rejectVersion(DataOutputStream out, LanProtocol.VersionStatus status,
                               int clientVersion) throws IOException {
        String reason = switch (status) {
            case OUTDATED_CLIENT -> "Outdated client! Please use " + LanProtocol.PROTOCOL_VERSION;
            case OUTDATED_SERVER -> "Outdated server! I'm still on " + LanProtocol.PROTOCOL_VERSION;
            case INCOMPATIBLE_CLIENT -> "Incompatible client! Please use " + LanProtocol.PROTOCOL_VERSION;
            case COMPATIBLE -> "";
        };
        out.writeByte(REJECT);
        out.writeByte(status.ordinal());
        out.writeInt(LanProtocol.PROTOCOL_VERSION);
        out.writeUTF(cleanText(reason, 120));
        out.flush();
        Logger.warn("Rejected client (version {}): {}", clientVersion, reason);
    }

    private void broadcastChat(String sender, String message, Connection except) {
        String cleanSender = cleanText(sender, 24);
        String cleanMessage = cleanText(message, LanProtocol.MAX_CHAT_LENGTH);
        if (cleanMessage.isEmpty()) {
            return;
        }
        inbound.add(new LanProtocol.ChatMessage(cleanSender, cleanMessage));
        sendToAll(CHAT, stream -> {
            stream.writeUTF(cleanSender);
            stream.writeUTF(cleanMessage);
        }, except);
    }

    private void sendSystemTo(Connection connection, String message) {
        String cleanMessage = cleanText(message, LanProtocol.MAX_CHAT_LENGTH);
        if (cleanMessage.isEmpty()) return;
        if (connection == null) {
            if (hostPlayer) {
                inbound.add(new LanProtocol.ChatMessage("System", cleanMessage));
            } else {
                Logger.info("[Console] {}", cleanMessage);
            }
            return;
        }
        connection.send(CHAT, stream -> {
            stream.writeUTF("System");
            stream.writeUTF(cleanMessage);
        });
    }

    private void executeCommand(String raw, Connection source) {
        final boolean console = source == null && !hostPlayer;
        final boolean host = source == null && hostPlayer;
        CommandExecutor.execute(raw, new CommandExecutor.Context() {
            @Override public String senderName() { return source == null ? (host ? hostName : "Console") : source.playerName; }
            @Override public boolean isConsole() { return console; }
            @Override public boolean isLanHost() { return host; }
            @Override public int permissionLevel() { return source == null ? (console ? 4 : operators.level(hostName)) : operators.level(source.playerName); }
            @Override public OperatorStore operators() { return operators; }
            @Override public void reply(String message) { sendSystemTo(source, message); }
            @Override public void broadcastSystem(String message) {
                broadcastChat("System", message, null);
                if (console) Logger.info("[Console] {}", message);
            }
            @Override public boolean setGameMode(GameMode mode, String targetName) {
                return applyToPlayer(targetName, data -> data.withGameMode(mode), this);
            }
            @Override public void give(BlockType type, int count) { give(type, count, null); }
            @Override public void give(BlockType type, int count, String targetName) {
                applyToPlayer(targetName, data -> data.withAddedItem(type, count), this);
            }
            @Override public void teleport(float x, float y) { teleport(x, y, null); }
            @Override public void teleport(float x, float y, String targetName) {
                applyToPlayer(targetName, data -> data.withPosition(x, y), this);
            }
            @Override public void clearInventory() { clearInventory(null); }
            @Override public void clearInventory(String targetName) {
                applyToPlayer(targetName, PlayerData::withClearedInventory, this);
            }
            @Override public void stopServer() {
                if (hostPlayer) {
                    reply("LAN host cannot be stopped with /stop.");
                    return;
                }
                Runnable handler = stopHandler;
                if (handler != null) handler.run();
                else close();
            }
            @Override public boolean opTarget(String name, int level) { operators.set(name, level); return true; }
            @Override public boolean deopTarget(String name) { return operators.remove(name); }
            @Override public Integer targetLevel(String name) { return operators.level(name); }
        });
    }

    private void sendBlockChange(int tileX, int tileY, BlockType type, Connection except) {
        BlockType result = type == null ? BlockType.AIR : type;
        int ordinal = result.ordinal();
        sendToAll(BLOCK_CHANGE, stream -> {
            stream.writeInt(tileX);
            stream.writeInt(tileY);
            stream.writeInt(ordinal);
        }, except);
    }

    private void sendToAll(int packet, PacketWriter writer, Connection except) {
        for (Connection connection : connections) {
            if (connection != except) {
                connection.send(packet, writer);
            }
        }
    }

    private void keepAliveLoop() {
        while (running) {
            try {
                Thread.sleep(LanProtocol.KEEPALIVE_MILLIS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
            for (Connection connection : connections) {
                connection.send(PING, out -> { });
            }
        }
    }

    private static String cleanText(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String clean = value.trim();
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // nothing useful to do
        }
    }

    @Override
    public void close() {
        if (!running) {
            return;
        }
        running = false;
        for (Connection connection : connections) {
            saveConnectionData(connection);
            connection.sendDisconnect(LanProtocol.DISCONNECT_SERVER_CLOSED);
            connection.close();
        }
        connections.clear();
        try {
            serverSocket.close();
        } catch (IOException exception) {
            Logger.warn("Failed to close LAN server socket.", exception);
        }
        try {
            acceptThread.join(1000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        try {
            keepAliveThread.join(1000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        Logger.info("{} closed.", hostPlayer ? "LAN world" : "Dedicated server");
    }

    @FunctionalInterface
    private interface PacketWriter {
        void write(DataOutputStream out) throws IOException;
    }

    private static final class Connection implements AutoCloseable {
        private final Socket socket;
        private final DataInputStream in;
        private final DataOutputStream out;
        private final int id;
        private volatile String playerName;
        private volatile PlayerData data;
        private long revision;
        private volatile boolean saved;

        private Connection(Socket socket, DataInputStream in, DataOutputStream out,
                           int id, PlayerData data) {
            this.socket = socket;
            this.in = in;
            this.out = out;
            this.id = id;
            this.playerName = data == null ? "Player" : data.name();
            this.data = data;
        }

        private synchronized boolean acceptClientData(PlayerDataSync incoming) {
            if (incoming == null || incoming.data() == null || incoming.revision() < revision) {
                return false;
            }
            data = incoming.data().withName(playerName);
            return true;
        }

        private synchronized PlayerDataSync applyAuthoritativeUpdate(
                UnaryOperator<PlayerData> updater) {
            data = updater.apply(data).withName(playerName);
            return new PlayerDataSync(data, ++revision);
        }

        private void send(int packet, PacketWriter writer) {
            synchronized (out) {
                try {
                    out.writeByte(packet);
                    writer.write(out);
                    out.flush();
                } catch (IOException exception) {
                    close();
                }
            }
        }

        private void sendDisconnect(String reason) {
            try {
                send(DISCONNECT, stream -> stream.writeUTF(cleanText(reason, 120)));
            } catch (Exception ignored) {
                // best-effort
            }
        }

        @Override
        public void close() {
            closeQuietly(socket);
        }
    }
}
