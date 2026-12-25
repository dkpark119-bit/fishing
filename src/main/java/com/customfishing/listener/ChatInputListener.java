package com.customfishing.listener;

import com.customfishing.CustomFishingPlugin;
import com.customfishing.gui.FishConfigGui;
import com.customfishing.gui.RodConfigGui;
import com.customfishing.manager.ChatInputManager;
import com.customfishing.model.FishData;
import com.customfishing.model.RodData;
import com.customfishing.util.ColorUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public class ChatInputListener implements Listener {
    private final CustomFishingPlugin plugin;

    public ChatInputListener(CustomFishingPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!plugin.getChatInputManager().isWaiting(p.getUniqueId())) return;

        e.setCancelled(true);
        String msg = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        ChatInputManager.PendingInput req = plugin.getChatInputManager().poll(p.getUniqueId());
        if (req == null) return;

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (msg.equalsIgnoreCase("취소") || msg.equalsIgnoreCase("cancel")) {
                p.sendMessage(ColorUtil.text("&7[설정] 입력이 취소되었습니다."));
                reopenGui(p, req);
                return;
            }

            double val;
            try {
                val = Double.parseDouble(msg);
                if (Double.isNaN(val) || Double.isInfinite(val) || val < 0) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException ex) {
                p.sendMessage(ColorUtil.text("&c[설정] 0 이상의 올바른 숫자만 입력하세요. 설정이 취소되었습니다."));
                reopenGui(p, req);
                return;
            }

            applyValue(p, req, val);
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
            reopenGui(p, req);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.getChatInputManager().cancel(e.getPlayer().getUniqueId());
    }

    private void applyValue(Player p, ChatInputManager.PendingInput req, double val) {
        switch (req.type()) {
            case FISH_MIN_LENGTH -> {
                FishData f = plugin.getFishManager().getFish(req.targetId());
                if (f == null) return;
                f.setMinLength(val);
                if (f.getMaxLength() < f.getMinLength()) f.setMaxLength(f.getMinLength());
                plugin.getFishManager().save();
                p.sendMessage(ColorUtil.text("&a[물고기] &f최소 길이가 &e" + String.format("%.1fcm", f.getMinLength()) + "&f(으)로 설정되었습니다."));
            }
            case FISH_MAX_LENGTH -> {
                FishData f = plugin.getFishManager().getFish(req.targetId());
                if (f == null) return;
                f.setMaxLength(val);
                plugin.getFishManager().save();
                p.sendMessage(ColorUtil.text("&a[물고기] &f최대 길이가 &e" + String.format("%.1fcm", f.getMaxLength()) + "&f(으)로 설정되었습니다."));
            }
            case FISH_MIN_PRICE -> {
                FishData f = plugin.getFishManager().getFish(req.targetId());
                if (f == null) return;
                f.setMinPrice(val);
                if (f.getMaxPrice() < f.getMinPrice()) f.setMaxPrice(f.getMinPrice());
                plugin.getFishManager().save();
                p.sendMessage(ColorUtil.text("&a[물고기] &f최소 길이 기본 가격이 &e" + String.format("%,.0f원", f.getMinPrice()) + "&f(으)로 설정되었습니다."));
            }
            case FISH_MAX_PRICE -> {
                FishData f = plugin.getFishManager().getFish(req.targetId());
                if (f == null) return;
                f.setMaxPrice(val);
                plugin.getFishManager().save();
                p.sendMessage(ColorUtil.text("&a[물고기] &f최대 길이 가격이 &e" + String.format("%,.0f원", f.getMaxPrice()) + "&f(으)로 설정되었습니다."));
            }
            case ROD_SPEED -> {
                RodData r = plugin.getRodManager().getRod(req.targetId());
                if (r == null) return;
                r.setBaseSpeedBonus(val);
                plugin.getRodManager().save();
                p.sendMessage(ColorUtil.text("&a[낚시대] &f기본 잡는 시간 감소가 &e" + String.format("%.1f%%", r.getBaseSpeedBonus()) + "&f(으)로 설정되었습니다."));
            }
            case ROD_LUCK -> {
                RodData r = plugin.getRodManager().getRod(req.targetId());
                if (r == null) return;
                r.setBaseLuckBonus(val);
                plugin.getRodManager().save();
                p.sendMessage(ColorUtil.text("&a[낚시대] &f기본 행운이 &e+" + String.format("%.1f%%", r.getBaseLuckBonus()) + "&f(으)로 설정되었습니다."));
            }
            case ROD_DOUBLE -> {
                RodData r = plugin.getRodManager().getRod(req.targetId());
                if (r == null) return;
                r.setBaseDoubleChance(val);
                plugin.getRodManager().save();
                p.sendMessage(ColorUtil.text("&a[낚시대] &f기본 물고기 2배 확률이 &e" + String.format("%.1f%%", r.getBaseDoubleChance()) + "&f(으)로 설정되었습니다."));
            }
            case ROD_GRADE_CHANCE -> {
                RodData r = plugin.getRodManager().getRod(req.targetId());
                if (r == null || req.grade() == null) return;
                double rounded = Math.round(val * 10.0) / 10.0;
                r.getGradeChances().put(req.grade(), rounded);
                plugin.getRodManager().save();
                p.sendMessage(ColorUtil.text("&a[낚시대] " + req.grade().getColoredName() + " &f출현 확률이 &e" + String.format("%.1f%%", rounded) + "&f(으)로 설정되었습니다."));
            }
        }
    }

    private void reopenGui(Player p, ChatInputManager.PendingInput req) {
        switch (req.type()) {
            case FISH_MIN_LENGTH, FISH_MAX_LENGTH, FISH_MIN_PRICE, FISH_MAX_PRICE -> {
                FishData f = plugin.getFishManager().getFish(req.targetId());
                if (f != null) FishConfigGui.open(plugin, p, f);
            }
            case ROD_SPEED, ROD_LUCK, ROD_DOUBLE -> {
                RodData r = plugin.getRodManager().getRod(req.targetId());
                if (r != null) RodConfigGui.open(plugin, p, r);
            }
            case ROD_GRADE_CHANCE -> {
                RodData r = plugin.getRodManager().getRod(req.targetId());
                if (r != null) RodConfigGui.openGradeChances(plugin, p, r);
            }
        }
    }
}
