// SPDX-License-Identifier: GPL-3.0-only
package dev.kopibox.pocket.client;

import dev.kopibox.pocket.ui.Hotbar;
import dev.kopibox.pocket.ui.Inventory;
import dev.kopibox.pocket.world.BlockType;
import dev.kopibox.pocket.world.Player;
import dev.kopibox.pocket.world.PlayerData;
import dev.kopibox.pocket.world.PlayerDataStore;

import com.badlogic.gdx.files.FileHandle;
import java.util.ArrayList;
import java.util.List;

/** Adapts the client's player objects to the shared per-player save format. */
public final class PlayerSave {

    private PlayerSave() {
    }

    public static PlayerData load(FileHandle worldDirectory, String name, PlayerData fallback) {
        return PlayerDataStore.load(worldDirectory, name, fallback);
    }

    public static void save(FileHandle worldDirectory, PlayerData data) {
        PlayerDataStore.save(worldDirectory, data);
    }

    /** Captures the current client state for saving or sending to the host. */
    public static PlayerData capture(Player player, Hotbar hotbar, Inventory inventory) {
        List<PlayerData.Slot> hotbarSlots = new ArrayList<>(hotbar.size());
        for (int index = 0; index < hotbar.size(); index++) {
            BlockType item = hotbar.count(index) > 0 ? hotbar.item(index) : null;
            hotbarSlots.add(new PlayerData.Slot(item, hotbar.count(index)));
        }
        List<PlayerData.Slot> inventorySlots = new ArrayList<>(inventory.size());
        for (int index = 0; index < inventory.size(); index++) {
            inventorySlots.add(new PlayerData.Slot(inventory.item(index), inventory.count(index)));
        }
        return new PlayerData(player.name(), player.x(), player.y(), player.health(),
                player.gameMode(), hotbarSlots, inventorySlots);
    }

    /** Applies saved data to the client's live player objects. */
    public static void apply(PlayerData data, Player player, Hotbar hotbar, Inventory inventory) {
        if (data == null) {
            return;
        }
        player.setPosition(data.x(), data.y());
        player.setHealth(data.health());
        player.setGameMode(data.gameMode());

        for (int index = 0; index < Math.min(data.hotbar().size(), hotbar.size()); index++) {
            PlayerData.Slot slot = data.hotbar().get(index);
            BlockType item = slot.count() > 0 ? slot.blockType() : null;
            hotbar.setItem(index, item, slot.count());
        }
        inventory.clear();
        for (int index = 0; index < Math.min(data.inventory().size(), inventory.size()); index++) {
            PlayerData.Slot slot = data.inventory().get(index);
            BlockType item = slot.count() > 0 ? slot.blockType() : null;
            inventory.set(index, item, slot.count());
        }
    }
}
