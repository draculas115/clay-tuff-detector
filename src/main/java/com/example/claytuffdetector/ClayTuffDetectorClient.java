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
import org.lwjgl.glfw.GLFWKeyCallback;

public class ClayTuffDetectorClient implements ClientModInitializer {

    private static final double DETECT_DISTANCE = 2.0;
    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("claytuffdetector", "main"));

    private static KeyBinding customActionKey;
    private static KeyBinding toggleScannerKey;

    private enum TargetBlock {
        CLAY,
        TUFF,
        OTHER
    }

    private enum MeteorResult {
        CHANGED,
        ALREADY_MATCHED,
        NOT_FOUND
    }

    private TargetBlock lastTarget = TargetBlock.OTHER;
    private boolean scannerEnabled = true;
    private boolean disabledBreakDelayByMod = false;

    @Override
    public void onInitializeClient() {
        customActionKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.claytuffdetector.trigger",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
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
        if (client.player == null || client.world == null) {
            return;
        }

        while (toggleScannerKey.wasPressed()) {
            scannerEnabled = !scannerEnabled;
            if (!scannerEnabled) {
                if (disabledBreakDelayByMod) {
                    setMeteorBreakDelay(true);
                    disabledBreakDelayByMod = false;
                }
                lastTarget = TargetBlock.OTHER;
            }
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

        TargetBlock currentTarget = TargetBlock.OTHER;
        HitResult hitResult = client.player.raycast(DETECT_DISTANCE, 0.0F, false);

        if (hitResult.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = ((BlockHitResult) hitResult).getBlockPos();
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

            if (!wasInTargetGroup && isNowInTargetGroup) {
                // Vừa nhìn vào Clay hoặc Tuff -> tắt Break Delay của Meteor
                MeteorResult result = setMeteorBreakDelay(false);
                String blockLabel = (currentTarget == TargetBlock.CLAY) ? "§b[Phát hiện] CLAY" : "§e[Phát hiện] TUFF";

                if (result == MeteorResult.CHANGED) {
                    disabledBreakDelayByMod = true;
                    client.player.sendMessage(Text.literal(blockLabel + " (Đã TẮT BreakDelay)"), true);
                } else if (result == MeteorResult.ALREADY_MATCHED) {
                    client.player.sendMessage(Text.literal(blockLabel + " (BreakDelay đang TẮT)"), true);
                } else {
                    triggerRealKeyPress(client);
                    client.player.sendMessage(Text.literal(blockLabel + " (Đã gửi phím GLFW)"), true);
                }
            } else if (wasInTargetGroup && !isNowInTargetGroup) {
                // Rời khỏi Clay/Tuff sang block khác -> bật lại Break Delay nếu trước đó mod đã tắt
                if (disabledBreakDelayByMod) {
                    setMeteorBreakDelay(true);
                    disabledBreakDelayByMod = false;
                    client.player.sendMessage(Text.literal("§7[Rời mục tiêu] Đã BẬT lại BreakDelay"), true);
                } else if (!hasMeteorBreakDelay()) {
                    triggerRealKeyPress(client);
                    client.player.sendMessage(Text.literal("§7[Rời mục tiêu] Block khác (Đã gửi phím GLFW)"), true);
                }
            } else if (isNowInTargetGroup) {
                // Chuyển trực tiếp giữa Clay và Tuff -> giữ nguyên trạng thái
                String blockLabel = (currentTarget == TargetBlock.CLAY) ? "§b[Phát hiện] CLAY" : "§e[Phát hiện] TUFF";
                client.player.sendMessage(Text.literal(blockLabel + " (Giữ nguyên)"), true);
            }

            lastTarget = currentTarget;
        }
    }

    private boolean isClayOrTuff(TargetBlock target) {
        return target == TargetBlock.CLAY || target == TargetBlock.TUFF;
    }

    private boolean hasMeteorBreakDelay() {
        return findMeteorBreakDelayModule() != null;
    }

    private Object findMeteorBreakDelayModule() {
        try {
            Class<?> modulesClass = Class.forName("meteordevelopment.meteorclient.systems.modules.Modules");
            Object modules = modulesClass.getMethod("get").invoke(null);
            if (modules == null) {
                return null;
            }
            Iterable<?> allModules = (Iterable<?>) modulesClass.getMethod("getAll").invoke(modules);
            for (Object module : allModules) {
                String name = (String) module.getClass().getField("name").get(module);
                if (name != null) {
                    String normalized = name.replace("-", "").replace("_", "").replace(" ", "").toLowerCase();
                    if (normalized.equals("breakdelay")) {
                        return module;
                    }
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    private MeteorResult setMeteorBreakDelay(boolean shouldBeActive) {
        Object module = findMeteorBreakDelayModule();
        if (module == null) {
            return MeteorResult.NOT_FOUND;
        }
        try {
            boolean active = (boolean) module.getClass().getMethod("isActive").invoke(module);
            if (active != shouldBeActive) {
                module.getClass().getMethod("toggle").invoke(module);
                return MeteorResult.CHANGED;
            }
            return MeteorResult.ALREADY_MATCHED;
        } catch (Throwable ignored) {
            return MeteorResult.NOT_FOUND;
        }
    }

    private void triggerRealKeyPress(MinecraftClient client) {
        InputUtil.Key boundKey = KeyBindingHelper.getBoundKeyOf(customActionKey);
        if (boundKey.equals(InputUtil.UNKNOWN_KEY) || boundKey.getCategory() != InputUtil.Type.KEYSYM) {
            return;
        }
        long windowHandle = client.getWindow().getHandle();
        int keyCode = boundKey.getCode();
        int scancode = GLFW.glfwGetKeyScancode(keyCode);

        GLFWKeyCallback prevCallback = GLFW.glfwSetKeyCallback(windowHandle, null);
        if (prevCallback != null) {
            GLFW.glfwSetKeyCallback(windowHandle, prevCallback);
            prevCallback.invoke(windowHandle, keyCode, scancode, GLFW.GLFW_PRESS, 0);
            prevCallback.invoke(windowHandle, keyCode, scancode, GLFW.GLFW_RELEASE, 0);
        }
    }
}
