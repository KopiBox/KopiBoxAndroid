package dev.kopibox.pocket.server;

import dev.kopibox.pocket.world.BlockType;
import dev.kopibox.pocket.world.GameMode;
import dev.kopibox.pocket.world.Player;

/** Shared command execution for integrated and dedicated servers. */
public final class CommandExecutor {

    public interface Context {
        String senderName();
        boolean isConsole();
        boolean isLanHost();
        int permissionLevel();
        OperatorStore operators();

        default boolean can(int level) { return isConsole() || permissionLevel() >= level; }
        void reply(String message);
        void broadcastSystem(String message);
        /** @return true if game mode was applied */
        boolean setGameMode(GameMode mode, String targetName);
        void give(BlockType type, int count);
        default void give(BlockType type, int count, String targetName) { give(type, count); }
        void teleport(float x, float y);
        default void teleport(float x, float y, String targetName) { teleport(x, y); }
        void clearInventory();
        default void clearInventory(String targetName) { clearInventory(); }
        void stopServer();
        boolean opTarget(String name, int level);
        boolean deopTarget(String name);
        Integer targetLevel(String name);
    }

    private CommandExecutor() {}

    public static void execute(String raw, Context ctx) {
        String message = raw == null ? "" : raw.trim();
        if (!message.startsWith("/")) return;
        String[] parts = message.substring(1).trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) return;
        String command = parts[0].toLowerCase();

