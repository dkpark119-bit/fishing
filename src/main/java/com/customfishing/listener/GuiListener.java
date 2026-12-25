package com.customfishing.listener;

import com.customfishing.CustomFishingPlugin;
import com.customfishing.gui.*;
import com.customfishing.manager.ChatInputManager.InputType;
import com.customfishing.manager.ContestManager;
import com.customfishing.model.*;
import com.customfishing.util.ClickDelta;
import com.customfishing.util.ColorUtil;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public class GuiListener implements Listener {
    private final CustomFishingPlugin plugin;

    public GuiListener(CustomFishingPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!(e.getInventory().getHolder() instanceof GuiHolder holder)) return;

        GuiType type = holder.getType();

        if (type == GuiType.TREASURE_ITEMS || type == GuiType.CONTEST_REWARD) {
            return;
        }

        if (type == GuiType.SHOP) {
            if (e.getClickedInventory() == e.getInventory() && e.getSlot() >= 45) {
                e.setCancelled(true);
                if (e.getSlot() == 48) {
                    sellShopSlotItems(p, e.getInventory());
                } else if (e.getSlot() == 50) {
                    sellAllFish(p, e.getInventory());
                }
            }
            return;
        }

        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;

        int slot = e.getSlot();
        switch (type) {
            case GLOBAL_CONFIG -> handleGlobalConfig(p, slot, e.getClick());
            case FISH_CONFIG -> handleFishConfig(p, holder.getTargetId(), slot, e.getClick(), e.getCursor());
            case ZONE_CONFIG -> handleZoneConfig(p, holder.getTargetId(), holder.getPage(), slot);
            case ROD_CONFIG -> handleRodConfig(p, holder.getTargetId(), slot, e.getClick());
            case ROD_GRADE_CHANCES -> handleRodGradeChances(p, holder.getTargetId(), slot);
            case CODEX -> handleCodex(p, holder.getPage(), slot);
            case CONTEST_CONFIG -> handleContestConfig(p, slot, e.getClick());
            default -> {}
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!(e.getInventory().getHolder() instanceof GuiHolder holder)) return;

        if (holder.getType() == GuiType.TREASURE_ITEMS) {
            List<ItemStack> items = new ArrayList<>();
            for (ItemStack is : e.getInventory().getContents()) {
                if (is != null && !is.getType().isAir()) items.add(is.clone());
            }
            plugin.getConfigManager().setTreasureItems(items);
            p.sendMessage(ColorUtil.text("&e[낚시] &f보물 아이템 &e" + items.size() + "개&f가 저장되었습니다."));
        } else if (holder.getType() == GuiType.CONTEST_REWARD) {
            List<ItemStack> items = new ArrayList<>();
            for (ItemStack is : e.getInventory().getContents()) {
                if (is != null && !is.getType().isAir()) items.add(is.clone());
            }
            plugin.getContestManager().setRewards(holder.getTargetId(), items);
            p.sendMessage(ColorUtil.text("&6[낚시대회] &f보상 아이템 &e" + items.size() + "개&f가 저장되었습니다."));
        } else if (holder.getType() == GuiType.SHOP) {
            for (int i = 0; i < 45; i++) {
                ItemStack is = e.getInventory().getItem(i);
                if (is != null && !is.getType().isAir()) {
                    e.getInventory().setItem(i, null);
                    Map<Integer, ItemStack> rem = p.getInventory().addItem(is);
                    rem.values().forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
                }
            }
        }
    }

    private void handleGlobalConfig(Player p, int slot, ClickType click) {
        if (slot >= 10 && slot <= 16) {
            FishGrade grade = FishGrade.values()[slot - 10];
            double delta = ClickDelta.getDelta(click, 1.0, 10.0);
            if (delta != 0) {
                double next = plugin.getConfigManager().getGradeChance(grade) + delta;
                plugin.getConfigManager().setGradeChance(grade, next);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
                GlobalConfigGui.open(plugin, p);
            }
        } else if (slot == 22) {
            GlobalConfigGui.openTreasureEditor(plugin, p);
        }
    }

    // [수정 8] 물고기 길이/가격 전부 채팅 입력으로 전환
    private void handleFishConfig(Player p, String fishId, int slot, ClickType click, ItemStack cursor) {
        FishData fish = plugin.getFishManager().getFish(fishId);
        if (fish == null) return;

        switch (slot) {
            case 10 -> {
                fish.setGrade(fish.getGrade().nextFishableGrade());
                plugin.getFishManager().save();
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
                FishConfigGui.open(plugin, p, fish);
            }
            case 11 -> plugin.getChatInputManager().request(p, InputType.FISH_MIN_LENGTH, fishId, null, "'" + fishId + "' 최소 길이(cm)");
            case 12 -> plugin.getChatInputManager().request(p, InputType.FISH_MAX_LENGTH, fishId, null, "'" + fishId + "' 최대 길이(cm)");
            case 13 -> plugin.getChatInputManager().request(p, InputType.FISH_MIN_PRICE, fishId, null, "'" + fishId + "' 최소 길이 기본 가격(원)");
            case 14 -> plugin.getChatInputManager().request(p, InputType.FISH_MAX_PRICE, fishId, null, "'" + fishId + "' 최대 길이 가격(원)");
            case 15 -> {
                ItemStack source = (cursor != null && !cursor.getType().isAir()) ? cursor : p.getInventory().getItemInMainHand();
                if (source != null && !source.getType().isAir()) {
                    fish.setIcon(source);
                    plugin.getFishManager().save();
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
                    FishConfigGui.open(plugin, p, fish);
                } else {
                    p.sendMessage(ColorUtil.text("&c[낚시] 변경할 아이템을 손이나 커서에 들고 클릭하세요."));
                }
            }
            case 16 -> {
                if (click == ClickType.SHIFT_RIGHT) {
                    plugin.getFishManager().deleteFish(fishId);
                    p.closeInventory();
                    p.sendMessage(ColorUtil.text("&c[낚시] &f물고기 '" + fishId + "' 이(가) 삭제되었습니다."));
                }
            }
        }
    }

    private void handleZoneConfig(Player p, String zoneName, int page, int slot) {
        FishingZone zone = plugin.getZoneManager().getZone(zoneName);
        if (zone == null) return;

        if (slot == 45 && page > 0) {
            ZoneConfigGui.open(plugin, p, zone, page - 1);
            return;
        }
        if (slot == 53) {
            ZoneConfigGui.open(plugin, p, zone, page + 1);
            return;
        }
        if (slot >= 0 && slot < 45) {
            List<FishData> allFish = new ArrayList<>(plugin.getFishManager().getAllFish());
            int idx = page * 45 + slot;
            if (idx < allFish.size()) {
                String fid = allFish.get(idx).getId();
                if (zone.getAllowedFish().contains(fid)) zone.getAllowedFish().remove(fid);
                else zone.getAllowedFish().add(fid);
                plugin.getZoneManager().save();
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
                ZoneConfigGui.open(plugin, p, zone, page);
            }
        }
    }

    // [수정 6] 낚시대 확률(시간감소/행운/2배) 채팅 입력으로 전환
    private void handleRodConfig(Player p, String rodId, int slot, ClickType click) {
        RodData rod = plugin.getRodManager().getRod(rodId);
        if (rod == null) return;

        switch (slot) {
            case 10 -> {
                int d = ClickDelta.getIntDelta(click, 10, 100);
                if (d != 0) {
                    rod.setMaxDurability(rod.getMaxDurability() + d);
                    plugin.getRodManager().save();
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
                    RodConfigGui.open(plugin, p, rod);
                }
            }
            case 11 -> plugin.getChatInputManager().request(p, InputType.ROD_SPEED, rodId, null, "'" + rodId + "' 기본 잡는 시간 감소(%)");
            case 12 -> plugin.getChatInputManager().request(p, InputType.ROD_LUCK, rodId, null, "'" + rodId + "' 기본 행운(%)");
            case 13 -> plugin.getChatInputManager().request(p, InputType.ROD_DOUBLE, rodId, null, "'" + rodId + "' 기본 물고기 2배 확률(%)");
            case 14 -> {
                if (rod.getType() == RodType.BASIC) {
                    int d = ClickDelta.getIntDelta(click, 1, 5);
                    if (d != 0) {
                        rod.setMaxEnhances(rod.getMaxEnhances() + d);
                        plugin.getRodManager().save();
                        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
                        RodConfigGui.open(plugin, p, rod);
                    }
                } else {
                    RodConfigGui.openGradeChances(plugin, p, rod);
                }
            }
            case 15 -> {
                p.getInventory().addItem(plugin.getRodManager().createRodItem(rod));
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
                p.sendMessage(ColorUtil.text("&a[낚시대] &f'" + rod.getId() + "' 낚시대를 지급했습니다."));
            }
            case 16 -> {
                if (click == ClickType.SHIFT_RIGHT) {
                    plugin.getRodManager().deleteRod(rodId);
                    p.closeInventory();
                    p.sendMessage(ColorUtil.text("&c[낚시대] &f'" + rodId + "' 낚시대 설정을 삭제했습니다."));
                }
            }
        }
    }

    // [수정 6] 특정 등급 낚시대 등급별 확률 채팅 입력으로 전환
    private void handleRodGradeChances(Player p, String rodId, int slot) {
        RodData rod = plugin.getRodManager().getRod(rodId);
        if (rod == null) return;
        if (slot == 22) {
            RodConfigGui.open(plugin, p, rod);
            return;
        }
        if (slot >= 10 && slot <= 16) {
            FishGrade grade = FishGrade.values()[slot - 10];
            plugin.getChatInputManager().request(p, InputType.ROD_GRADE_CHANCE, rodId, grade,
                    "'" + rodId + "'의 " + grade.getDisplayName() + " 등급 출현 확률(%)");
        }
    }

    private void handleCodex(Player p, int page, int slot) {
        if (slot == 45 && page > 0) CodexGui.open(plugin, p, page - 1);
        else if (slot == 53) CodexGui.open(plugin, p, page + 1);
    }

    private void handleContestConfig(Player p, int slot, ClickType click) {
        ContestManager cm = plugin.getContestManager();
        switch (slot) {
            case 10 -> {
                int d = ClickDelta.getIntDelta(click, 1, 10);
                if (d != 0) {
                    cm.setDurationMinutes(cm.getDurationMinutes() + d);
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
                    ContestConfigGui.open(plugin, p);
                }
            }
            case 11 -> {
                cm.setCriteria(cm.getCriteria().next());
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
                ContestConfigGui.open(plugin, p);
            }
            case 12 -> ContestConfigGui.openRewardEditor(plugin, p, "1", "1위");
            case 13 -> ContestConfigGui.openRewardEditor(plugin, p, "2", "2위");
            case 14 -> ContestConfigGui.openRewardEditor(plugin, p, "3", "3위");
            case 15 -> ContestConfigGui.openRewardEditor(plugin, p, "participation", "참가상");
            case 16 -> {
                if (cm.isActive()) cm.endContest();
                else cm.startContest();
                ContestConfigGui.open(plugin, p);
            }
        }
    }

    private void sellShopSlotItems(Player p, Inventory shopInv) {
        double totalMoney = 0;
        int totalCount = 0;
        for (int i = 0; i < 45; i++) {
            ItemStack item = shopInv.getItem(i);
            if (plugin.getFishManager().isCaughtFish(item)) {
                totalMoney += plugin.getFishManager().getFishPrice(item) * item.getAmount();
                totalCount += item.getAmount();
                shopInv.setItem(i, null);
            }
        }
        payPlayer(p, totalMoney, totalCount);
    }

    private void sellAllFish(Player p, Inventory shopInv) {
        double totalMoney = 0;
        int totalCount = 0;
        for (int i = 0; i < 45; i++) {
            ItemStack item = shopInv.getItem(i);
            if (plugin.getFishManager().isCaughtFish(item)) {
                totalMoney += plugin.getFishManager().getFishPrice(item) * item.getAmount();
                totalCount += item.getAmount();
                shopInv.setItem(i, null);
            }
        }
        for (int i = 0; i < p.getInventory().getSize(); i++) {
            ItemStack item = p.getInventory().getItem(i);
            if (plugin.getFishManager().isCaughtFish(item)) {
                totalMoney += plugin.getFishManager().getFishPrice(item) * item.getAmount();
                totalCount += item.getAmount();
                p.getInventory().setItem(i, null);
            }
        }
        payPlayer(p, totalMoney, totalCount);
    }

    private void payPlayer(Player p, double amount, int count) {
        if (count == 0) {
            p.sendMessage(ColorUtil.text("&c[상점] &f판매할 물고기가 없습니다."));
            return;
        }
        Economy eco = plugin.getEconomy();
        if (eco != null) {
            eco.depositPlayer(p, amount);
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.3f);
            p.sendMessage(ColorUtil.text("&6[상점] &f물고기 &e" + count + "마리&f를 판매하여 &a" + String.format("%,.0f원", amount) + "&f을 획득했습니다!"));
        } else {
            p.sendMessage(ColorUtil.text("&c[상점] &fVault 경제 플러그인이 연동되지 않아 금액을 지급할 수 없습니다."));
        }
    }
}
