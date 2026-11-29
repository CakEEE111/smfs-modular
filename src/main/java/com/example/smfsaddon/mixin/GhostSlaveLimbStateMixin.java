package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.GhostLimbState;
import com.example.smfsaddon.dismember.GhostLimbEffects;
import com.example.smfsaddon.dismember.GhostPart;
import com.xie.smfs.entity.other.GhostSlaveEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GhostSlaveEntity.class)
public abstract class GhostSlaveLimbStateMixin extends HuskEntity implements GhostLimbState {
    @Unique
    private static final TrackedData<Byte> SMFSADDON_MISSING_PARTS =
            DataTracker.registerData(GhostSlaveEntity.class, TrackedDataHandlerRegistry.BYTE);

    protected GhostSlaveLimbStateMixin(EntityType<? extends HuskEntity> type, World world) {
        super(type, world);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        getDataTracker().startTracking(SMFSADDON_MISSING_PARTS, (byte) 0);
    }

    @Override
    public int smfsaddon$missingParts() {
        return getDataTracker().get(SMFSADDON_MISSING_PARTS);
    }

    @Override
    public void smfsaddon$setMissingParts(int missingParts) {
        int mask = missingParts & GhostPart.LIMB_MASK;
        getDataTracker().set(SMFSADDON_MISSING_PARTS, (byte) mask);
        GhostLimbEffects.updateAttributes(this, mask);
    }

    @Inject(method = "writeCustomDataToNbt", at = @At("TAIL"))
    private void smfsaddon$saveParts(NbtCompound nbt, CallbackInfo info) {
        if (smfsaddon$missingParts() != 0) {
            nbt.putByte(NBT_KEY, (byte) smfsaddon$missingParts());
        }
    }

    @Inject(method = "readCustomDataFromNbt", at = @At("TAIL"))
    private void smfsaddon$loadParts(NbtCompound nbt, CallbackInfo info) {
        smfsaddon$setMissingParts(nbt.getByte(NBT_KEY));
    }
}
