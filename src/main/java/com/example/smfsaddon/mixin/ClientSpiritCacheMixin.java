package com.example.smfsaddon.mixin;

import com.xie.smfs.api.IPlayerData;
import com.xie.smfs.network.core.ClientSpiritNetworkHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;

@Mixin(value = ClientSpiritNetworkHandler.class, remap = false)
public abstract class ClientSpiritCacheMixin {
    @Redirect(method = "lambda$handleSyncSpiritData$4", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object smfsaddon$storeClientSnapshot(Map<?, ?> cache, Object key, Object value,
                                                       MinecraftClient client, NbtCompound received) {
        if (client.player instanceof IPlayerData player) player.setSpiritData(received);
        return null;
    }
}
