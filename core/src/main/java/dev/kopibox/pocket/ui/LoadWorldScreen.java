// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

import dev.kopibox.pocket.world.WorldStore;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Layout, hit-testing, and selection state for the load world screen. The
 * world list is read from the worlds folder once, when the screen opens.
 */
public final class LoadWorldScreen {

    /** How many worlds fit in the list without scrolling. */
    public static final int MAX_VISIBLE_WORLDS = 5;

    public static final int ROW_HEIGHT = 56;
    public static final int ROW_GAP = 6;
    public static final int BUTTON_WIDTH = 240;
    public static final int BUTTON_HEIGHT = 48;

    public static final int DELETE_BUTTON_SIZE = 44;
    public static final int DELETE_BUTTON_MARGIN = 8;

    public static final float PANEL_WIDTH = 460.0f;
    public static final float PANEL_HEIGHT = 500.0f;
    /** Distance between the panel edge and the content. */
    public static final int INSET = 30;
    /** Top of the first row, relative to the top of the panel. */
    public static final int LIST_Y = 80;
    /** The hint below the world list. */
    public static final int HINT_Y = 392;
    public static final int BACK_Y = 440;

    public static final float CONFIRM_WIDTH = 380.0f;
    public static final float CONFIRM_HEIGHT = 170.0f;
    public static final float CONFIRM_BUTTON_WIDTH = 150.0f;
    public static final float CONFIRM_BUTTON_HEIGHT = 48.0f;
    public static final float CONFIRM_BUTTON_GAP = 20.0f;

    public static final int LIST_WIDTH = (int) (PANEL_WIDTH - INSET * 2);

