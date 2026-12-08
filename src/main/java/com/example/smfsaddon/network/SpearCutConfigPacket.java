package com.example.smfsaddon.network;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.dismember.SpearCutSettings;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class SpearCutConfigPacket {
    public static final Identifier ID = new Identifier(SmfsAddon.MOD_ID, "spear_cut_config");
    private static final int SETTINGS_BYTES = Byte.BYTES + 2 * Float.BYTES + Short.BYTES;

    private SpearCutConfigPacket() { }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(ID, (server, player, handler, buf, sender) -> {
            if (buf.readableBytes() != Byte.BYTES + Integer.BYTES + 2 * SETTINGS_BYTES) return;
            int slot = buf.readUnsignedByte();
            int item = buf.readInt();
            SpearCutSettings previous = read(buf);
            SpearCutSettings next = read(buf);
            if (previous.valid() && next.valid()) server.execute(() -> apply(player, slot, item, previous, next));
        });
    }

    private static void apply(ServerPlayerEntity player, int slot, int item, SpearCutSettings previous, SpearCutSettings next) {
        if (slot >= 9 || slot != player.getInventory().selectedSlot || player.isSpectator()) return;
        var stack = player.getMainHandStack();
        if (!SpearCutSettings.supports(stack) || Registries.ITEM.getRawId(stack.getItem()) != item
                || !SpearCutSettings.read(stack).equals(previous)) return;
        next.write(stack);
        player.getInventory().markDirty();
        player.playerScreenHandler.sendContentUpdates();
    }

    private static SpearCutSettings read(PacketByteBuf buf) {
        return new SpearCutSettings(buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readUnsignedShort());
    }

    public static void write(PacketByteBuf buf, SpearCutSettings settings) {
        buf.writeBoolean(settings.free());
        buf.writeFloat(settings.azimuth());
        buf.writeFloat(settings.elevation());
        buf.writeShort(settings.units());
    }
}
