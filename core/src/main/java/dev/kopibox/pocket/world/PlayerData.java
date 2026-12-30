// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.world;

import java.util.ArrayList;
import java.util.List;

/**
 * Serializable player state shared by the client and the server. Each player
 * gets one file per world, so hosts no longer overwrite a joining player's
 * inventory.
 */
public record PlayerData(String name, float x, float y, int health,
                         GameMode gameMode, List<Slot> hotbar, List<Slot> inventory) {

    public static final int DEFAULT_HOTBAR_SIZE = 9;
    public static final int DEFAULT_INVENTORY_SIZE = 27;
    public static final int MAX_STACK_SIZE = 64;

    /** One item stack in a hotbar or inventory slot. */
    public record Slot(String item, int count) {

        public Slot(BlockType type, int count) {
            this(type == null || type.isAir() ? "" : type.name(), clampCount(count));
        }

        public Slot {
            count = clampCount(count);
            if (item == null || item.isEmpty() || "AIR".equals(item)) {
                item = "";
            }
        }

        public static Slot empty() {
            return new Slot("", 0);
        }

        /** @return the block in this slot, or {@code null} for an empty slot */
        public BlockType blockType() {
            if (item == null || item.isEmpty()) {
                return null;
            }
            try {
                BlockType type = BlockType.valueOf(item);
                return type.isAir() ? null : type;
            } catch (IllegalArgumentException exception) {
                return null;
            }
        }

        private static int clampCount(int count) {
            return Math.max(0, Math.min(MAX_STACK_SIZE, count));
        }
    }

    public PlayerData {
        name = name == null || name.trim().isEmpty() ? "Player" : name.trim();
        health = Math.max(0, Math.min(Player.MAX_HEALTH, health));
        gameMode = gameMode == null ? GameMode.SURVIVAL : gameMode;
        hotbar = List.copyOf(hotbar == null ? List.of() : hotbar);
        inventory = List.copyOf(inventory == null ? List.of() : inventory);
    }

    /** Creates the starter data for a player who has never joined this world. */
    public static PlayerData defaults(String name, float x, float y, GameMode gameMode) {
        BlockType[] starter = {
                BlockType.GRASS, BlockType.DIRT, BlockType.STONE,
                BlockType.COBBLESTONE, BlockType.GRAVEL, BlockType.WOOD_PLANKS,
                BlockType.WOOD_LOG, BlockType.SAND, BlockType.LEAVES
        };
        List<Slot> hotbar = new ArrayList<>(DEFAULT_HOTBAR_SIZE);
        for (BlockType type : starter) {
            hotbar.add(new Slot(type, 64));
        }
        List<Slot> inventory = new ArrayList<>(DEFAULT_INVENTORY_SIZE);
        for (int index = 0; index < DEFAULT_INVENTORY_SIZE; index++) {
            inventory.add(Slot.empty());
        }
        return new PlayerData(name, x, y, Player.MAX_HEALTH, gameMode, hotbar, inventory);
    }

    /** Returns a copy with the server's canonical name for this player. */
    public PlayerData withName(String newName) {
        return new PlayerData(newName, x, y, health, gameMode, hotbar, inventory);
    }

    /** Returns a copy with the given position. */
    public PlayerData withPosition(float newX, float newY) {
        return new PlayerData(name, newX, newY, health, gameMode, hotbar, inventory);
    }

    /** Returns a copy with the given game mode, resetting health when entering building mode. */
    public PlayerData withGameMode(GameMode newGameMode) {
        int newHealth = newGameMode == GameMode.BUILDING ? Player.MAX_HEALTH : health;
        return new PlayerData(name, x, y, newHealth, newGameMode, hotbar, inventory);
    }

    /** Returns a copy with all hotbar and inventory slots emptied. */
    public PlayerData withClearedInventory() {
        List<Slot> emptyHotbar = new ArrayList<>(hotbar.size());
        for (int index = 0; index < hotbar.size(); index++) {
            emptyHotbar.add(Slot.empty());
        }
        List<Slot> emptyInventory = new ArrayList<>(inventory.size());
        for (int index = 0; index < inventory.size(); index++) {
            emptyInventory.add(Slot.empty());
        }
        return new PlayerData(name, x, y, health, gameMode, emptyHotbar, emptyInventory);
    }

    /**
     * Returns a copy with {@code count} of {@code type} added to matching
     * stacks first, then to empty slots in the hotbar and then the inventory.
     * Items that do not fit are discarded.
     */
    public PlayerData withAddedItem(BlockType type, int count) {
        if (type == null || type.isAir() || count <= 0) {
            return this;
        }
        List<Slot> newHotbar = new ArrayList<>(hotbar);
        List<Slot> newInventory = new ArrayList<>(inventory);
        int remaining = addToSlots(newHotbar, type, count);
        if (remaining > 0) {
            remaining = addToSlots(newInventory, type, remaining);
        }
        return new PlayerData(name, x, y, health, gameMode, newHotbar, newInventory);
    }

    private static int addToSlots(List<Slot> slots, BlockType type, int amount) {
        int remaining = amount;
        for (int index = 0; index < slots.size() && remaining > 0; index++) {
            Slot slot = slots.get(index);
            if (type.name().equals(slot.item()) && slot.count() < MAX_STACK_SIZE) {
                int added = Math.min(remaining, MAX_STACK_SIZE - slot.count());
                slots.set(index, new Slot(slot.item(), slot.count() + added));
                remaining -= added;
            }
        }
        for (int index = 0; index < slots.size() && remaining > 0; index++) {
            Slot slot = slots.get(index);
            if (slot.count() <= 0) {
                int added = Math.min(remaining, MAX_STACK_SIZE);
                slots.set(index, new Slot(type, added));
                remaining -= added;
            }
        }
        return remaining;
    }
}
