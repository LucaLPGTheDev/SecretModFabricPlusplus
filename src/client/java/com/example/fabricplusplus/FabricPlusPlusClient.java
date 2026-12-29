package com.example.fabricplusplus;

import java.util.HashSet;
import java.util.Set;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public final class FabricPlusPlusClient implements ClientModInitializer {
    private static KeyBinding toggleKey;

    private final Set<Integer> handledArrowIds = new HashSet<>();
    private boolean enabled;
    private BlockPos pendingRailPos;
    private int cartSlot;
    private int previousSlot;
    private int delayTicks;
    private boolean placingCart;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fabric_plusplus.toggle",
                GLFW.GLFW_KEY_0,
                KeyBinding.Category.create(Identifier.of("fabric_plusplus", "main"))
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                toggle(client);
            }

            if (!enabled) return;
            tickPendingAction(client);
            if (pendingRailPos == null) {
                detectLandedArrows(client);
            }
        });
    }

    private void toggle(MinecraftClient client) {
        enabled = !enabled;

        if (!enabled) {
            if (client.player != null && pendingRailPos != null) {
                client.player.getInventory().setSelectedSlot(previousSlot);
            }
            clearPendingAction();
            return;
        }

        // Ignore arrows that were already sitting in the world when the feature was enabled.
        if (client.world != null && client.player != null) {
            handledArrowIds.clear();
            for (ArrowEntity arrow : client.world.getEntitiesByClass(
                    ArrowEntity.class,
                    client.player.getBoundingBox().expand(128.0),
                    arrow -> true
            )) {
                handledArrowIds.add(arrow.getId());
            }
        }
    }

    private void detectLandedArrows(MinecraftClient client) {
        if (client.player == null || client.world == null || client.interactionManager == null) return;

        for (ArrowEntity arrow : client.world.getEntitiesByClass(
                ArrowEntity.class,
                client.player.getBoundingBox().expand(128.0),
                arrow -> arrow.getOwner() == client.player
        )) {
            if (handledArrowIds.contains(arrow.getId())) continue;

            // A stationary arrow has finished travelling and may have hit a block.
            if (arrow.getVelocity().lengthSquared() > 1.0E-6) continue;

            BlockPos targetRailPos = arrow.getBlockPos();
            if (!client.world.getBlockState(targetRailPos).isReplaceable()) continue;

            int railSlot = findSlot(client, Items.POWERED_RAIL);
            int foundCartSlot = findSlot(client, Items.TNT_MINECART);
            if (railSlot < 0 || foundCartSlot < 0) return;

            handledArrowIds.add(arrow.getId());
            beginPlacement(client, targetRailPos, railSlot, foundCartSlot);
            return;
        }
    }

    private void beginPlacement(MinecraftClient client, BlockPos targetRailPos,
                                int railSlot, int foundCartSlot) {
        BlockPos supportPos = targetRailPos.down();
        previousSlot = client.player.getInventory().getSelectedSlot();
        cartSlot = foundCartSlot;

        client.player.getInventory().setSelectedSlot(railSlot);
        BlockHitResult supportHit = new BlockHitResult(
                Vec3d.ofCenter(supportPos).add(0.0, 0.5, 0.0),
                Direction.UP,
                supportPos,
                false
        );
        client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, supportHit);

        pendingRailPos = targetRailPos;
        delayTicks = 1;
        placingCart = true;
    }

    private void tickPendingAction(MinecraftClient client) {
        if (pendingRailPos == null) return;
        if (client.player == null || client.interactionManager == null) {
            clearPendingAction();
            return;
        }
        if (--delayTicks > 0) return;

        if (placingCart) {
            client.player.getInventory().setSelectedSlot(cartSlot);
            BlockHitResult onRail = new BlockHitResult(
                    Vec3d.ofCenter(pendingRailPos), Direction.UP, pendingRailPos, false);
            client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, onRail);
            placingCart = false;
            delayTicks = 1;
        } else {
            client.player.getInventory().setSelectedSlot(previousSlot);
            clearPendingAction();
        }
    }

    private void clearPendingAction() {
        pendingRailPos = null;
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