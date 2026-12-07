package ru.itemswap;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * Item Swap: on the key you choose in Options > Controls, swaps the item in your left hand
 * (e.g. a sphere) with a totem of undying. Press again to swap back.
 *
 * If the totem is in your hotbar, the swap uses the same action as the vanilla
 * "swap item in hands" key (F) - select the totem slot, swap hands, select your slot again -
 * so it also works while walking.
 * If the totem is only in the main inventory, it falls back to an inventory click, which many
 * servers block while you are moving.
 *
 * The key is unbound by default.
 */
public class ItemSwapClient implements ClientModInitializer {
    public static final String MOD_ID = "itemswap";

    private static KeyMapping swapKey;

    /** Hotbar slot (0-8) used for the last hotbar swap, or -1. */
    private static int lastHotbarSlot = -1;
    /** Menu slot used for the last inventory-click swap, or -1. */
    private static int lastMenuSlot = -1;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        swapKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.itemswap.swap",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (swapKey.consumeClick()) {
                swap(client);
            }
        });
    }

    private static void swap(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.gameMode == null) {
            return;
        }

        boolean holdingTotem = player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);

        // ---- swapping back
        if (holdingTotem) {
            if (lastHotbarSlot != -1) {
                hotbarSwap(player, lastHotbarSlot);
                lastHotbarSlot = -1;
                return;
            }
            if (lastMenuSlot != -1) {
                inventorySwap(client, player, lastMenuSlot);
                lastMenuSlot = -1;
                return;
            }
            player.displayClientMessage(Component.translatable("message.itemswap.no_totem"), true);
            return;
        }

        // ---- swapping a totem in
        Inventory inv = player.getInventory();

        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) {
                hotbarSwap(player, i);
                lastHotbarSlot = i;
                lastMenuSlot = -1;
                return;
            }
        }
        for (int i = 9; i < 36; i++) {
            if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) {
                inventorySwap(client, player, i);
                lastMenuSlot = i;
                lastHotbarSlot = -1;
                return;
            }
        }

        player.displayClientMessage(Component.translatable("message.itemswap.no_totem"), true);
    }

    /** Same sequence as pressing the vanilla swap-hands key with that hotbar slot selected. */
    private static void hotbarSwap(LocalPlayer player, int hotbarSlot) {
        int current = player.getInventory().getSelectedSlot();
        if (hotbarSlot != current) {
            player.connection.send(new ServerboundSetCarriedItemPacket(hotbarSlot));
        }
        player.connection.send(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                BlockPos.ZERO,
                Direction.DOWN));
        if (hotbarSlot != current) {
            player.connection.send(new ServerboundSetCarriedItemPacket(current));
        }
    }

    /** Fallback: swap an inventory slot (9-35) with the offhand through the inventory menu. */
    private static void inventorySwap(Minecraft client, LocalPlayer player, int invIndex) {
        if (player.containerMenu != player.inventoryMenu) {
            return; // another container is open
        }
        // button 40 = swap the clicked slot with the offhand
        client.gameMode.handleInventoryMouseClick(
                player.inventoryMenu.containerId, invIndex, 40, ClickType.SWAP, player);
    }
}
