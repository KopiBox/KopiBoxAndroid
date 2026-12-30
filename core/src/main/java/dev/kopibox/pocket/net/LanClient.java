// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.net;

import dev.kopibox.pocket.world.BlockType;
import dev.kopibox.pocket.world.GameMode;
import dev.kopibox.pocket.world.Player;
import dev.kopibox.pocket.world.PlayerData;
import dev.kopibox.pocket.world.World;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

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

/** A client connected to a KopiBox LAN host. */
public final class LanClient implements AutoCloseable {

    private static final BlockType[] BLOCK_TYPES = BlockType.values();

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final ConcurrentLinkedQueue<Object> inbound = new ConcurrentLinkedQueue<>();
    private final ConcurrentHashMap<Integer, LanProtocol.PlayerState> players = new ConcurrentHashMap<>();
    private final Thread reader;
    private final int clientId;
    private final float spawnX;
    private final float spawnY;
    private final World world;
    private final String hostName;
    private final GameMode gameMode;
    private final PlayerData playerData;
    private final AtomicLong acknowledgedRevision = new AtomicLong();
    private volatile boolean running = true;

    private LanClient(Socket socket, String username) throws IOException {
        this.socket = socket;
        this.socket.setSoTimeout(LanProtocol.READ_TIMEOUT_MILLIS);
        this.in = new DataInputStream(socket.getInputStream());
        this.out = new DataOutputStream(socket.getOutputStream());

        out.writeByte(HELLO);
        out.writeInt(LanProtocol.PROTOCOL_VERSION);
        out.writeUTF(cleanText(username, 20));
        out.flush();

        int response = in.readUnsignedByte();
        if (response == REJECT) {
            int reasonCode = in.readUnsignedByte();
            int serverVersion = in.readInt();
            String reason = in.readUTF();
            if (reasonCode == LanProtocol.REJECT_DUPLICATE_NAME) {
                throw new ConnectionRejectedException(reason.isEmpty()
                        ? "A player with that name is already connected." : reason);
            }
            LanProtocol.VersionStatus status = reasonCode >= 0
                    && reasonCode < LanProtocol.VersionStatus.values().length
                    ? LanProtocol.VersionStatus.values()[reasonCode]
                    : LanProtocol.VersionStatus.INCOMPATIBLE_CLIENT;
            if (reason.isEmpty()) {
                reason = LanProtocol.clientVersionMessage(status, serverVersion);
            }
            throw new VersionMismatchException(status, reason);
        }
        if (response != WELCOME) {
            throw new IOException("Host did not send a welcome packet.");
        }
        this.clientId = in.readInt();
        this.spawnX = in.readFloat();
        this.spawnY = in.readFloat();
        int snapshotLength = in.readInt();
        if (snapshotLength < 0 || snapshotLength > World.WIDTH * World.HEIGHT * 4) {
            throw new IOException("Invalid world snapshot size: " + snapshotLength);
        }
        byte[] snapshot = readFully(in, snapshotLength);
        this.hostName = in.readUTF();
        String mode = in.readUTF();
        this.gameMode = parseGameMode(mode);
        this.playerData = LanProtocol.readPlayerData(in, username);
        this.world = World.fromSnapshotBytes(snapshot);

        this.reader = new Thread(this::readLoop, "KopiBox-LAN-Client");
        this.reader.setDaemon(true);
        this.reader.start();
    }

