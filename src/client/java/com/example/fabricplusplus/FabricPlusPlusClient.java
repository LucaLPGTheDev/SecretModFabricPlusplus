package com.example.fabricplusplus;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public final class FabricPlusPlusClient implements ClientModInitializer {
    private static KeyBinding triggerKey;

    private BlockPos railPos;
    private int cartSlot;
    private int bowSlot;
    private int delayTicks;
    private boolean placingCart;

    @Override
    public void onInitializeClient() {
        triggerKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fabric_plusplus.trigger",
                GLFW.GLFW_KEY_0,
                KeyBinding.Category.create(Identifier.of("fabric_plusplus", "main"))
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            tickPendingAction(client);
            while (triggerKey.wasPressed()) {
                run(client);
            }
        });
    }

    private void run(MinecraftClient client) {
        if (railPos != null || client.player == null || client.interactionManager == null) return;
        if (!(client.crosshairTarget instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) return;

        int railSlot = findSlot(client, Items.POWERED_RAIL);
        int foundCartSlot = findSlot(client, Items.TNT_MINECART);
        int foundBowSlot = findSlot(client, Items.BOW);
        if (railSlot < 0 || foundCartSlot < 0 || foundBowSlot < 0) return;

        BlockPos targetRailPos = hit.getBlockPos().offset(hit.getSide());
        client.player.getInventory().setSelectedSlot(railSlot);
        client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, hit);

        railPos = targetRailPos;
        cartSlot = foundCartSlot;
        bowSlot = foundBowSlot;
        delayTicks = 1;
        placingCart = true;
    }

    private void tickPendingAction(MinecraftClient client) {
        if (railPos == null) return;
        if (client.player == null || client.interactionManager == null) {
            clearPendingAction();
            return;
        }
        if (--delayTicks > 0) return;

        if (placingCart) {
            client.player.getInventory().setSelectedSlot(cartSlot);
            BlockHitResult onRail = new BlockHitResult(
                    Vec3d.ofCenter(railPos), Direction.UP, railPos, false);
            client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, onRail);
            placingCart = false;
            delayTicks = 1;
        } else {
            client.player.getInventory().setSelectedSlot(bowSlot);
            clearPendingAction();
        }
    }

    private void clearPendingAction() {
        railPos = null;
        delayTicks = 0;
        placingCart = false;
    }

    private int findSlot(MinecraftClient client, Item item) {
        for (int slot = 0; slot < 9; slot++) {
            if (client.player.getInventory().getStack(slot).isOf(item)) return slot;
        }
        return -1;
    }
}