    private static final DateTimeFormatter LAST_PLAYED_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.ENGLISH);

    private final List<WorldStore.WorldEntry> worlds;
    private int selectedIndex;
    private int scrollOffset;
    private double pendingScroll;
    private WorldStore.WorldEntry pendingDelete;

    public LoadWorldScreen() {
        this.worlds = WorldStore.listWorlds();
    }

    /** @return the saved worlds shown by this screen */
    public List<WorldStore.WorldEntry> worlds() {
        return worlds;
    }

    /** @return whether there are no saved worlds */
    public boolean isEmpty() {
        return worlds.isEmpty();
    }

    /** @return the world highlighted by keyboard selection, or null */
    public WorldStore.WorldEntry selectedWorld() {
        return worldAt(selectedIndex - scrollOffset);
    }

    /**
     * @param visibleRow a row index between {@code 0} and
     *                   {@link #visibleCount()}
     * @return the world shown in the given visible row, or {@code null}
     */
    public WorldStore.WorldEntry worldAt(int visibleRow) {
        int index = scrollOffset + visibleRow;
        if (index < 0 || index >= worlds.size()) {
            return null;
        }
        return worlds.get(index);
    }

    /** @return the index into {@link #worlds()} of the keyboard selection */
    public int selectedIndex() {
        return selectedIndex;
    }

    /** @return how many rows are currently shown */
    public int visibleCount() {
        return Math.min(worlds.size(), MAX_VISIBLE_WORLDS);
    }

    /** @return how far the list is scrolled down */
    public int scrollOffset() {
        return scrollOffset;
    }

    /** @return the furthest the list can scroll down */
    public int maxScroll() {
        return Math.max(0, worlds.size() - MAX_VISIBLE_WORLDS);
    }

    /** Moves the keyboard selection to the next world. */
    public void selectNext() {
        if (!worlds.isEmpty()) {
            selectedIndex = Math.min(selectedIndex + 1, worlds.size() - 1);
            ensureSelectedVisible();
        }
    }

    /** Moves the keyboard selection to the previous world. */
    public void selectPrevious() {
        if (!worlds.isEmpty()) {
            selectedIndex = Math.max(selectedIndex - 1, 0);
            ensureSelectedVisible();
        }
    }

    /** Scrolls the list by mouse wheel notches or trackpad deltas. */
    public void addScroll(double delta) {
        pendingScroll += delta;
        int rows = (int) pendingScroll;
        pendingScroll -= rows;
        if (rows != 0) {
            scrollOffset = clamp(scrollOffset + rows, 0, maxScroll());
            keepSelectionVisible();
        }
    }

    /** Sets the scroll offset directly, clamped to valid bounds. */
    public void setScrollOffset(int offset) {
        pendingScroll = 0.0;
        scrollOffset = clamp(offset, 0, maxScroll());
        keepSelectionVisible();
    }

    /** Selects the world at the given absolute index. */
    public void select(int index) {
        if (!worlds.isEmpty()) {
            selectedIndex = clamp(index, 0, worlds.size() - 1);
            ensureSelectedVisible();
        }
    }

    private void keepSelectionVisible() {
        if (!worlds.isEmpty()) {
            selectedIndex = clamp(selectedIndex, scrollOffset,
                    scrollOffset + visibleCount() - 1);
        }
    }

    /** @return the world awaiting delete confirmation, or {@code null} */
    public WorldStore.WorldEntry pendingDeleteWorld() {
        return pendingDelete;
    }

    /** @return whether the delete confirmation dialog is open */
    public boolean isConfirmingDelete() {
        return pendingDelete != null;
    }

    /** Opens the delete confirmation for a world shown in this screen. */
    public void requestDelete(WorldStore.WorldEntry world) {
        if (world != null && worlds.contains(world)) {
            pendingDelete = world;
        }
    }

    /** Closes the delete confirmation dialog without deleting anything. */
    public void cancelDelete() {
        pendingDelete = null;
    }

    /**
     * Removes a deleted world from the list and keeps the selection valid.
     */
    public void removeWorld(WorldStore.WorldEntry world) {
        int index = worlds.indexOf(world);
        if (index >= 0) {
            worlds.remove(index);
            if (index < selectedIndex) {
                selectedIndex--;
            }
        }
        if (pendingDelete == world) {
            pendingDelete = null;
        }
        if (worlds.isEmpty()) {
            selectedIndex = 0;
            scrollOffset = 0;
            return;
        }
        selectedIndex = clamp(selectedIndex, 0, worlds.size() - 1);
        scrollOffset = clamp(scrollOffset, 0, maxScroll());
        ensureSelectedVisible();
    }

    /** @return a display string for a last-played timestamp */
    public static String lastPlayedText(long timestamp) {
        if (timestamp <= 0L) {
            return "Never played";
        }
        return LAST_PLAYED_FORMAT.format(
                Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()));
    }

    private void ensureSelectedVisible() {
        if (selectedIndex < scrollOffset) {
            scrollOffset = selectedIndex;
        }
        int lastVisible = scrollOffset + MAX_VISIBLE_WORLDS - 1;
        if (selectedIndex > lastVisible) {
            scrollOffset = selectedIndex - MAX_VISIBLE_WORLDS + 1;
        }
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    /**
     * @return the visible row under the cursor, or {@code -1} when the cursor
     *         is over no world
     */
    public int rowAt(float mouseX, float mouseY, int windowWidth, int windowHeight) {
        for (int row = 0; row < visibleCount(); row++) {
            if (contains(mouseX, mouseY, rowX(windowWidth), rowY(windowHeight, row),
                    LIST_WIDTH, ROW_HEIGHT)) {
                return row;
            }
        }
        return -1;
    }

    /**
     * @return the visible row whose delete button is under the cursor, or
     *         {@code -1} when no delete button is hovered
     */
    public int deleteButtonAt(float mouseX, float mouseY, int windowWidth, int windowHeight) {
        for (int row = 0; row < visibleCount(); row++) {
            if (contains(mouseX, mouseY, deleteButtonX(windowWidth),
                    deleteButtonY(windowHeight, row), DELETE_BUTTON_SIZE, DELETE_BUTTON_SIZE)) {
                return row;
            }
        }
        return -1;
    }

    public static float panelX(int windowWidth) {
        return (windowWidth - PANEL_WIDTH) / 2.0f;
    }

    public static float panelY(int windowHeight) {
        return (windowHeight - PANEL_HEIGHT) / 2.0f;
    }

    public static float rowX(int windowWidth) {
        return panelX(windowWidth) + INSET;
    }

    public static float rowY(int windowHeight, int visibleRow) {
        return panelY(windowHeight) + LIST_Y + visibleRow * (ROW_HEIGHT + ROW_GAP);
    }

    public static float deleteButtonX(int windowWidth) {
        return rowX(windowWidth) + LIST_WIDTH - DELETE_BUTTON_MARGIN - DELETE_BUTTON_SIZE;
    }

    public static float deleteButtonY(int windowHeight, int visibleRow) {
        return rowY(windowHeight, visibleRow) + (ROW_HEIGHT - DELETE_BUTTON_SIZE) / 2.0f;
    }

    public static float backX(int windowWidth) {
        return (windowWidth - BUTTON_WIDTH) / 2.0f;
    }

    public static float backY(int windowHeight) {
        return panelY(windowHeight) + BACK_Y;
    }

    public static float confirmX(int windowWidth) {
        return (windowWidth - CONFIRM_WIDTH) / 2.0f;
    }

    public static float confirmY(int windowHeight) {
        return panelY(windowHeight) + (PANEL_HEIGHT - CONFIRM_HEIGHT) / 2.0f;
    }

    public static float confirmDeleteX(int windowWidth) {
        return confirmX(windowWidth)
                + (CONFIRM_WIDTH - CONFIRM_BUTTON_WIDTH * 2 - CONFIRM_BUTTON_GAP) / 2.0f;
    }

    public static float confirmCancelX(int windowWidth) {
        return confirmDeleteX(windowWidth) + CONFIRM_BUTTON_WIDTH + CONFIRM_BUTTON_GAP;
    }

    public static float confirmButtonY(int windowHeight) {
        return confirmY(windowHeight) + CONFIRM_HEIGHT - CONFIRM_BUTTON_HEIGHT - 18.0f;
    }

    public static boolean contains(float mouseX, float mouseY,
                                   float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width
                && mouseY >= y && mouseY < y + height;
    }
}