    /** Connects to a LAN host and downloads the world snapshot. */
    public static LanClient connect(String host, int port, String username) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), LanProtocol.CONNECT_TIMEOUT_MILLIS);
        socket.setTcpNoDelay(true);
        try {
            return new LanClient(socket, username);
        } catch (IOException exception) {
            socket.close();
            throw exception;
        }
    }

    public int clientId() {
        return clientId;
    }

    public float spawnX() {
        return spawnX;
    }

    public float spawnY() {
        return spawnY;
    }

    public World world() {
        return world;
    }

    public String hostName() {
        return hostName;
    }

    /** @return the host's game mode, applied to LAN clients */
    public GameMode gameMode() {
        return gameMode;
    }

    /** @return this client's saved data, loaded by the host */
    public PlayerData playerData() {
        return playerData;
    }

    /**
     * Records the latest server revision whose player data has been applied
     * locally. Revisions are monotonically increasing.
     */
    public void acknowledgeRevision(long revision) {
        long current = acknowledgedRevision.get();
        while (revision > current && !acknowledgedRevision.compareAndSet(current, revision)) {
            current = acknowledgedRevision.get();
        }
    }

    /** Sends this client's latest data to the host for saving. */
    public void sendPlayerData(PlayerData data) {
        sendPlayerData(data, acknowledgedRevision.get());
    }

    /**
     * Sends player data with an explicit acknowledged server revision.
     * Uploads acknowledging an older revision than the server's latest are ignored.
     */
    public void sendPlayerData(PlayerData data, long ackRevision) {
        if (data == null) {
            return;
        }
        send(PLAYER_DATA, out -> LanProtocol.writePlayerDataSync(
                out, new LanProtocol.PlayerDataSync(data, ackRevision)));
    }

    /** @return the latest known player states, including this client */
    public List<LanProtocol.PlayerState> playerStates() {
        return new ArrayList<>(players.values());
    }

    /** @return events received since the last call */
    public List<Object> drainEvents() {
        List<Object> events = new ArrayList<>();
        Object event;
        while ((event = inbound.poll()) != null) {
            events.add(event);
        }
        return events;
    }

    public void sendMove(Player player) {
        send(PLAYER_MOVE, out -> LanProtocol.writePlayerState(out, new LanProtocol.PlayerState(
                clientId, player.name(), player.x(), player.y(),
                player.isFacingRight(), player.isWalking())));
    }

    public void sendBlockAction(int tileX, int tileY, boolean place, BlockType type) {
        if (type == null || type.isAir()) {
            return;
        }
        send(BLOCK_ACTION, out -> {
            out.writeInt(tileX);
            out.writeInt(tileY);
            out.writeBoolean(place);
            out.writeUTF(type.id());
        });
    }

    public void sendChat(String message) {
        String clean = cleanText(message, LanProtocol.MAX_CHAT_LENGTH);
        if (clean.isEmpty()) {
            return;
        }
        send(CHAT, out -> out.writeUTF(clean));
    }

    private void readLoop() {
        String disconnectReason = null;
        try {
            while (running) {
                int packet = in.readUnsignedByte();
                if (packet == PLAYER_JOIN || packet == PLAYER_MOVE) {
                    LanProtocol.PlayerState state = LanProtocol.readPlayerState(in);
                    players.put(state.id(), state);
                } else if (packet == PLAYER_LEAVE) {
                    players.remove(in.readInt());
                } else if (packet == CHAT) {
                    String sender = in.readUTF();
                    String message = in.readUTF();
                    inbound.add(new LanProtocol.ChatMessage(sender, message));
                } else if (packet == BLOCK_CHANGE) {
                    int tileX = in.readInt();
                    int tileY = in.readInt();
                    int ordinal = in.readInt();
                    if (ordinal < 0 || ordinal >= BLOCK_TYPES.length) {
                        continue;
                    }
                    inbound.add(new LanProtocol.BlockChange(tileX, tileY, BLOCK_TYPES[ordinal]));
                } else if (packet == PLAYER_DATA) {
                    inbound.add(LanProtocol.readPlayerDataSync(in, playerData.name()));
                } else if (packet == PING) {
                    send(PONG, out -> { });
                } else if (packet == PONG) {
                    // keepalive acknowledgement
                } else if (packet == DISCONNECT) {
                    disconnectReason = cleanText(in.readUTF(), 120);
                    if (disconnectReason.isEmpty()) {
                        disconnectReason = "Disconnected by server.";
                    }
                    break;
                } else {
                    throw new IOException("Unknown LAN packet: " + packet);
                }
            }
        } catch (IOException exception) {
            if (running && disconnectReason == null) {
                disconnectReason = exception.getMessage() == null
                        ? LanProtocol.DISCONNECT_TIMEOUT : exception.getMessage();
            }
        } finally {
            if (running) {
                running = false;
                String message = disconnectReason == null ? "Connection closed." : disconnectReason;
                inbound.add(new LanProtocol.ChatMessage(
                        "System", "Disconnected from server: " + message));
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // already closed
                }
            }
        }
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

    /** Reads exactly {@code length} bytes, avoiding Java 9's readNBytes on Android. */
    private static byte[] readFully(DataInputStream in, int length) throws IOException {
        byte[] data = new byte[length];
        int offset = 0;
        while (offset < length) {
            int read = in.read(data, offset, length - offset);
            if (read < 0) {
                throw new IOException("Incomplete world snapshot.");
            }
            offset += read;
        }
        return data;
    }

    private static String cleanText(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String clean = value.trim();
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }

    private static GameMode parseGameMode(String value) {
        try {
            return GameMode.valueOf(value);
        } catch (IllegalArgumentException exception) {
            return GameMode.SURVIVAL;
        }
    }

    @Override
    public void close() {
        if (!running) {
            return;
        }
        running = false;
        try {
            socket.close();
        } catch (IOException exception) {
            // already closed
        }
        try {
            reader.join(1000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    /** Thrown when the host refuses the connection during the handshake. */
    public static class ConnectionRejectedException extends IOException {
        public ConnectionRejectedException(String message) {
            super(message);
        }
    }

    /** Thrown when the host rejects the client's protocol version. */
    public static final class VersionMismatchException extends ConnectionRejectedException {
        private final LanProtocol.VersionStatus status;

        public VersionMismatchException(LanProtocol.VersionStatus status, String message) {
            super(message);
            this.status = status;
        }

        public LanProtocol.VersionStatus status() {
            return status;
        }
    }

    @FunctionalInterface
    private interface PacketWriter {
        void write(DataOutputStream out) throws IOException;
    }
}
