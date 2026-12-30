// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Stores the local chat history and the message currently being composed. */
public final class Chat {
    public static final int MAX_INPUT_LENGTH = 80;
    public static final int MAX_MESSAGES = 8;
    /** How long messages remain visible after the chat is closed. */
    public static final long MESSAGE_VISIBLE_NANOS = 8_000_000_000L;

    /** A single chat line with the time it was posted. */
    public record Message(String text, long createdNanos) { }

    private final Deque<Message> messages = new ArrayDeque<>();
    private final StringBuilder input = new StringBuilder();

    public void append(String text) {
        for (int index = 0; index < text.length() && input.length() < MAX_INPUT_LENGTH; index++) {
            char character = text.charAt(index);
            if (!Character.isISOControl(character)) {
                input.append(character);
            }
        }
    }

    public void backspace() {
        if (input.length() > 0) {
            input.deleteCharAt(input.length() - 1);
        }
    }

    public String input() { return input.toString(); }

    public void clearInput() { input.setLength(0); }

    public String takeInput() {
        String message = input.toString();
        clearInput();
        return message;
    }

    public void addMessage(String username, String message) {
        if (message.trim().isEmpty()) return;
        while (messages.size() >= MAX_MESSAGES) messages.removeFirst();
        messages.addLast(new Message(username + ": " + message, System.nanoTime()));
    }

    public Deque<Message> messages() { return messages; }

    /** Returns messages that should be visible. When chat is closed, only recent ones show. */
    public List<Message> visibleMessages(boolean chatOpen) {
        List<Message> visible = new ArrayList<>();
        long now = System.nanoTime();
        for (Message message : messages) {
            if (chatOpen || now - message.createdNanos() <= MESSAGE_VISIBLE_NANOS) {
                visible.add(message);
            }
        }
        return visible;
    }
}
