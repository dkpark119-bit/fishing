package com.customfishing.manager;

import com.customfishing.model.FishGrade;
import com.customfishing.util.ColorUtil;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ChatInputManager {
    public enum InputType {
        FISH_MIN_LENGTH,
        FISH_MAX_LENGTH,
        FISH_MIN_PRICE,
        FISH_MAX_PRICE,
        ROD_SPEED,
        ROD_LUCK,
        ROD_DOUBLE,
        ROD_GRADE_CHANCE
    }

    public record PendingInput(InputType type, String targetId, FishGrade grade) {}

    private final Map<UUID, PendingInput> pending = new ConcurrentHashMap<>();

    public void request(Player p, InputType type, String targetId, FishGrade grade, String promptLabel) {
        pending.put(p.getUniqueId(), new PendingInput(type, targetId, grade));
        p.closeInventory();
        p.sendMessage(ColorUtil.text("&e&l[설정 입력] &f" + promptLabel + " 값을 채팅으로 입력하세요. &7(취소: &c취소&7)"));
    }

    public PendingInput poll(UUID uuid) {
        return pending.remove(uuid);
    }

    public boolean isWaiting(UUID uuid) {
        return pending.containsKey(uuid);
    }

    public void cancel(UUID uuid) {
        pending.remove(uuid);
    }
}
