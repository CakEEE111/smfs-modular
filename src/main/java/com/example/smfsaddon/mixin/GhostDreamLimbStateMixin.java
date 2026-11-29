package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.GhostLimbState;
import com.example.smfsaddon.dismember.GhostLimbEffects;
import com.example.smfsaddon.dismember.GhostPart;
import com.xie.smfs.entity.ghost.GhostDreamEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GhostDreamEntity.class)
public abstract class GhostDreamLimbStateMixin extends WolfEntity implements GhostLimbState {
    @Unique
    private static final TrackedData<Byte> SMFSADDON_MISSING_PARTS =
            DataTracker.registerData(GhostDreamEntity.class, TrackedDataHandlerRegistry.BYTE);

    protected GhostDreamLimbStateMixin(EntityType<? extends WolfEntity> type, World world) {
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

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        if (smfsaddon$missingParts() != 0) {
            nbt.putByte(NBT_KEY, (byte) smfsaddon$missingParts());
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        smfsaddon$setMissingParts(nbt.getByte(NBT_KEY));
    }
}
