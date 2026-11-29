package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.GhostDismemberment;
import com.example.smfsaddon.dismember.GhostLimbEffects;
import com.example.smfsaddon.dismember.GhostLimbState;
import com.xie.smfs.entity.GhostEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GhostEntity.class)
public abstract class GhostLimbStateMixin implements GhostLimbState {
    @Shadow(remap = false) @Final private static TrackedData<Integer> SPIRITUAL_DAMAGE;

    @Unique
    private static final TrackedData<Byte> SMFSADDON_MISSING_PARTS =
            DataTracker.registerData(GhostEntity.class, TrackedDataHandlerRegistry.BYTE);

    @Inject(method = "initDataTracker", at = @At("TAIL"))
    private void smfsaddon$trackParts(CallbackInfo info) {
        ((GhostEntity) (Object) this).getDataTracker().startTracking(SMFSADDON_MISSING_PARTS, (byte) 0);
    }

    @Override
    public int smfsaddon$missingParts() {
        return ((GhostEntity) (Object) this).getDataTracker().get(SMFSADDON_MISSING_PARTS);
    }

    @Override
    public void smfsaddon$setMissingParts(int missingParts) {
        GhostEntity ghost = (GhostEntity) (Object) this;
        int mask = GhostDismemberment.supports(ghost) ? missingParts & GhostDismemberment.supportedParts(ghost) : 0;
        ghost.getDataTracker().set(SMFSADDON_MISSING_PARTS, (byte) mask);
        GhostLimbEffects.updateAttributes(ghost, mask);
    }

    @Inject(method = "getSpiritualDamage", at = @At("RETURN"), cancellable = true, remap = false)
    private void smfsaddon$reduceSpiritualDamage(CallbackInfoReturnable<Integer> info) {
        int missingParts = smfsaddon$missingParts();
        if (GhostLimbEffects.attackPenalty(missingParts) != 0) {
            info.setReturnValue(GhostLimbEffects.spiritualDamage(info.getReturnValueI(), missingParts));
        }
    }

    @Redirect(method = "writeCustomDataToNbt", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/entity/GhostEntity;getSpiritualDamage()I", remap = false))
    private int smfsaddon$saveBaseSpiritualDamage(GhostEntity ghost) {
        return ghost.getDataTracker().get(SPIRITUAL_DAMAGE);
    }

    @Inject(method = "writeCustomDataToNbt", at = @At("TAIL"))
    private void smfsaddon$saveParts(NbtCompound nbt, CallbackInfo info) {
        int missingParts = smfsaddon$missingParts();
        if (missingParts != 0) {
            nbt.putByte(NBT_KEY, (byte) missingParts);
        }
    }

    @Inject(method = "readCustomDataFromNbt", at = @At("TAIL"))
    private void smfsaddon$loadParts(NbtCompound nbt, CallbackInfo info) {
        smfsaddon$setMissingParts(nbt.getByte(NBT_KEY));
    }
}
