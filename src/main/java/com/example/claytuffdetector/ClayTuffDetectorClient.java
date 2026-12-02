package com.example.claytuffdetector;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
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

    // Thời gian giữ TẮT BreakDelay khi không chọn block nào (block vừa vỡ / khoảng trống) - 20 tick = 1 giây
    private static final int EMPTY_LEAVE_TICKS = 25;
    // Thời gian chờ khi Block Selection chuyển sang một block rắn khác (Đá, Deepslate...)
    private static final int OTHER_BLOCK_LEAVE_TICKS = 6;

    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("claytuffdetector", "main"));

    private static KeyBinding customActionKey;
    private static KeyBinding toggleScannerKey;

    private enum TargetBlock {
        CLAY,
        TUFF,
        OTHER_BLOCK,
        NONE
    }

    private enum MeteorResult {
        CHANGED,
        ALREADY_MATCHED,
        NOT_FOUND
    }

    private TargetBlock lastTarget = TargetBlock.NONE;
    private boolean scannerEnabled = true;
    private boolean inTargetSession = false;
    private boolean disabledBreakDelayByMod = false;
    private int emptyTicks = 0;
    private int otherBlockTicks = 0;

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
            resetSessionState();
            disabledBreakDelayByMod = false;
            return;
        }

        while (toggleScannerKey.wasPressed()) {
            scannerEnabled = !scannerEnabled;
            if (!scannerEnabled) {
                if (disabledBreakDelayByMod) {
                    setMeteorBreakDelay(true);
                    disabledBreakDelayByMod = false;
                }
                resetSessionState();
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

        TargetBlock currentTarget = getMeteorBlockSelectionTarget(client);
        boolean isNowTarget = isClayOrTuff(currentTarget);

        if (!inTargetSession) {
            if (isNowTarget) {
                inTargetSession = true;
                emptyTicks = 0;
                otherBlockTicks = 0;
                lastTarget = currentTarget;

                MeteorResult result = setMeteorBreakDelay(false);
                String blockLabel = (currentTarget == TargetBlock.CLAY)
                        ? "§b[Block Selection] CLAY"
                        : "§e[Block Selection] TUFF";

                if (result == MeteorResult.CHANGED) {
                    disabledBreakDelayByMod = true;
                    client.player.sendMessage(Text.literal(blockLabel + " (Đã TẮT BreakDelay)"), true);
                } else if (result == MeteorResult.ALREADY_MATCHED) {
                    disabledBreakDelayByMod = false;
                    client.player.sendMessage(Text.literal(blockLabel + " (BreakDelay đang TẮT)"), true);
                } else {
                    triggerRealKeyPress(client);
                    client.player.sendMessage(Text.literal(blockLabel + " (Đã gửi phím GLFW)"), true);
                }
            }
        } else {
            if (isNowTarget) {
                // Khung Block Selection vẫn đang nằm trên Clay hoặc Tuff -> reset toàn bộ bộ đếm
                emptyTicks = 0;
                otherBlockTicks = 0;
                if (currentTarget != lastTarget) {
                    String blockLabel = (currentTarget == TargetBlock.CLAY)
                            ? "§b[Block Selection] CLAY"
                            : "§e[Block Selection] TUFF";
                    client.player.sendMessage(Text.literal(blockLabel + " (Giữ nguyên)"), true);
                    lastTarget = currentTarget;
                }
            } else if (currentTarget == TargetBlock.NONE) {
                // Block vừa vỡ xong thành AIR hoặc chưa chạm tới block tiếp theo -> giữ TẮT thêm một khoảng dài hơn
                emptyTicks++;
                if (emptyTicks >= EMPTY_LEAVE_TICKS) {
                    exitTargetSession(client);
                }
            } else {
                // Khung Block Selection đã nhảy sang một block rắn khác (không phải Clay/Tuff)
                otherBlockTicks++;
                if (otherBlockTicks >= OTHER_BLOCK_LEAVE_TICKS) {
                    exitTargetSession(client);
                }
            }
        }
    }

    private void exitTargetSession(MinecraftClient client) {
        resetSessionState();

        if (disabledBreakDelayByMod) {
            setMeteorBreakDelay(true);
            disabledBreakDelayByMod = false;
            client.player.sendMessage(Text.literal("§7[Rời mục tiêu] Đã BẬT lại BreakDelay"), true);
        } else if (!hasMeteorBreakDelay()) {
            triggerRealKeyPress(client);
            client.player.sendMessage(Text.literal("§7[Rời mục tiêu] Block khác (Đã gửi phím GLFW)"), true);
        }
    }

    private void resetSessionState() {
        inTargetSession = false;
        emptyTicks = 0;
        otherBlockTicks = 0;
        lastTarget = TargetBlock.NONE;
    }

    /**
     * Đọc đúng block mà module Block Selection của Meteor đang vẽ khung (mc.crosshairTarget + OutlineShape hợp lệ).
     */
    private TargetBlock getMeteorBlockSelectionTarget(MinecraftClient client) {
        HitResult hitResult = client.crosshairTarget;
        if (!(hitResult instanceof BlockHitResult blockHit) || hitResult.getType() != HitResult.Type.BLOCK) {
            return TargetBlock.NONE;
        }

        BlockPos pos = blockHit.getBlockPos();
        BlockState state = client.world.getBlockState(pos);
        if (state.isAir() || state.getOutlineShape(client.world, pos).isEmpty()) {
            return TargetBlock.NONE;
        }

        Block block = state.getBlock();
        if (block == Blocks.CLAY) {
            return TargetBlock.CLAY;
        } else if (block == Blocks.TUFF) {
            return TargetBlock.TUFF;
        }
        return TargetBlock.OTHER_BLOCK;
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
