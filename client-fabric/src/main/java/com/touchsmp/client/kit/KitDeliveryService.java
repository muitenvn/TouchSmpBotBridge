package com.touchsmp.client.kit;

import com.touchsmp.client.TouchSmpClientMod;
import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.data.KitCatalog;
import com.touchsmp.client.state.BotState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Queued kit delivery supporting 3 modes:
 *   0 = Server Bridge (/bot kit <id> - zero OP/typing required!)
 *   1 = OP (/give <bot> <item> <count>)
 *   2 = Survival Drop (drops matching items from player's inventory)
 */
public final class KitDeliveryService {
    private static final int TYPE_BOT_CMD = 0;
    private static final int TYPE_SERVER_CMD = 1;
    private static final int TYPE_DROP_ITEM = 2;

    private record QueuedStep(int type, String targetBot, String command, String itemId, int count, int delayTicks) {
    }

    private static final Deque<QueuedStep> QUEUE = new ArrayDeque<>();
    private static int waitTicks = 0;
    private static int doneCount = 0;
    private static int totalCount = 0;

    private KitDeliveryService() {
    }

    public static void cancel() {
        QUEUE.clear();
        waitTicks = 0;
        doneCount = 0;
        totalCount = 0;
        BotState.clearQueueStatus();
    }

    public static void deliverKit(MinecraftClient mc, KitCatalog.KitDef kit) {
        if (mc == null || mc.player == null) return;
        ClientConfig cfg = ClientConfig.get();
        List<String> targets = cfg.activeTargets();
        if (targets.isEmpty()) {
            mc.player.sendMessage(Text.literal("§c[Kit] Chưa chọn Bot mục tiêu!"), false);
            return;
        }

        if (cfg.kitDeliveryMode == ClientConfig.KIT_MODE_BRIDGE) {
            if (!cfg.serverPluginIntegration) {
                mc.player.sendMessage(Text.literal("§e[Kit] Đang tắt §fGắn Plugin SV§e! Bật lại trong Cài đặt → Trang 2 hoặc chuyển sang chế độ OP/Drop."), false);
                return;
            }
            boolean is121OnlyKit = !kit.items().isEmpty() && kit.items().stream().allMatch(KitCatalog.KitItem::is121Only);
            if (is121OnlyKit && !cfg.kitUse121Syntax) {
                mc.player.sendMessage(Text.literal("§e[Kit] §f" + kit.label(cfg.isVietnamese())
                        + " chỉ hỗ trợ khi bật §bBản: 1.21+ (Mace/Wind)§f!"), false);
                return;
            }
            if (cfg.kitAutoStop) {
                TouchSmpClientMod.sendBotCommandToTargets(mc, targets, cfg.cmd("dung"), false);
            }
            for (String bot : targets) {
                mc.player.networkHandler.sendChatCommand("bot kit " + kit.id() + " --bot " + bot);
                // Server BotKitService already auto-sends !macdo for auto-equip kits — avoid duplicate !macdo!
                if (cfg.kitAutoResume) {
                    QUEUE.add(new QueuedStep(TYPE_BOT_CMD, bot, cfg.cmd("tiep"), "", 0, 12));
                }
            }
            if (!QUEUE.isEmpty()) {
                totalCount = Math.max(totalCount, doneCount + QUEUE.size());
                BotState.queueProgressLabel = kit.label(cfg.isVietnamese());
                updateProgress();
            }
            mc.player.sendMessage(Text.literal("§a[Kit Bridge] §fĐã yêu cầu server cấp §e" + kit.label(cfg.isVietnamese())
                    + " §fcho §b" + String.join(", ", targets)), false);
            return;
        }

        // OP /give or Survival Drop
        int totalQueued = 0;
        for (String bot : targets) {
            int botItems = 0;
            if (cfg.kitAutoStop) {
                QUEUE.add(new QueuedStep(TYPE_BOT_CMD, bot, cfg.cmd("dung"), "", 0, 6));
            }
            for (KitCatalog.KitItem item : kit.items()) {
                if (item.is121Only() && !cfg.kitUse121Syntax) continue;
                if (cfg.kitDeliveryMode == ClientConfig.KIT_MODE_OP_GIVE) {
                    String suffix = item.giveSuffix(cfg.kitUse121Syntax);
                    String giveCmd = "give " + bot + " minecraft:" + item.itemId() + suffix + " " + item.count();
                    QUEUE.add(new QueuedStep(TYPE_SERVER_CMD, bot, giveCmd, "", 0, 3));
                    botItems++;
                } else {
                    QUEUE.add(new QueuedStep(TYPE_DROP_ITEM, bot, "", item.itemId(), item.count(), 4));
                    botItems++;
                }
            }
            totalQueued += botItems;
            if (botItems > 0 && cfg.kitAutoEquip && kit.autoEquipDefault()) {
                QUEUE.add(new QueuedStep(TYPE_BOT_CMD, bot, cfg.cmd("macdo"), "", 0, 10));
            }
            if (botItems > 0 && cfg.kitAutoResume) {
                QUEUE.add(new QueuedStep(TYPE_BOT_CMD, bot, cfg.cmd("tiep"), "", 0, 8));
            }
        }
        if (totalQueued == 0) {
            QUEUE.clear();
            mc.player.sendMessage(Text.literal("§e[Kit] §f" + kit.label(cfg.isVietnamese())
                    + " chỉ hỗ trợ khi bật §bBản: 1.21+ (Mace/Wind)§f!"), false);
            return;
        }
        totalCount = Math.max(totalCount, doneCount + QUEUE.size());
        BotState.queueProgressLabel = kit.label(cfg.isVietnamese());
        updateProgress();
    }

    public static void clearBotInventory(MinecraftClient mc) {
        if (mc == null || mc.player == null) return;
        for (String bot : ClientConfig.get().activeTargets()) {
            mc.player.networkHandler.sendChatCommand("clear " + bot);
        }
        mc.player.sendMessage(Text.literal("§c[Kit] Đã gửi /clear cho Bot mục tiêu."), false);
    }

    public static void tick(MinecraftClient mc) {
        if (QUEUE.isEmpty()) return;
        if (mc == null || mc.player == null || mc.interactionManager == null) {
            cancel();
            return;
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        QueuedStep step = QUEUE.pollFirst();
        if (step == null) return;
        if (step.type == TYPE_BOT_CMD) {
            TouchSmpClientMod.sendBotCommandToTargets(mc, List.of(step.targetBot), step.command, false);
        } else if (step.type == TYPE_SERVER_CMD) {
            mc.player.networkHandler.sendChatCommand(step.command);
        } else if (step.type == TYPE_DROP_ITEM) {
            dropItemFromInventory(mc, step.itemId, step.count);
        }
        doneCount++;
        waitTicks = Math.max(2, step.delayTicks);
        if (QUEUE.isEmpty()) {
            cancel();
        } else {
            updateProgress();
        }
    }

    private static void dropItemFromInventory(MinecraftClient mc, String itemId, int maxCount) {
        int remaining = maxCount;
        for (int i = 0; i < mc.player.getInventory().main.size() && remaining > 0; i++) {
            ItemStack st = mc.player.getInventory().main.get(i);
            if (st.isEmpty()) continue;
            String id = Registries.ITEM.getId(st.getItem()).getPath();
            if (id.equalsIgnoreCase(itemId)) {
                int slot = (i < 9) ? (36 + i) : i;
                mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slot, 1, SlotActionType.THROW, mc.player);
                remaining -= st.getCount();
            }
        }
    }

    private static void updateProgress() {
        BotState.queueDone = doneCount;
        BotState.queueTotal = totalCount;
    }
}