        switch (command) {
            case "help" -> {
                ctx.reply("Commands: /help, /gamemode, /give, /tp, /clearinventory, /op, /deop, /stop");
                ctx.reply("Usage: /gamemode <survival|s|building|b> [player], /give <block_id> [count] [player], /tp <x> <y> [player], /clearinventory [player]");
                ctx.reply("Permission levels: 2=gameplay cmds, 3=op/deop, 4=stop (dedicated server only).");
            }
            case "gamemode" -> handleGamemode(parts, ctx);
            case "give" -> handleGive(parts, ctx);
            case "tp" -> handleTp(parts, ctx);
            case "clearinventory", "clear" -> handleClear(parts, ctx);
            case "op" -> handleOp(parts, ctx);
            case "deop" -> handleDeop(parts, ctx);
            case "stop" -> handleStop(ctx);
            default -> ctx.reply("Unknown command. Try /help");
        }
    }

    private static void handleGamemode(String[] parts, Context ctx) {
        if (!ctx.can(2)) { deny(ctx, 2); return; }
        if (parts.length < 2 || parts.length > 3) {
            ctx.reply("Usage: /gamemode <survival|s|building|b> [player]");
            return;
        }
        String modeArg = parts[1].toLowerCase();
        GameMode mode;
        if ("survival".equals(modeArg) || "s".equals(modeArg)) {
            mode = GameMode.SURVIVAL;
        } else if ("building".equals(modeArg) || "b".equals(modeArg)) {
            mode = GameMode.BUILDING;
        } else {
            ctx.reply("Unknown game mode. Use survival or building.");
            return;
        }
        String target = parts.length == 3 ? parts[2] : null;
        if (target == null && (ctx.isConsole() || "Console".equals(ctx.senderName()))) {
            ctx.reply("Usage from console: /gamemode <survival|s|building|b> <player>");
            return;
        }
        if (target == null) target = ctx.senderName();
        if (ctx.setGameMode(mode, target)) {
            String modeName = mode == GameMode.SURVIVAL ? "survival" : "building";
            ctx.broadcastSystem("Set " + target + "'s game mode to " + modeName + ".");
        }
    }

    private static void handleGive(String[] parts, Context ctx) {
        if (!ctx.can(2)) { deny(ctx, 2); return; }
        if (parts.length < 2 || parts.length > 4) {
            ctx.reply("Usage: /give <block_id> [count] [player]");
            return;
        }
        BlockType type = BlockType.fromId(parts[1]);
        if (type == null || type.isAir()) {
            ctx.reply("Unknown block id: " + parts[1]);
            return;
        }
        int count = 64;
        String target = null;
        if (parts.length >= 3) {
            try {
                count = Integer.parseInt(parts[2]);
            } catch (NumberFormatException e) {
                target = parts[2];
            }
        }
        if (parts.length == 4) {
            if (target != null) {
                ctx.reply("Usage: /give <block_id> [count] [player]");
                return;
            }
            target = parts[3];
        }
        if (count <= 0) { ctx.reply("Count must be greater than 0."); return; }
        int given = Math.min(count, 999);
        ctx.give(type, given, target);
        if (target == null) {
            ctx.reply("Gave " + given + " " + type.id() + ".");
        } else {
            ctx.reply("Gave " + given + " " + type.id() + " to " + target + ".");
        }
    }

    private static void handleTp(String[] parts, Context ctx) {
        if (!ctx.can(2)) { deny(ctx, 2); return; }
        if (parts.length < 3 || parts.length > 4) {
            ctx.reply("Usage: /tp <x> <y> [player]");
            return;
        }
        try {
            float x = Float.parseFloat(parts[1]);
            float y = Float.parseFloat(parts[2]);
            String target = parts.length == 4 ? parts[3] : null;
            ctx.teleport(x, y, target);
            if (target == null) {
                ctx.reply("Teleported to " + x + ", " + y + ".");
            } else {
                ctx.reply("Teleported " + target + " to " + x + ", " + y + ".");
            }
        } catch (NumberFormatException e) {
            ctx.reply("Coordinates must be numbers.");
        }
    }

    private static void handleClear(String[] parts, Context ctx) {
        if (!ctx.can(2)) { deny(ctx, 2); return; }
        if (parts.length > 2) { ctx.reply("Usage: /clearinventory [player]"); return; }
        String target = parts.length == 2 ? parts[1] : null;
        ctx.clearInventory(target);
        if (target == null) {
            ctx.reply("Cleared inventory and hotbar.");
        } else {
            ctx.reply("Cleared " + target + "'s inventory and hotbar.");
        }
    }

    private static void handleOp(String[] parts, Context ctx) {
        if (!ctx.can(3)) { deny(ctx, 3); return; }
        if (parts.length < 2 || parts.length > 3) { ctx.reply("Usage: /op <player> [level]"); return; }
        String target = parts[1];
        int level = OperatorStore.DEFAULT_OP_LEVEL;
        if (parts.length == 3) {
            try { level = Integer.parseInt(parts[2]); }
            catch (NumberFormatException e) { ctx.reply("Level must be a number (1-4)."); return; }
        }
        if (level < 1 || level > 4) { ctx.reply("Level must be between 1 and 4."); return; }
        if (!ctx.isConsole() && level > ctx.permissionLevel()) {
            ctx.reply("You cannot grant a level higher than your own (" + ctx.permissionLevel() + ").");
            return;
        }
        ctx.opTarget(target, level);
        ctx.broadcastSystem("Made " + target + " a server operator (level " + level + ").");
    }

    private static void handleDeop(String[] parts, Context ctx) {
        if (!ctx.can(3)) { deny(ctx, 3); return; }
        if (parts.length != 2) { ctx.reply("Usage: /deop <player>"); return; }
        String target = parts[1];
        Integer targetLevel = ctx.targetLevel(target);
        if (targetLevel == null || targetLevel <= 0) { ctx.reply(target + " is not an operator."); return; }
        if (!ctx.isConsole() && targetLevel >= ctx.permissionLevel() && !target.equalsIgnoreCase(ctx.senderName())) {
            ctx.reply("You cannot deop an operator with equal or higher level.");
            return;
        }
        ctx.deopTarget(target);
        ctx.broadcastSystem("Made " + target + " no longer a server operator.");
    }

    private static void handleStop(Context ctx) {
        if (ctx.isLanHost()) {
            ctx.reply("Use Pause > Close LAN / Save & Title for a LAN world. /stop is for dedicated servers.");
            return;
        }
        if (!ctx.can(4)) { deny(ctx, 4); return; }
        ctx.broadcastSystem("Stopping the server...");
        ctx.stopServer();
    }

    private static void deny(Context ctx, int level) {
        ctx.reply("You do not have permission to use this command (requires level " + level + ").");
    }
}
