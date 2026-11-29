package com.example.smfsaddon.item;

import com.xie.smfs.item.BaseGhostEyeItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

public final class TamedFragmentItem extends BaseGhostEyeItem {
    public static final String TYPE = "tamed_fragment";

    public TamedFragmentItem(Settings settings) {
        super(settings, 1, 1, 1, 0, 0);
    }

    @Override
    public String getGhostType() {
        return TYPE;
    }

    @Override
    protected Text getBindSuccessMessage(int slot) {
        return Text.translatableWithFallback("message.smfsaddon.fragment.bound", "灵异拼图已入第 %s 槽。", slot + 1);
    }

    @Override
    protected void sendSlotsFullMessage(PlayerEntity player) {
        player.sendMessage(Text.translatableWithFallback("item.smfsaddon.slots_full", "鬼槽已满"), true);
    }
}
