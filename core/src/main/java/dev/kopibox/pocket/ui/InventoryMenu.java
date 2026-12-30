// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

/**
 * Layout helpers for the inventory screen.
 */
public final class InventoryMenu {
    public static final float PANEL_WIDTH = 760.0f;
    public static final float PANEL_HEIGHT = 420.0f;
    public static final float SLOT_SIZE = 56.0f;
    public static final float SLOT_GAP_X = 80.0f;
    public static final float SLOT_GAP_Y = 68.0f;
    public static final float GRID_X = 28.0f;
    public static final float GRID_Y = 82.0f;
    public static final float HOTBAR_LABEL_Y = 302.0f;
    public static final float HOTBAR_Y = 322.0f;

    private InventoryMenu() {
    }

    public static float panelX(int windowWidth) {
        return (windowWidth - PANEL_WIDTH) / 2.0f;
    }

    public static float panelY(int windowHeight) {
        return (windowHeight - PANEL_HEIGHT) / 2.0f;
    }

    public static float inventorySlotX(int windowWidth, int index) {
        return panelX(windowWidth) + GRID_X + (index % Inventory.COLUMNS) * SLOT_GAP_X;
    }

    public static float inventorySlotY(int windowHeight, int index) {
        return panelY(windowHeight) + GRID_Y + (index / Inventory.COLUMNS) * SLOT_GAP_Y;
    }

    public static float hotbarSlotX(int windowWidth, int index) {
        return panelX(windowWidth) + GRID_X + index * SLOT_GAP_X;
    }

    public static float hotbarSlotY(int windowHeight) {
        return panelY(windowHeight) + HOTBAR_Y;
    }

    public static int inventorySlotAt(float mouseX, float mouseY, int windowWidth, int windowHeight) {
        for (int i = 0; i < Inventory.SLOT_COUNT; i++) {
            float x = inventorySlotX(windowWidth, i);
            float y = inventorySlotY(windowHeight, i);
            if (contains(mouseX, mouseY, x, y, SLOT_SIZE, SLOT_SIZE)) {
                return i;
            }
        }
        return -1;
    }

    public static int hotbarSlotAt(float mouseX, float mouseY, int windowWidth, int windowHeight, int hotbarSize) {
        for (int i = 0; i < hotbarSize; i++) {
            float x = hotbarSlotX(windowWidth, i);
            float y = hotbarSlotY(windowHeight);
            if (contains(mouseX, mouseY, x, y, SLOT_SIZE, SLOT_SIZE)) {
                return i;
            }
        }
        return -1;
    }

    public static boolean contains(float mouseX, float mouseY,
                                   float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width
                && mouseY >= y && mouseY < y + height;
    }
}
