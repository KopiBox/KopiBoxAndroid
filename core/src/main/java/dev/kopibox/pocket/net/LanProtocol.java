// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.net;

import dev.kopibox.pocket.world.BlockType;
import dev.kopibox.pocket.world.PlayerData;
import dev.kopibox.pocket.world.PlayerDataStore;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Shared packet definitions for KopiBox LAN play. */
public final class LanProtocol {

    /** Protocol version for this KopiBox build. */
    public static final int PROTOCOL_VERSION = 1152;

    public static final int DEFAULT_PORT = 25565;
    public static final int CONNECT_TIMEOUT_MILLIS = 4000;
    public static final int READ_TIMEOUT_MILLIS = 15000;
    public static final int KEEPALIVE_MILLIS = 5000;
    public static final int MAX_CHAT_LENGTH = 80;

    public static final int HELLO = 1;
    public static final int WELCOME = 2;
    public static final int PLAYER_JOIN = 3;
    public static final int PLAYER_LEAVE = 4;
    public static final int PLAYER_MOVE = 5;
    public static final int CHAT = 6;
    public static final int BLOCK_CHANGE = 7;
    public static final int BLOCK_ACTION = 8;
    public static final int REJECT = 9;
    public static final int PLAYER_DATA = 10;
    public static final int PING = 11;
    public static final int PONG = 12;
    public static final int DISCONNECT = 13;

    /** REJECT reason codes that are not version statuses. */
    public static final int REJECT_DUPLICATE_NAME = 100;

    /** Standard disconnect reasons. */
    public static final String DISCONNECT_TIMEOUT = "Timed out";
    public static final String DISCONNECT_PROTOCOL_ERROR = "Protocol error";
    public static final String DISCONNECT_SERVER_CLOSED = "Server closed";

    /** A player as seen by other clients. */
    public record PlayerState(int id, String name, float x, float y,
                              boolean facingRight, boolean walking) {
    }

    /** A chat or system message broadcast by the host. */
    public record ChatMessage(String sender, String message) {
    }

    /** A single block update. */
    public record BlockChange(int x, int y, BlockType type) {
    }

    /**
     * Player data with a synchronization revision. The server increments the
     * revision whenever it applies an authoritative change (such as a command)
     * and clients echo back the last revision they received when uploading
     * their state, so stale uploads cannot overwrite newer server changes.
     */
    public record PlayerDataSync(PlayerData data, long revision) {
    }

    /** Result of a version handshake. */
    public enum VersionStatus {
        COMPATIBLE,
        OUTDATED_CLIENT,
        OUTDATED_SERVER,
        INCOMPATIBLE_CLIENT
    }

    private LanProtocol() {
    }

    /**
     * Checks whether a client can join a server. Exact matches are compatible;
     * older clients and older servers get their respective messages.
     */
    public static VersionStatus versionStatus(int clientVersion, int serverVersion) {
        if (clientVersion == serverVersion) {
            return VersionStatus.COMPATIBLE;
        }
        if (clientVersion < serverVersion) {
            return VersionStatus.OUTDATED_CLIENT;
        }
        return VersionStatus.OUTDATED_SERVER;
    }

    /** Returns the user-facing disconnect reason for a version mismatch. */
    public static String clientVersionMessage(VersionStatus status, int serverVersion) {
        return switch (status) {
            case COMPATIBLE -> "";
            case OUTDATED_CLIENT -> "Outdated client! Please use " + serverVersion;
            case OUTDATED_SERVER -> "Outdated server! I'm still on " + PROTOCOL_VERSION;
            case INCOMPATIBLE_CLIENT -> "Incompatible client! Please use " + serverVersion;
        };
    }

    public static void writePlayerData(DataOutput out, PlayerData data) throws IOException {
        PlayerDataStore.write(out, data);
    }

    public static PlayerData readPlayerData(DataInput in, String defaultName) throws IOException {
        return PlayerDataStore.read(in, defaultName);
    }

    public static void writePlayerDataSync(DataOutput out, PlayerDataSync sync) throws IOException {
        writePlayerData(out, sync.data());
        out.writeLong(sync.revision());
    }

    public static PlayerDataSync readPlayerDataSync(DataInput in, String defaultName) throws IOException {
        return new PlayerDataSync(readPlayerData(in, defaultName), in.readLong());
    }

    public static void writePlayerState(DataOutput out, PlayerState state) throws IOException {
        out.writeInt(state.id());
        out.writeUTF(state.name());
        out.writeFloat(state.x());
        out.writeFloat(state.y());
        out.writeBoolean(state.facingRight());
        out.writeBoolean(state.walking());
    }

    public static PlayerState readPlayerState(DataInput in) throws IOException {
        int id = in.readInt();
        String name = in.readUTF();
        float x = in.readFloat();
        float y = in.readFloat();
        boolean facingRight = in.readBoolean();
        boolean walking = in.readBoolean();
        return new PlayerState(id, name, x, y, facingRight, walking);
    }
}
