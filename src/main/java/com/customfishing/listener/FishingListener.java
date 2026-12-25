package com.customfishing.listener;

import com.customfishing.CustomFishingPlugin;
import com.customfishing.model.*;
import com.customfishing.util.ColorUtil;
import com.customfishing.util.PdcKeys;
import org.bukkit.Sound;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

public class FishingListener implements Listener {
    private final CustomFishingPlugin plugin;
    private final Random random = new Random();

    public FishingListener(CustomFishingPlugin plugin) {
        this.plugin = plugin;
    }

    // [수정 1] 낚은 커스텀 물고기 섭취 방지
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onConsumeFish(PlayerItemConsumeEvent e) {
        if (plugin.getFishManager().isCaughtFish(e.getItem())) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(ColorUtil.text("&c낚은 물고기는 먹을 수 없습니다!"));
        }
    }

    // [수정 7] 커스텀 낚시대 바닐라 내구도 감소 방지
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRodVanillaDamage(PlayerItemDamageEvent e) {
        if (plugin.getRodManager().isCustomRod(e.getItem())) {
            e.setCancelled(true);
        }
    }

    // [수정 10] 커스텀 낚시대 바닐라 인챈트 테이블 방지
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPrepareEnchant(PrepareItemEnchantEvent e) {
        if (plugin.getRodManager().isCustomRod(e.getItem())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent e) {
        if (plugin.getRodManager().isCustomRod(e.getItem())) {
            e.setCancelled(true);
            e.getEnchanter().sendMessage(ColorUtil.text("&c[낚시대] &f커스텀 낚시대는 기본 인챈트를 부여할 수 없습니다."));
        }
    }

    // [수정 10] 커스텀 낚시대 모루 인챈트/합성 방지
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareAnvil(PrepareAnvilEvent e) {
        ItemStack first = e.getInventory().getFirstItem();
        ItemStack second = e.getInventory().getSecondItem();
        if (plugin.getRodManager().isCustomRod(first) || plugin.getRodManager().isCustomRod(second)) {
            e.setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        Player p = e.getPlayer();
        EquipmentSlot hand = e.getHand() != null ? e.getHand() : EquipmentSlot.HAND;
        ItemStack rodItem = p.getInventory().getItem(hand);
        RodData rodData = plugin.getRodManager().getRodDataFromItem(rodItem);

        if (e.getState() == PlayerFishEvent.State.FISHING) {
            double speedPct = getTotalSpeed(rodItem, rodData);
            if (speedPct > 0) {
                FishHook hook = e.getHook();
                double mult = Math.max(0.15, 1.0 - (speedPct / 100.0));
                int minWait = Math.max(5, (int) Math.round(hook.getMinWaitTime() * mult));
                int maxWait = Math.max(minWait + 5, (int) Math.round(hook.getMaxWaitTime() * mult));
                hook.setMinWaitTime(minWait);
                hook.setMaxWaitTime(maxWait);
            }
            return;
        }

        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            if (e.getCaught() != null) {
                e.getCaught().remove();
            }
            e.setExpToDrop(0);

            FishingZone zone = plugin.getZoneManager().getZoneAt(e.getHook().getLocation());
            Set<String> zoneFilter = (zone != null && !zone.getAllowedFish().isEmpty()) ? zone.getAllowedFish() : null;

            double luckBonus = getTotalLuck(rodItem, rodData);
            double doubleChance = getTotalDouble(rodItem, rodData);

            FishGrade pickedGrade = rollGrade(rodData, luckBonus);

            if (pickedGrade == FishGrade.TREASURE) {
                ItemStack treasure = plugin.getConfigManager().pickRandomTreasure(random);
                if (treasure != null) {
                    giveItem(p, treasure);
                    p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
                    p.sendMessage(ColorUtil.text("&e&l[보물!] &f낚시로 보물 아이템을 획득했습니다!"));
                    consumeRodDurability(p, hand, rodItem, rodData);
                    return;
                } else {
                    pickedGrade = FishGrade.COMMON;
                }
            }

            List<FishData> candidates = plugin.getFishManager().getFishByGrade(pickedGrade, zoneFilter);
            if (candidates.isEmpty()) {
                candidates = new ArrayList<>();
                for (FishData f : plugin.getFishManager().getAllFish()) {
                    if (zoneFilter == null || zoneFilter.contains(f.getId())) candidates.add(f);
                }
            }
            if (candidates.isEmpty()) {
                p.sendMessage(ColorUtil.text("&c[낚시] 설정된 물고기가 없습니다. 관리자에게 문의하세요."));
                return;
            }

            FishData fish = candidates.get(random.nextInt(candidates.size()));
            boolean isDouble = (doubleChance > 0 && random.nextDouble() * 100.0 < doubleChance);
            int catchCount = isDouble ? 2 : 1;

            for (int i = 0; i < catchCount; i++) {
                double length = fish.getMinLength() + random.nextDouble() * Math.max(0.0, fish.getMaxLength() - fish.getMinLength());
                length = Math.round(length * 10.0) / 10.0;

                ItemStack caughtItem = plugin.getFishManager().createCaughtFishItem(fish, length, p.getName());
                giveItem(p, caughtItem);

                boolean isNew = plugin.getCodexManager().recordCatch(p.getUniqueId(), fish.getId(), length);
                plugin.getContestManager().recordFish(p.getUniqueId(), fish.getGrade(), length);

                String extra = isNew ? " &b&l[신규 도감!]" : "";
                p.sendMessage(ColorUtil.text("&b[낚시] " + fish.getGrade().getColoredName() + " &f" + fish.getId()
                        + " &e(" + String.format("%.1fcm", length) + ")" + extra));
            }

            if (isDouble) {
                p.sendMessage(ColorUtil.text("&6&l[2배 효과 발동!] &f물고기를 한 번에 2마리 낚았습니다!"));
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);
            } else {
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            }

            consumeRodDurability(p, hand, rodItem, rodData);
        }
    }

    private FishGrade rollGrade(RodData rodData, double luckBonus) {
        Map<FishGrade, Double> weights = new EnumMap<>(FishGrade.class);

        if (rodData != null && rodData.getType() == RodType.GRADE_ONLY) {
            weights.putAll(rodData.getGradeChances());
        } else {
            weights.putAll(plugin.getConfigManager().getGlobalGradeChances());
        }

        if (luckBonus > 0) {
            double luckMult = 1.0 + (luckBonus / 100.0);
            for (FishGrade g : FishGrade.values()) {
                if (g.getTierScore() >= 3) {
                    weights.put(g, weights.getOrDefault(g, 0.0) * luckMult);
                }
            }
        }

        double total = 0;
        for (double w : weights.values()) total += Math.max(0.0, w);
        if (total <= 0) return FishGrade.COMMON;

        double roll = random.nextDouble() * total;
        double acc = 0;
        for (FishGrade g : FishGrade.values()) {
            acc += Math.max(0.0, weights.getOrDefault(g, 0.0));
            if (roll <= acc) return g;
        }
        return FishGrade.COMMON;
    }

    private void consumeRodDurability(Player p, EquipmentSlot hand, ItemStack rodItem, RodData rodData) {
        if (rodData == null || rodItem == null || rodData.getMaxDurability() <= 0) return;
        ItemMeta meta = rodItem.getItemMeta();
        if (meta == null) return;
        PdcKeys keys = plugin.getPdcKeys();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        int cur = pdc.getOrDefault(keys.rodCurDurability, PersistentDataType.INTEGER, rodData.getMaxDurability());
        cur--;
        if (cur <= 0) {
            p.getInventory().setItem(hand, null);
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
            p.sendMessage(ColorUtil.text("&c[낚시대] &f내구도가 모두 소모되어 낚시대가 부러졌습니다!"));
        } else {
            pdc.set(keys.rodCurDurability, PersistentDataType.INTEGER, cur);
            rodItem.setItemMeta(meta);
            plugin.getRodManager().updateRodVisuals(rodItem, rodData);
        }
    }

    private double getTotalSpeed(ItemStack rodItem, RodData rodData) {
        if (rodData == null || rodItem == null || !rodItem.hasItemMeta()) return 0.0;
        double bonus = rodItem.getItemMeta().getPersistentDataContainer().getOrDefault(plugin.getPdcKeys().rodBonusSpeed, PersistentDataType.DOUBLE, 0.0);
        return Math.min(85.0, rodData.getBaseSpeedBonus() + bonus);
    }

    private double getTotalLuck(ItemStack rodItem, RodData rodData) {
        if (rodData == null || rodItem == null || !rodItem.hasItemMeta()) return 0.0;
        double bonus = rodItem.getItemMeta().getPersistentDataContainer().getOrDefault(plugin.getPdcKeys().rodBonusLuck, PersistentDataType.DOUBLE, 0.0);
        return rodData.getBaseLuckBonus() + bonus;
    }

    private double getTotalDouble(ItemStack rodItem, RodData rodData) {
        if (rodData == null || rodItem == null || !rodItem.hasItemMeta()) return 0.0;
        double bonus = rodItem.getItemMeta().getPersistentDataContainer().getOrDefault(plugin.getPdcKeys().rodBonusDouble, PersistentDataType.DOUBLE, 0.0);
        return Math.min(100.0, rodData.getBaseDoubleChance() + bonus);
    }

    private void giveItem(Player p, ItemStack item) {
        Map<Integer, ItemStack> rem = p.getInventory().addItem(item);
        rem.values().forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
    }
}
