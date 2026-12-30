// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

import dev.kopibox.pocket.net.LanProtocol;

/** Layout and input state for the Join Server screen. */
public final class JoinLanScreen {

    public static final int MAX_ADDRESS_LENGTH = 48;
    public static final String DEFAULT_ADDRESS = "127.0.0.1";

    public static final float PANEL_WIDTH = 460.0f;
    public static final float PANEL_HEIGHT = 300.0f;
    public static final int INSET = 30;
    public static final int FIELD_HEIGHT = 40;
    public static final int FIELD_WIDTH = (int) (PANEL_WIDTH - INSET * 2);
    public static final int OPTION_GAP = 12;
    public static final int OPTION_WIDTH = (FIELD_WIDTH - OPTION_GAP) / 2;
    public static final int ACTION_HEIGHT = 44;
    public static final int ADDRESS_LABEL_Y = 60;
    public static final int ADDRESS_FIELD_Y = 80;
    public static final int ACTION_Y = 170;
    public static final int STATUS_Y = 226;
    public static final int HINT_Y = 258;

    private final StringBuilder address = new StringBuilder(DEFAULT_ADDRESS);
    private boolean addressFocused = true;
    private String error = "";

    public void append(String text) {
        for (int index = 0; index < text.length() && address.length() < MAX_ADDRESS_LENGTH; index++) {
            char character = text.charAt(index);
            if (isAllowed(character)) {
                address.append(character);
            }
        }
    }

    public void backspace() {
        if (address.length() > 0) {
            address.deleteCharAt(address.length() - 1);
        }
    }

    /** Replaces the address field with filtered characters from {@code text}. */
    public void setAddress(String text) {
        address.setLength(0);
        setError("");
        if (text != null) {
            append(text);
        }
    }

    public String address() {
        return address.toString();
    }

    public boolean isAddressFocused() {
        return addressFocused;
    }

    public void setAddressFocused(boolean addressFocused) {
        this.addressFocused = addressFocused;
    }

    public void setError(String error) {
        this.error = error == null ? "" : error;
    }

    public String error() {
        return error;
    }

    /** @return the host portion of the address field */
    public String host() {
        String value = address.toString().trim();
        if (value.isEmpty()) {
            return DEFAULT_ADDRESS;
        }
        int colon = value.lastIndexOf(':');
        if (colon >= 0) {
            value = value.substring(0, colon);
        }
        return value.isEmpty() ? DEFAULT_ADDRESS : value;
    }

    /** @return the port portion of the address field */
    public int port() {
        String value = address.toString().trim();
        int colon = value.lastIndexOf(':');
        if (colon < 0) {
            return LanProtocol.DEFAULT_PORT;
        }
        int port = Integer.parseInt(value.substring(colon + 1).trim());
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535.");
        }
        return port;
    }

    private static boolean isAllowed(char character) {
        return character == '.' || character == ':' || character == '-' || character == '_'
                || (character >= '0' && character <= '9')
                || (character >= 'A' && character <= 'Z')
                || (character >= 'a' && character <= 'z');
    }

    public static float panelX(int windowWidth) {
        return (windowWidth - PANEL_WIDTH) / 2.0f;
    }

    public static float panelY(int windowHeight) {
        return (windowHeight - PANEL_HEIGHT) / 2.0f;
    }

    public static float fieldX(int windowWidth) {
        return panelX(windowWidth) + INSET;
    }

    public static float fieldY(int windowHeight) {
        return panelY(windowHeight) + ADDRESS_FIELD_Y;
    }

    public static float joinX(int windowWidth) {
        return fieldX(windowWidth);
    }

    public static float backX(int windowWidth) {
        return joinX(windowWidth) + OPTION_WIDTH + OPTION_GAP;
    }

    public static float actionY(int windowHeight) {
        return panelY(windowHeight) + ACTION_Y;
    }

    public static boolean contains(float mouseX, float mouseY,
                                   float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width
                && mouseY >= y && mouseY < y + height;
    }
}
