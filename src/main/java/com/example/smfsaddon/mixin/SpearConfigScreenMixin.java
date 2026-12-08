package com.example.smfsaddon.mixin;

import com.example.smfsaddon.client.SpearCutScreen;
import com.example.smfsaddon.dismember.SpearCutSettings;
import com.example.smfsaddon.network.SpearCutConfigPacket;
import com.xie.smfs.client.screen.SpearConfigScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpearConfigScreen.class)
public abstract class SpearConfigScreenMixin extends Screen {
    protected SpearConfigScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void smfsaddon$addCutSettings(CallbackInfo info) {
        if (client == null || client.player == null || !SpearCutSettings.supports(client.player.getMainHandStack())
                || !ClientPlayNetworking.canSend(SpearCutConfigPacket.ID)) return;
        int bottom = children().stream().filter(ClickableWidget.class::isInstance).map(ClickableWidget.class::cast)
                .mapToInt(widget -> widget.getY() + widget.getHeight()).max().orElse(height / 2 + 10);
        addDrawableChild(ButtonWidget.builder(Text.translatableWithFallback("screen.smfsaddon.spear_cut", "Dismemberment"),
                button -> {
                    if (client.player != null && SpearCutSettings.supports(client.player.getMainHandStack())) {
                        client.setScreen(new SpearCutScreen(this, client.player.getInventory().selectedSlot,
                                client.player.getMainHandStack()));
                    }
                }).dimensions(width / 2 - 80, bottom + 6, 160, 20).build());
    }
}
