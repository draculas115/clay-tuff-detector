package com.claytuff.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.player.BreakDelay;
import meteordevelopment.meteorclient.systems.modules.player.SpeedMine;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

import java.util.List;

public class BlockBreakControl extends Module {
    public enum ActionMode {
        Disable,
        Enable
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgBreakDelay = settings.createGroup("BreakDelay");
    private final SettingGroup sgSpeedMine = settings.createGroup("SpeedMine");

    // --- General ---
    private final Setting<List<Block>> blocks = sgGeneral.add(new BlockListSetting.Builder()
        .name("blocks")
        .description("Cac block se kich hoat bat/tat module khi ban nhin vao.")
        .defaultValue(Blocks.CLAY, Blocks.TUFF)
        .build()
    );

    private final Setting<Boolean> restoreOnLookAway = sgGeneral.add(new BoolSetting.Builder()
        .name("restore-on-look-away")
        .description("Tu dong khoi phuc trang thai ban dau khi roi tam ngam khoi block.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> graceTicks = sgGeneral.add(new IntSetting.Builder()
        .name("grace-ticks")
        .description("So tick cho truoc khi khoi phuc (20 ticks = 1 giay) de tranh nhap nhay.")
        .defaultValue(4)
        .min(0)
        .sliderMax(40)
        .build()
    );

    private final Setting<Boolean> showOverlay = sgGeneral.add(new BoolSetting.Builder()
        .name("show-overlay")
        .description("Hien thong bao nho tren thanh action bar khi thay doi trang thai.")
        .defaultValue(true)
        .build()
    );

    // --- BreakDelay ---
    private final Setting<Boolean> controlBreakDelay = sgBreakDelay.add(new BoolSetting.Builder()
        .name("control-break-delay")
        .description("Cho phep tu dong dieu khien module BreakDelay.")
        .defaultValue(true)
        .build()
    );

    private final Setting<ActionMode> breakDelayAction = sgBreakDelay.add(new EnumSetting.Builder<ActionMode>()
        .name("break-delay-action")
        .description("Hanh dong voi BreakDelay khi nhin vao block da chon.")
        .defaultValue(ActionMode.Disable)
        .visible(controlBreakDelay::get)
        .build()
    );

    // --- SpeedMine ---
    private final Setting<Boolean> controlSpeedMine = sgSpeedMine.add(new BoolSetting.Builder()
        .name("control-speed-mine")
        .description("Cho phep tu dong dieu khien module SpeedMine.")
        .defaultValue(true)
        .build()
    );

    private final Setting<ActionMode> speedMineAction = sgSpeedMine.add(new EnumSetting.Builder<ActionMode>()
        .name("speed-mine-action")
        .description("Hanh dong voi SpeedMine khi nhin vao block da chon.")
        .defaultValue(ActionMode.Disable)
        .visible(controlSpeedMine::get)
        .build()
    );

    // Trang thai noi bo
    private boolean isTriggered = false;
    private int graceCounter = 0;
    private int hasteClearTicks = 0;

    private boolean changedBreakDelay = false;
    private boolean prevBreakDelayActive = false;

    private boolean changedSpeedMine = false;
    private boolean prevSpeedMineActive = false;

    public BlockBreakControl() {
        super(
            Categories.Player,
            "block-break-control",
            "Tu dong bat/tat BreakDelay va SpeedMine khi nhin vao cac block duoc chon."
        );
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WVerticalList list = theme.verticalList();
        list.add(theme.horizontalSeparator()).expandX();
        list.add(theme.label("Made by draculass115 • v1.2")).centerX();
        return list;
    }

    @Override
    public void onDeactivate() {
        if (isTriggered && restoreOnLookAway.get()) {
            restoreModules();
        }
        resetState();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    private void onTickPre(TickEvent.Pre event) {
        if (shouldKeepHasteCleared()) {
            forceClearHaste();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    private void onTickPost(TickEvent.Post event) {
        if (mc.world == null || mc.player == null) return;

        boolean lookingAtTarget = false;
        Block targetBlock = null;

        if (mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.BLOCK) {
            BlockHitResult blockHit = (BlockHitResult) mc.crosshairTarget;
            Block block = mc.world.getBlockState(blockHit.getBlockPos()).getBlock();
            if (blocks.get().contains(block)) {
                lookingAtTarget = true;
                targetBlock = block;
            }
        }

        if (lookingAtTarget) {
            graceCounter = graceTicks.get();

            if (!isTriggered) {
                isTriggered = true;
                applyModules();

                if (showOverlay.get() && targetBlock != null) {
                    mc.player.sendMessage(
                        Text.literal("§e[BlockBreakControl] §fDang nhin: §b" + targetBlock.getName().getString()),
                        true
                    );
                }
            }
        } else if (isTriggered) {
            if (graceCounter > 0) {
                graceCounter--;
            } else {
                isTriggered = false;

                if (restoreOnLookAway.get()) {
                    restoreModules();
                    if (showOverlay.get()) {
                        mc.player.sendMessage(
                            Text.literal("§a[BlockBreakControl] §fDa khoi phuc trang thai module."),
                            true
                        );
                    }
                } else {
                    changedBreakDelay = false;
                    changedSpeedMine = false;
                }
            }
        }

        // Luon quet don Haste o cuoi moi tick trong suot phien tat SpeedMine (ke ca trong luc cho grace-ticks)
        if (shouldKeepHasteCleared()) {
            forceClearHaste();
            if (hasteClearTicks > 0) {
                hasteClearTicks--;
            }
        }
    }

    private boolean shouldKeepHasteCleared() {
        return hasteClearTicks > 0
            || (isTriggered && controlSpeedMine.get() && speedMineAction.get() == ActionMode.Disable);
    }

    private void applyModules() {
        if (controlBreakDelay.get()) {
            BreakDelay bd = Modules.get().get(BreakDelay.class);
            if (bd != null) {
                boolean desiredState = breakDelayAction.get() == ActionMode.Enable;
                if (bd.isActive() != desiredState) {
                    prevBreakDelayActive = bd.isActive();
                    changedBreakDelay = true;
                    bd.toggle();
                }
            }
        }

        if (controlSpeedMine.get()) {
            SpeedMine sm = Modules.get().get(SpeedMine.class);
            if (sm != null) {
                boolean desiredState = speedMineAction.get() == ActionMode.Enable;
                if (sm.isActive() != desiredState) {
                    prevSpeedMineActive = sm.isActive();
                    changedSpeedMine = true;
                    sm.toggle();
                }
                if (!desiredState) {
                    scheduleHasteClear();
                }
            }
        }
    }

    private void restoreModules() {
        if (changedBreakDelay) {
            BreakDelay bd = Modules.get().get(BreakDelay.class);
            if (bd != null && bd.isActive() != prevBreakDelayActive) {
                bd.toggle();
            }
            changedBreakDelay = false;
        }

        if (changedSpeedMine) {
            SpeedMine sm = Modules.get().get(SpeedMine.class);
            if (sm != null) {
                if (sm.isActive() != prevSpeedMineActive) {
                    sm.toggle();
                }
                if (!prevSpeedMineActive) {
                    scheduleHasteClear();
                }
            }
            changedSpeedMine = false;
        }
    }

    private void scheduleHasteClear() {
        hasteClearTicks = 10;
        forceClearHaste();
        mc.execute(this::forceClearHaste);
    }

    private void forceClearHaste() {
        if (mc.player == null) return;
        SpeedMine sm = Modules.get().get(SpeedMine.class);
        if (sm != null && sm.isActive()) return;

        if (mc.player.hasStatusEffect(StatusEffects.HASTE)) {
            if (sm != null) {
                sm.onDeactivate();
            }
            mc.player.removeStatusEffect(StatusEffects.HASTE);
        }
    }

    private void resetState() {
        isTriggered = false;
        graceCounter = 0;
        hasteClearTicks = 0;
        changedBreakDelay = false;
        changedSpeedMine = false;
    }
}
