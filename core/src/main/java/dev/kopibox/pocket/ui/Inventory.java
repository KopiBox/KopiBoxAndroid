// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

import dev.kopibox.pocket.world.BlockType;

/** The player's 27-slot main inventory, separate from the hotbar. */
public final class Inventory {
    public static final int SLOT_COUNT = 27;
    public static final int COLUMNS = 9;
    public static final int MAX_STACK_SIZE = 64;

    private final BlockType[] items = new BlockType[SLOT_COUNT];
    private final int[] counts = new int[SLOT_COUNT];

    public int size() { return SLOT_COUNT; }
    public BlockType item(int index) { return items[index]; }
    public int count(int index) { return counts[index]; }

    public void set(int index, BlockType item, int count) {
        if (index < 0 || index >= SLOT_COUNT) throw new IndexOutOfBoundsException(index);
        if (item == null || item.isAir() || count <= 0) {
            items[index] = null;
            counts[index] = 0;
            return;
        }
        items[index] = item;
        counts[index] = Math.min(count, MAX_STACK_SIZE);
    }

    /**
     * Adds items to matching stacks first, then to empty slots.
     *
     * @return how many items could not fit
     */
    public int add(BlockType item, int amount) {
        if (item == null || item.isAir() || amount <= 0) {
            return Math.max(0, amount);
        }
        int remaining = amount;
        for (int i = 0; i < items.length && remaining > 0; i++) {
            if (items[i] == item && counts[i] < MAX_STACK_SIZE) {
                int added = Math.min(remaining, MAX_STACK_SIZE - counts[i]);
                counts[i] += added;
                remaining -= added;
            }
        }
        for (int i = 0; i < items.length && remaining > 0; i++) {
            if (items[i] == null || counts[i] <= 0) {
                int added = Math.min(remaining, MAX_STACK_SIZE);
                items[i] = item;
                counts[i] = added;
                remaining -= added;
            }
        }
        return remaining;
    }

    public void clear() {
        java.util.Arrays.fill(items, null);
        java.util.Arrays.fill(counts, 0);
    }
}
