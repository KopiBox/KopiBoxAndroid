// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.controls;

import dev.kopibox.pocket.graphics.BitmapFont;
import dev.kopibox.pocket.graphics.Renderer;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The on-screen virtual controls for the pocket edition.
 *
 * <p>A 4-way W/A/S/D directional pad is anchored to the bottom-left corner
 * and mirrors the desktop game's WASD bindings. Action buttons anchored to
 * the bottom-right map the desktop mouse buttons and secondary keys:</p>
 * <ul>
 *   <li>{@code PLACE} - left click (place the selected block)</li>
 *   <li>{@code MINE} - right click (break the block under the cursor)</li>
 *   <li>{@code INV} - the E key (open/close the inventory)</li>
 *   <li>{@code PAUSE} - the Escape key (open/close the pause menu)</li>
 *   <li>{@code CHAT} - the T key (chat / slash commands), anchored top-right</li>
 *   <li>{@code DBG} - the F3 key (debug overlay), anchored top-right</li>
 * </ul>
 *
 * <p>Multiple simultaneous pointers are supported: each touch pointer is
 * tracked separately, so a held direction combines smoothly with action
 * button presses.</p>
 */
public final class Hud {

    /** Identifies a virtual HUD button. */
    public enum Button {
        W, A, S, D, PLACE, MINE, INV, PAUSE, CHAT, DBG, NONE
    }

    private static final float PAD_SIZE = 76.0f;
    private static final float PAD_GAP = 8.0f;
    private static final float MARGIN = 20.0f;
    private static final float ACTION_SIZE = 84.0f;
    private static final float ACTION_GAP = 10.0f;
    private static final float DBG_WIDTH = 64.0f;
    private static final float CHAT_WIDTH = 72.0f;
    private static final float DBG_HEIGHT = 40.0f;

    /** Rectangles per button: {x, y, width, height}. */
    private final Map<Button, float[]> rects = new EnumMap<>(Button.class);

    private float width;
    private float height;

    /** Recomputes the button layout for the given virtual view size. */
    public void layout(float viewWidth, float viewHeight) {
        this.width = viewWidth;
        this.height = viewHeight;

        // Directional pad: a cross anchored bottom-left.
        float bottom = height - MARGIN;
        float rowBottomY = bottom - PAD_SIZE;
        float rowMiddleY = rowBottomY - PAD_SIZE - PAD_GAP;
        float rowTopY = rowMiddleY - PAD_SIZE - PAD_GAP;
        float columnLeftX = MARGIN;
        float columnMiddleX = MARGIN + PAD_SIZE + PAD_GAP;
        float columnRightX = columnMiddleX + PAD_SIZE + PAD_GAP;
        rects.put(Button.W, new float[]{columnMiddleX, rowTopY, PAD_SIZE, PAD_SIZE});
        rects.put(Button.A, new float[]{columnLeftX, rowMiddleY, PAD_SIZE, PAD_SIZE});
        rects.put(Button.S, new float[]{columnMiddleX, rowBottomY, PAD_SIZE, PAD_SIZE});
        rects.put(Button.D, new float[]{columnRightX, rowMiddleY, PAD_SIZE, PAD_SIZE});

        // Action cluster: a 2x2 grid anchored bottom-right.
        float actionLeftX = width - MARGIN - ACTION_SIZE * 2.0f - ACTION_GAP;
        float actionRightX = width - MARGIN - ACTION_SIZE;
        float actionTopY = height - MARGIN - ACTION_SIZE * 2.0f - ACTION_GAP;
        float actionBottomY = height - MARGIN - ACTION_SIZE;
        rects.put(Button.PLACE, new float[]{actionLeftX, actionTopY, ACTION_SIZE, ACTION_SIZE});
        rects.put(Button.MINE, new float[]{actionRightX, actionTopY, ACTION_SIZE, ACTION_SIZE});
        rects.put(Button.INV, new float[]{actionLeftX, actionBottomY, ACTION_SIZE, ACTION_SIZE});
        rects.put(Button.PAUSE, new float[]{actionRightX, actionBottomY, ACTION_SIZE, ACTION_SIZE});

        // Chat and debug toggles: small buttons anchored top-right.
        rects.put(Button.DBG, new float[]{width - MARGIN - DBG_WIDTH, MARGIN, DBG_WIDTH, DBG_HEIGHT});
        rects.put(Button.CHAT, new float[]{
                width - MARGIN - DBG_WIDTH - PAD_GAP - CHAT_WIDTH, MARGIN, CHAT_WIDTH, DBG_HEIGHT});
    }

