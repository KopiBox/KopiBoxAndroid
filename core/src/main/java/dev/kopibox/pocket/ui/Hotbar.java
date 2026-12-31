// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

import dev.kopibox.pocket.world.BlockType;

/**
 * The player's item bar. It holds one slot per placeable block and tracks
 * which slot is selected.
 */
public final class Hotbar {

    public static final int SLOT_SIZE = 56;
    public static final int SLOT_GAP = 8;
    public static final int BOTTOM_MARGIN = 8;
    public static final int ICON_SIZE = 40;
    public static final int DEFAULT_ITEM_COUNT = 64;
    public static final int MAX_STACK_SIZE = 64;

    private final BlockType[] items;
    private final int[] counts;
    private int selectedIndex;

    /**
     * Creates a hotbar holding the given blocks.
     *
     * @param items the placeable blocks, in slot order
     */
    public Hotbar(BlockType... items) {
        if (items.length == 0) {
            throw new IllegalArgumentException("A hotbar needs at least one item.");
        }

        for (BlockType item : items) {
            if (item == null || item.isAir()) {
                throw new IllegalArgumentException("Hotbar items must be placeable blocks.");
            }
        }

        this.items = items.clone();
        this.counts = new int[items.length];
        java.util.Arrays.fill(counts, DEFAULT_ITEM_COUNT);
    }

    public int size() {
        return items.length;
    }

    public BlockType item(int index) {
        return items[index];
    }

    public int selectedIndex() {
        return selectedIndex;
    }

    public BlockType selectedItem() {
        return items[selectedIndex];
    }

    public int count(int index) { return counts[index]; }
    public int selectedCount() { return counts[selectedIndex]; }

    public boolean consumeSelected() {
        if (counts[selectedIndex] <= 0) return false;
        counts[selectedIndex]--;
        return true;
    }

    public void setCount(int index, int count) {
        if (index < 0 || index >= counts.length) throw new IndexOutOfBoundsException(index);
        counts[index] = Math.max(0, count);
    }

    public void setItem(int index, BlockType item, int count) {
        if (index < 0 || index >= items.length) {
            throw new IndexOutOfBoundsException(index);
        }
        if (item == null || item.isAir() || count <= 0) {
            items[index] = BlockType.DIRT; // placeholder; hidden by count 0
            counts[index] = 0;
            return;
        }
        items[index] = item;
        setCount(index, Math.min(count, MAX_STACK_SIZE));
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
            if (counts[i] > 0 && items[i] == item && counts[i] < MAX_STACK_SIZE) {
                int added = Math.min(remaining, MAX_STACK_SIZE - counts[i]);
                counts[i] += added;
                remaining -= added;
            }
        }
        for (int i = 0; i < items.length && remaining > 0; i++) {
            if (counts[i] <= 0) {
                int added = Math.min(remaining, MAX_STACK_SIZE);
                items[i] = item;
                counts[i] = added;
                remaining -= added;
            }
        }
        return remaining;
    }

    /**
     * Selects a slot if the index is valid.
     *
     * @param index the slot to select
     */
    public void select(int index) {
        if (index >= 0 && index < items.length) {
            selectedIndex = index;
        }
    }

    public float totalWidth() {
        return (items.length + 1) * SLOT_SIZE + items.length * SLOT_GAP;
    }

    public float startX(int windowWidth) {
        return (windowWidth - totalWidth()) * 0.5f;
    }

    public float startY(int windowHeight) {
        return windowHeight - BOTTOM_MARGIN - SLOT_SIZE;
    }

    public float slotX(int index, int windowWidth) {
        return startX(windowWidth) + index * (SLOT_SIZE + SLOT_GAP);
    }

    public float slotY(int index, int windowHeight) {
        return startY(windowHeight);
    }

    /**
     * Returns whether a window-space point is anywhere on the bar, including
     * the gaps between slots.
     */
    public boolean contains(float x, float y, int windowWidth, int windowHeight) {
        float startX = startX(windowWidth);
        float startY = startY(windowHeight);
        return x >= startX
                && x < startX + totalWidth()
                && y >= startY
                && y < startY + SLOT_SIZE;
    }

    /**
     * Returns the slot under a window-space point.
     *
     * @return the slot index, or {@code -1} if the point is not on a slot
     */
    public int slotAt(float x, float y, int windowWidth, int windowHeight) {
        for (int index = 0; index < items.length; index++) {
            float slotX = slotX(index, windowWidth);
            float slotY = slotY(index, windowHeight);
            if (x >= slotX && x < slotX + SLOT_SIZE
                    && y >= slotY && y < slotY + SLOT_SIZE) {
                return index;
            }
        }

        float buttonX = startX(windowWidth) + items.length * (SLOT_SIZE + SLOT_GAP);
        if (x >= buttonX && x < buttonX + SLOT_SIZE
                && y >= startY(windowHeight) && y < startY(windowHeight) + SLOT_SIZE) {
            return items.length;
        }

        return -1;
    }
}
