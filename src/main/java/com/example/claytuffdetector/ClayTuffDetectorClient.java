package com.example.claytuffdetector;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

public class ClayTuffDetectorClient implements ClientModInitializer {

    private static final double DETECT_DISTANCE = 2.0D;

    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("claytuffdetector", "main"));

    private static KeyBinding customActionKey;
    private static KeyBinding toggleScannerKey;

    private enum TargetBlock {
        OTHER,
        CLAY,
        TUFF
    }

    private TargetBlock lastTarget = TargetBlock.OTHER;
    private boolean scannerEnabled = true;
    private boolean releaseKeyNextTick = false;

    @Override
    public void onInitializeClient() {
        customActionKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.claytuffdetector.trigger",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                CATEGORY
        ));

        toggleScannerKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.claytuffdetector.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(MinecraftClient client) {
        if (releaseKeyNextTick) {
            InputUtil.Key boundKey = KeyBindingHelper.getBoundKeyOf(customActionKey);
            if (!boundKey.equals(InputUtil.UNKNOWN_KEY)) {
                KeyBinding.setKeyPressed(boundKey, false);
            }
            releaseKeyNextTick = false;
        }

        if (client.player == null || client.world == null) {
            lastTarget = TargetBlock.OTHER;
            return;
        }

        while (toggleScannerKey.wasPressed()) {
            scannerEnabled = !scannerEnabled;
            lastTarget = TargetBlock.OTHER;
            client.player.sendMessage(
                    Text.literal(scannerEnabled
                            ? "§a[Clay/Tuff Detector] Đã BẬT quét"
                            : "§c[Clay/Tuff Detector] Đã TẮT quét"),
                    true
            );
        }

        if (!scannerEnabled || client.currentScreen != null) {
            return;
        }

        HitResult hit = client.player.raycast(DETECT_DISTANCE, 1.0F, false);
        TargetBlock currentTarget = TargetBlock.OTHER;

        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = ((BlockHitResult) hit).getBlockPos();
            Block block = client.world.getBlockState(pos).getBlock();

            if (block == Blocks.CLAY) {
                currentTarget = TargetBlock.CLAY;
            } else if (block == Blocks.TUFF) {
                currentTarget = TargetBlock.TUFF;
            }
        }

        if (currentTarget != lastTarget) {
            boolean wasInTargetGroup = isClayOrTuff(lastTarget);
            boolean isNowInTargetGroup = isClayOrTuff(currentTarget);

            // Chỉ nhấn phím khi đi từ ngoài vào {Clay, Tuff} hoặc từ {Clay, Tuff} ra ngoài.
            // Nếu chuyển qua lại giữa Clay <-> Tuff thì giữ nguyên (không nhấn).
            boolean keyTriggered = false;
            if (wasInTargetGroup != isNowInTargetGroup) {
                triggerCustomKeyPress();
                keyTriggered = true;
            }

            switch (currentTarget) {
                case CLAY -> client.player.sendMessage(
                        Text.literal(keyTriggered
                                ? "§b[Phát hiện] CLAY (Đã nhấn nút)"
                                : "§b[Phát hiện] CLAY (Giữ nguyên)"),
                        true
                );
                case TUFF -> client.player.sendMessage(
                        Text.literal(keyTriggered
                                ? "§e[Phát hiện] TUFF (Đã nhấn nút)"
                                : "§e[Phát hiện] TUFF (Giữ nguyên)"),
                        true
                );
                case OTHER -> client.player.sendMessage(
                        Text.literal("§7[Rời mục tiêu] Block khác (Đã nhấn nút)"),
                        true
                );
            }

            lastTarget = currentTarget;
        }
    }

    private boolean isClayOrTuff(TargetBlock target) {
        return target == TargetBlock.CLAY || target == TargetBlock.TUFF;
    }

    private void triggerCustomKeyPress() {
        InputUtil.Key boundKey = KeyBindingHelper.getBoundKeyOf(customActionKey);
        if (boundKey.equals(InputUtil.UNKNOWN_KEY)) {
            return;
        }

        KeyBinding.setKeyPressed(boundKey, true);
        KeyBinding.onKeyPressed(boundKey);
        releaseKeyNextTick = true;
    }
}