    /** Returns the HUD button containing the given virtual point. */
    public Button buttonAt(float x, float y) {
        for (Map.Entry<Button, float[]> entry : rects.entrySet()) {
            if (entry.getKey() == Button.NONE) {
                continue;
            }
            float[] rect = entry.getValue();
            if (Renderer.contains(x, y, rect[0], rect[1], rect[2], rect[3])) {
                return entry.getKey();
            }
        }
        return Button.NONE;
    }

    /**
     * Returns the directional pad button containing the given point, or
     * {@link Button#NONE}. Used to let a finger slide between directions
     * without lifting.
     */
    public Button dpadButtonAt(float x, float y) {
        Button button = buttonAt(x, y);
        switch (button) {
            case W:
            case A:
            case S:
            case D:
                return button;
            default:
                return Button.NONE;
        }
    }

    /** Returns whether the given point lies over any HUD button. */
    public boolean covers(float x, float y) {
        return buttonAt(x, y) != Button.NONE;
    }

    /** Draws the HUD. {@code activeButtons} are highlighted. */
    public void draw(Renderer renderer, Set<Button> activeButtons) {
        for (Map.Entry<Button, float[]> entry : rects.entrySet()) {
            Button button = entry.getKey();
            float[] rect = entry.getValue();
            boolean pressed = activeButtons.contains(button);
            drawPanel(renderer, rect[0], rect[1], rect[2], rect[3], pressed);
            drawLabel(renderer, button, rect[0], rect[1], rect[2], rect[3]);
        }
    }

    private void drawPanel(Renderer renderer, float x, float y, float width, float height, boolean pressed) {
        if (pressed) {
            renderer.drawSolid(x, y, width, height, 0.30f, 0.30f, 0.38f, 0.65f);
            renderer.drawSolid(x, y, width, 2, 1.0f, 1.0f, 1.0f, 0.35f);
            renderer.drawSolid(x, y + height - 2, width, 2, 1.0f, 1.0f, 1.0f, 0.35f);
            renderer.drawSolid(x, y, 2, height, 1.0f, 1.0f, 1.0f, 0.35f);
            renderer.drawSolid(x + width - 2, y, 2, height, 1.0f, 1.0f, 1.0f, 0.35f);
        } else {
            renderer.drawSolid(x, y, width, height, 0.06f, 0.06f, 0.08f, 0.55f);
            renderer.drawSolid(x, y, width, 2, 1.0f, 1.0f, 1.0f, 0.12f);
            renderer.drawSolid(x, y + height - 2, width, 2, 1.0f, 1.0f, 1.0f, 0.12f);
            renderer.drawSolid(x, y, 2, height, 1.0f, 1.0f, 1.0f, 0.12f);
            renderer.drawSolid(x + width - 2, y, 2, height, 1.0f, 1.0f, 1.0f, 0.12f);
        }
    }

    private void drawLabel(Renderer renderer, Button button, float x, float y, float width, float height) {
        String label;
        int scale;
        switch (button) {
            case W:
            case A:
            case S:
            case D:
                label = button.name();
                scale = 3;
                break;
            case DBG:
                label = "F3";
                scale = 2;
                break;
            default:
                label = button.name();
                scale = 2;
                break;
        }
        float textX = x + (width - BitmapFont.textWidth(label, scale)) / 2.0f;
        float textY = y + (height - BitmapFont.textHeight(scale)) / 2.0f;
        renderer.drawText(label, textX, textY, scale, 1.0f, 1.0f, 1.0f, 0.9f);
    }

    /** A fresh set for tracking held buttons. */
    public static Set<Button> newActiveSet() {
        return EnumSet.noneOf(Button.class);
    }
}
