package com.example.smfsaddon.entity;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.dismember.FragmentRejoinGoal;
import com.example.smfsaddon.dismember.FragmentRuleModules;
import com.example.smfsaddon.dismember.GhostCut;
import com.example.smfsaddon.dismember.GhostFragmentRules;
import com.example.smfsaddon.dismember.GhostLimbState;
import com.example.smfsaddon.ghost.module.GhostModuleDispatcher;
import com.example.smfsaddon.ghost.module.GhostModules;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.damage.ModDamageSources;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.entity.GhostMasterEntity;
import com.xie.smfs.entity.ghost.GhostChildEntity;
import com.xie.smfs.entity.ghost.GhostDreamEntity;
import com.xie.smfs.entity.other.GhostSlaveEntity;
import com.xie.smfs.entity.other.PlayerGhostEntity;
import com.xie.smfs.event.ModEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class GhostFragmentEntity extends GhostEntity {
    private static final int MAX_TUMBLE_TICKS = 80;
    private static final int RULE_UNLOCK_TICKS = 60 * 20;
    private static final int MAX_RULE_PURSUIT_TICKS = 600;
    private static final TrackedData<NbtCompound> APPEARANCE = DataTracker.registerData(GhostFragmentEntity.class, TrackedDataHandlerRegistry.NBT_COMPOUND);
    private static final TrackedData<Float> ROLL = DataTracker.registerData(GhostFragmentEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Boolean> TUMBLING = DataTracker.registerData(GhostFragmentEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    private float spin;
    private float previousRoll;
    private float restRoll;
    private int tumbleTicks;
    private UUID ownerId;
    private UUID originalTargetId;
    private boolean unknownOwner;
    private final GhostFragmentRules rules = new GhostFragmentRules();
    private int rulePursuitTicks;
    private Identifier crossedPursuit;
    private int ruleCooldown;
    private UUID partnerId;
    private long rulesUnlockAt = -1;
    private long rejoinAfter = -1;
    private NbtCompound originalSnapshot = new NbtCompound();

    public GhostFragmentEntity(EntityType<? extends GhostFragmentEntity> type, World world) {
        super(type, world);
        setPersistent();
        setVisible(true);
        setGhostDomainEnabled(false);
        setGhostDomainRadius(0);
    }

    public static DefaultAttributeContainer.Builder createFragmentAttributes() {
        return createMobAttributes().add(EntityAttributes.GENERIC_ATTACK_DAMAGE).add(EntityAttributes.GENERIC_ARMOR)
                .add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new FragmentRejoinGoal(this));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.0, true) {
            @Override
            protected double getSquaredMaxAttackDistance(LivingEntity target) {
                return Math.max(2.25, super.getSquaredMaxAttackDistance(target));
            }
        });
        goalSelector.add(4, new WanderAroundFarGoal(this, 0.85) {
            @Override
            public boolean canStart() {
                return !isDeadlocked() && !isSuppressed() && super.canStart();
            }

            @Override
            public boolean shouldContinue() {
                return !isDeadlocked() && !isSuppressed() && super.shouldContinue();
            }
        });
        targetSelector.add(2, new ActiveTargetGoal<>(this, LivingEntity.class, 10, true, false, this::isHuntTarget));
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        dataTracker.startTracking(APPEARANCE, new NbtCompound());
        dataTracker.startTracking(ROLL, 0f);
        dataTracker.startTracking(TUMBLING, false);
    }

    public void initializeFrom(LivingEntity source, long seed, GhostCut cut, boolean positive, Vec3d strike) {
        rulesUnlockAt = getWorld().getTime() + RULE_UNLOCK_TICKS;
        ownerId = ownerOf(source);
        if (ownerId == null && source instanceof GhostSlaveEntity slave) {
            NbtCompound data = new NbtCompound();
            slave.writeCustomDataToNbt(data);
            if (data.containsUuid("MasterUuid")) ownerId = data.getUuid("MasterUuid");
        }
        if (source instanceof MobEntity mob && mob.getTarget() != null) originalTargetId = mob.getTarget().getUuid();
        startTumbling(MAX_TUMBLE_TICKS);
        int units = cut.units(positive);
        double fraction = units / (double) GhostCut.WHOLE;
        double size = Math.cbrt(fraction);
        NbtCompound appearance = new NbtCompound();
        appearance.putString("Type", Registries.ENTITY_TYPE.getId(source.getType()).toString());
        appearance.putLong("Seed", seed);
        appearance.putBoolean("Positive", positive);
        cut.writeLocal(appearance);
        appearance.putInt("MissingParts", source instanceof GhostLimbState limbs ? limbs.smfsaddon$missingParts() : 0);
        appearance.putFloat("BodyYaw", source.bodyYaw);
        appearance.putFloat("HeadYaw", source.headYaw);
        appearance.putFloat("Pitch", source.getPitch());
        appearance.putFloat("Width", (float) (source.getWidth() * size));
        appearance.putFloat("Height", (float) (source.getHeight() * size * 0.7));
        if (source instanceof PlayerGhostEntity playerGhost && playerGhost.getPlayerUuid() != null) {
            appearance.putString("SkinOwner", playerGhost.getPlayerUuid());
        }
        dataTracker.set(APPEARANCE, appearance);
        setCustomName(Text.translatableWithFallback("entity.smfsaddon.ghost_fragment.part", "%s fragment (%s%%)",
                source.getDisplayName(), GhostCut.percentText(units)));
        copyAttribute(source, EntityAttributes.GENERIC_MAX_HEALTH, fraction);
        copyAttribute(source, EntityAttributes.GENERIC_ATTACK_DAMAGE, fraction);
        copyAttribute(source, EntityAttributes.GENERIC_MOVEMENT_SPEED, fraction);
        copyAttribute(source, EntityAttributes.GENERIC_ARMOR, fraction);
        copyAttribute(source, EntityAttributes.GENERIC_ARMOR_TOUGHNESS, fraction);
        copyAttribute(source, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, fraction);
        copyAttribute(source, EntityAttributes.GENERIC_FOLLOW_RANGE, 1);
        setHealth(Math.min(getMaxHealth(), Math.max(1f, (float) (source.getHealth() * fraction))));
        if (source instanceof GhostEntity ghost) {
            rules.capture(this, ghost);
            setSpiritualStrength(cut.share(ghost.getSpiritualStrength(), positive));
            setMaxSpiritualStrength(cut.share(ghost.getMaxSpiritualStrength(), positive));
            setSpiritualDamage(cut.share(ghost.getSpiritualDamage(), positive));
            setSpiritualResistance(cut.share(ghost.getSpiritualResistance(), positive));
            setRecoveryFactor(ghost.getRecoveryFactor() * (float) fraction);
        } else {
            setSpiritualStrength(0);
            setMaxSpiritualStrength(0);
            if (source instanceof GhostMasterEntity master) {
                setSpiritualDamage(cut.share(master.getSpiritualDamage(), positive));
                setSpiritualResistance(cut.share(Math.round(master.getSpiritResistance()), positive));
            } else {
                setSpiritualDamage(0);
                setSpiritualResistance(0);
            }
            setRecoveryFactor(0);
        }

        int sign = positive ? 1 : -1;
        Vec3d normal = cut.atYaw(source.bodyYaw).normal();
        Vec3d sideways = normal.multiply(1, 0, 1).normalize();
        if (sideways.lengthSquared() < 0.01) sideways = Vec3d.fromPolar(0, source.bodyYaw);
        Vec3d offset = sideways.multiply(sign * getWidth() * 0.53);
        Vec3d position = source.getPos().add(offset).add(0, Math.max(0, normal.y * sign) * source.getHeight() * 0.42, 0);
        refreshPositionAndAngles(position.x, position.y, position.z, source.bodyYaw, 0);
        prevBodyYaw = bodyYaw = source.bodyYaw;
        if (!getWorld().isSpaceEmpty(this)) setPosition(source.getPos());
        double inertia = Math.max(0.45, size);
        setVelocity(source.getVelocity().multiply(0.35).add(sideways.multiply(sign * 0.20 / inertia))
                .add(strike.multiply(0.08)).add(0, 0.22 + normal.y * sign * 0.10, 0));
        spin = (float) (sign * 13 / inertia);
        velocityDirty = true;
    }

    private void copyAttribute(LivingEntity source, EntityAttribute attribute, double fraction) {
        var from = source.getAttributeInstance(attribute);
        var to = getAttributeInstance(attribute);
        if (to != null) to.setBaseValue(from == null ? 0 : from.getValue() * fraction);
    }

    public NbtCompound appearance() {
        return dataTracker.get(APPEARANCE);
    }

    public void linkFragment(GhostFragmentEntity partner, NbtCompound original) {
        partnerId = partner.getUuid();
        originalSnapshot = original.copy();
        rejoinAfter = newRejoinDeadline();
    }

    public boolean isReadyToRejoin(ServerWorld world) {
        if (rejoinAfter < 0) rejoinAfter = newRejoinDeadline();
        return isAlive() && !isSuppressed() && !isTumbling() && !isAiDisabled() && world.getTime() >= rejoinAfter;
    }

    private long newRejoinDeadline() {
        World world = getWorld();
        return world.getTime() + 20L * world.getGameRules().getInt(SmfsAddon.GHOST_FRAGMENT_REJOIN_SECONDS);
    }

    public GhostFragmentEntity findPartner(ServerWorld world) {
        if (partnerId != null) {
            return world.getEntity(partnerId) instanceof GhostFragmentEntity partner && matchesPartner(partner) ? partner : null;
        }
        var candidates = world.getEntitiesByClass(GhostFragmentEntity.class, getBoundingBox().expand(96),
                partner -> partner.partnerId == null && matchesPartner(partner));
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    private boolean matchesPartner(GhostFragmentEntity partner) {
        NbtCompound own = appearance();
        NbtCompound other = partner.appearance();
        return partner != this && partner.isAlive() && (partner.partnerId == null || getUuid().equals(partner.partnerId))
                && own.contains("Seed") && other.contains("Seed") && own.getLong("Seed") == other.getLong("Seed")
                && own.getString("Type").equals(other.getString("Type")) && Objects.equals(ownerId, partner.ownerId)
                && own.getBoolean("Positive") != other.getBoolean("Positive")
                && units() > 0 && partner.units() > 0 && units() + partner.units() == GhostCut.WHOLE;
    }

    public int units() {
        return GhostCut.appearanceUnits(appearance());
    }

    public float fraction() {
        return units() / (float) GhostCut.WHOLE;
    }

    public int scaledTicks(int ticks) {
        return units() == 0 ? 0 : Math.max(1, (int) ((ticks * (long) units() + GhostCut.WHOLE / 2) / GhostCut.WHOLE));
    }

    public NbtCompound originalSnapshot() {
        return originalSnapshot;
    }

    public NbtCompound ruleSnapshot() {
        return rules.writeNbt();
    }

    public void setRuleSnapshot(NbtCompound snapshot) {
        rules.readNbt(this, snapshot);
    }

    public List<FragmentRuleModules.Definition> inheritedSourceRules() {
        return rules.sourceRules(appearance().getString("Type"));
    }

    public NbtCompound rejoinData(GhostFragmentEntity partner) {
        if (!originalSnapshot.isEmpty()) return originalSnapshot.copy();
        if (!partner.originalSnapshot.isEmpty()) return partner.originalSnapshot.copy();
        NbtCompound data = new NbtCompound();
        data.putString("id", appearance().getString("Type"));
        data.putInt("SmfsAddonMissingArms", appearance().getInt("MissingParts"));
        data.putInt("MaxSpiritualStrength", getMaxSpiritualStrength() + partner.getMaxSpiritualStrength());
        data.putInt("SpiritualDamage", getSpiritualDamage() + partner.getSpiritualDamage());
        data.putInt("SpiritualResistance", getSpiritualResistance() + partner.getSpiritualResistance());
        if (ownerId != null) {
            data.putUuid("MasterUuid", ownerId);
            data.putUuid("Owner", ownerId);
        }
        if (appearance().contains("SkinOwner")) data.putString("PlayerUuid", appearance().getString("SkinOwner"));
        NbtCompound ruleData = ruleSnapshot();
        data.put("SmfsAddonModules", ruleData.getCompound("Modules"));
        if (ruleData.contains("PlayerGhosts")) data.put("PlayerGhosts", ruleData.getCompound("PlayerGhosts"));
        return data;
    }

    public boolean isTumbling() {
        return dataTracker.get(TUMBLING);
    }

    private void startTumbling(int ticks) {
        tumbleTicks = ticks;
        dataTracker.set(TUMBLING, true);
        setAiDisabled(true);
    }

    private void finishTumbling() {
        tumbleTicks = 0;
        spin = 0;
        dataTracker.set(ROLL, restRoll);
        dataTracker.set(TUMBLING, false);
        setAiDisabled(false);
    }

    private static UUID ownerOf(LivingEntity entity) {
        if (entity instanceof GhostFragmentEntity fragment) return fragment.ownerId;
        if (entity instanceof PlayerGhostEntity ghost && ghost.isServantMode()) return ghost.getMasterUuid();
        if (entity instanceof GhostChildEntity child) return child.getMasterUuid();
        if (entity instanceof GhostSlaveEntity slave && slave.getMaster() != null) return slave.getMaster().getUuid();
        if (entity instanceof GhostDreamEntity dream && dream.getOwner() != null) return dream.getOwner().getUuid();
        return null;
    }

    public UUID fragmentOwnerId() {
        return ownerId;
    }

    private boolean isAlly(LivingEntity other) {
        if (other == this || isTeammate(other)) return true;
        if (other instanceof GhostFragmentEntity fragment && !appearance().isEmpty() && !fragment.appearance().isEmpty()
                && appearance().getLong("Seed") == fragment.appearance().getLong("Seed")) return true;
        if (ownerId == null) return false;
        if (ownerId.equals(other.getUuid()) || ownerId.equals(ownerOf(other))) return true;
        return getWorld() instanceof ServerWorld world && world.getEntity(ownerId) instanceof LivingEntity owner && owner.isTeammate(other);
    }

    @Override
    public boolean canTarget(LivingEntity other) {
        if (!canFight() || isAlly(other)) return false;
        if (other instanceof PlayerEntity player) {
            return !unknownOwner && player.canTakeDamage() && !GhostFragmentRules.isProtected(player);
        }
        return super.canTarget(other);
    }

    @Override
    public boolean isTargetValid(LivingEntity target) {
        return target != null && canTarget(target) && super.isTargetValid(target);
    }

    @Override
    protected void executeAttack(GhostEntity target) {
        executeAttack((LivingEntity) target);
    }

    @Override
    protected void executeAttack(LivingEntity target) {
        if (isTargetValid(target)) setTarget(target);
    }

    private boolean isWild() {
        return ownerId == null && !unknownOwner;
    }

    public boolean inheritedKillingRulesEnabled() {
        return isWild() && rules.enabled() && rules.hasAssignedRules();
    }

    public boolean canUseInheritedRules() {
        return inheritedKillingRulesEnabled() && canFight();
    }

    public boolean matchesCrossedRule(Identifier type, PlayerEntity player) {
        return canUseInheritedRules() && canTarget(player) && rules.matchesCrossedRule(this, type, player);
    }

    public long ruleUnlockSecondsRemaining() {
        return Math.max(0, (rulesUnlockAt - getWorld().getTime() + 19) / 20);
    }

    private boolean canFight() {
        return isAlive() && getWorld().getTime() >= rulesUnlockAt && !isDeadlocked() && !isSuppressed()
                && !isTumbling() && !isAiDisabled();
    }

    public boolean isInheritedRuleReady() {
        return rules.isReady(getWorld().getTime());
    }

    public boolean hasNativeKillingPredicate() {
        return rules.hasNativePredicate(this, appearance().getString("Type"));
    }

    private boolean isHuntTarget(LivingEntity other) {
        if (!canTarget(other) || (isWild() && other instanceof PlayerEntity)) return false;
        if (other.getUuid().equals(originalTargetId)) return true;
        if (canUseInheritedRules() && rules.matchesLiving(this, other)) return true;
        if (ownerId != null && getWorld() instanceof ServerWorld world && world.getEntity(ownerId) instanceof LivingEntity owner) {
            if (other == owner.getAttacker() || other == owner.getAttacking()) return true;
        }
        if (ownerId != null || unknownOwner) return other instanceof HostileEntity && !(other instanceof GhostSlaveEntity);
        return false;
    }

    private void tickKillingRules(ServerWorld world) {
        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || !canTarget(target))) {
            setTarget(null);
            target = null;
        }
        if (!isWild()) return;
        if (target instanceof PlayerEntity) {
            if (rulePursuitTicks > 0 && --rulePursuitTicks > 0 && rules.canContinueCrossedPursuit(crossedPursuit)) return;
            setTarget(null);
            rulePursuitTicks = 0;
            crossedPursuit = null;
            getNavigation().stop();
            target = null;
        }
        if (target != null || !inheritedKillingRulesEnabled()) return;
        if (ruleCooldown > 0) {
            ruleCooldown--;
            return;
        }
        rules.beforeScan(this, world);
        double range = rules.prepare(this, appearance().getString("Type"));
        for (PlayerEntity player : world.getPlayers()) {
            if (!player.isAlive() || !canTarget(player)) continue;
            var attack = rules.match(this, player, range > 0 && squaredDistanceTo(player) <= range * range);
            if (attack.pursues()) {
                pursueRuleTarget(player, attack.crossedType());
                return;
            }
            if (attack == GhostFragmentRules.Attack.HIT) {
                ruleCooldown = 20;
                return;
            }
        }
    }

    private void pursueRuleTarget(PlayerEntity player, Identifier crossedType) {
        setTarget(player);
        rulePursuitTicks = MAX_RULE_PURSUIT_TICKS;
        crossedPursuit = crossedType;
        rules.resetModules();
    }

    public float roll(float tickDelta) {
        return MathHelper.lerpAngleDegrees(tickDelta, previousRoll, dataTracker.get(ROLL));
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> key) {
        super.onTrackedDataSet(key);
        if (APPEARANCE.equals(key)) {
            calculateDimensions();
            NbtCompound appearance = appearance();
            Vec3d normal = GhostCut.fromAppearance(appearance).normal();
            float rotation = (float) Math.toDegrees(Math.atan2(normal.horizontalLength(), normal.y));
            restRoll = GhostCut.isExplicit(appearance) || appearance.getBoolean("Anatomical")
                    ? 0 : rotation - (appearance.getBoolean("Positive") ? 180 : 0);
        }
    }

    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        NbtCompound appearance = appearance();
        float width = appearance.getFloat("Width");
        float height = appearance.getFloat("Height");
        return width > 0 && height > 0 ? EntityDimensions.fixed(width, height) : super.getDimensions(pose);
    }

    @Override
    public void travel(Vec3d input) {
        if (!isTumbling()) super.travel(input);
    }

    @Override public boolean isPushable() { return isAlive(); }

    @Override public boolean handleFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override
    public void tick() {
        float roll = dataTracker.get(ROLL);
        if (!getWorld().isClient()) previousRoll = roll;
        if (getWorld() instanceof ServerWorld world && isAlive()) {
            rules.bind(this, goalSelector);
            tickRecovery(world);
            if (canFight()) {
                if (isWild() && rules.enabled()) GhostModuleDispatcher.tickInherited(GhostModules.of(this));
                tickKillingRules(world);
            } else {
                setTarget(null);
                rulePursuitTicks = 0;
                crossedPursuit = null;
                if ((isDeadlocked() || isSuppressed()) && world.getTime() < rejoinAfter) getNavigation().stop();
            }
        }
        super.tick();
        if (getWorld().isClient()) {
            previousRoll = MathHelper.lerpAngleDegrees(0.55f, previousRoll, dataTracker.get(ROLL));
            return;
        }
        if (!isAlive() || !isTumbling()) return;

        Vec3d before = getPos();
        Vec3d motion = getVelocity().add(0, hasNoGravity() ? 0 : -0.065, 0);
        move(MovementType.SELF, motion);
        Vec3d moved = getPos().subtract(before);
        boolean ground = isOnGround();
        boolean hitWall = horizontalCollision;
        double friction = ground ? 0.58 : 0.98;
        setVelocity(collided(motion.x, moved.x) ? -motion.x * 0.28 : motion.x * friction,
                verticalCollision ? (ground && motion.y < -0.18 ? -motion.y * 0.34 : 0) : motion.y * 0.98,
                collided(motion.z, moved.z) ? -motion.z * 0.28 : motion.z * friction);
        if (hitWall) spin *= -0.65f;
        spin *= ground ? 0.63f : 0.985f;
        if (Math.abs(spin) < 0.08f) spin = 0;
        float nextRoll = MathHelper.wrapDegrees(roll + spin);
        if (ground && getVelocity().lengthSquared() < 0.0025) {
            float turn = MathHelper.wrapDegrees(restRoll - nextRoll);
            nextRoll = Math.abs(turn) < 0.08f ? restRoll : MathHelper.wrapDegrees(nextRoll + turn * 0.20f);
        }
        if (nextRoll != roll) dataTracker.set(ROLL, nextRoll);
        if (getVelocity().lengthSquared() < 0.00005) setVelocity(Vec3d.ZERO);
        if (--tumbleTicks <= 0 || (ground && getVelocity().equals(Vec3d.ZERO) && spin == 0
                && Math.abs(MathHelper.wrapDegrees(restRoll - nextRoll)) < 1)) {
            finishTumbling();
        }
    }

    private void tickRecovery(ServerWorld world) {
        int capacity = getMaxSpiritualStrength();
        int spirit = getSpiritualStrength();
        if (capacity <= 0 || isSuppressed()) return;
        if (spirit == 0 && !isDeadlocked()) setDeadlocked(true);
        if (spirit < capacity && getRecoveryFactor() > 0 && world.getTime() % 20 == 0) {
            setSpiritualStrength(Math.min(capacity, spirit + Math.max(1, (int) (getRecoveryFactor() * 10))));
        }
        if (isDeadlocked() && getSpiritualStrength() > capacity * 0.2F) setDeadlocked(false);
    }

    private static boolean collided(double requested, double actual) {
        return Math.abs(requested - actual) > 1.0e-5;
    }

    @Override
    public void pushAwayFrom(Entity other) {
        if (!(other instanceof GhostFragmentEntity) && age > 5) super.pushAwayFrom(other);
    }

    @Override
    public boolean tryAttack(Entity target) {
        if (getWorld().isClient() || !(target instanceof LivingEntity living)
                || !canTarget(living) || !getVisibilityCache().canSee(living)) {
            return false;
        }
        int spiritualDamage = getSpiritualDamage();
        if (living instanceof PlayerEntity player && isWild()) {
            if (player != getTarget() || rulePursuitTicks <= 0 || !rules.canContinueCrossedPursuit(crossedPursuit)) return false;
            if (!(canUseInheritedRules() && rules.strikePlayer(this, player, crossedPursuit)) && !hitPlayer(player)) return false;
            setTarget(null);
            rulePursuitTicks = 0;
            crossedPursuit = null;
            ruleCooldown = 20;
            return true;
        }
        if (living instanceof PlayerEntity player) return hitPlayer(player);
        if (spiritualDamage <= 0 && getMaxSpiritualStrength() <= 0) return hitWithNormalAttack(living);
        if (spiritualDamage <= 0) return false;
        DamageSource source = getDamageSources().create(ModDamageSources.GHOST, this);
        if (living instanceof GhostEntity ghost && ghost.getMaxSpiritualStrength() > 0) {
            if (ghost.isSuppressed() || ghost.isDeadlocked() || ghost.getSpiritualStrength() <= 0) return false;
            int previousSpirit = ghost.getSpiritualStrength();
            ghost.damage(source, spiritualDamage);
            return ghost.getSpiritualStrength() < previousSpirit;
        }
        return living.damage(source, spiritualDamage);
    }

    private boolean hitPlayer(PlayerEntity player) {
        int spiritualDamage = getSpiritualDamage();
        if (spiritualDamage <= 0 && getMaxSpiritualStrength() <= 0) return hitWithNormalAttack(player);
        if (spiritualDamage <= 0) return false;
        DamageSource source = getDamageSources().create(ModDamageSources.GHOST, this);
        return PlayerEvents.handleSpiritDamage(player, spiritualDamage, spiritualDamage, source) > 0;
    }

    private boolean hitWithNormalAttack(LivingEntity target) {
        return target.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE));
    }

    @Override
    public void setHealth(float health) {
        if (health <= 0.0F && !getWorld().isClient() && isAlive()) {
            health = Math.min(getHealth(), 1.0F);
        }
        super.setHealth(health);
    }

    @Override
    public void handleSkillSpiritDamage(ServerPlayerEntity player, float amount) {
        if (getMaxSpiritualStrength() > 0) {
            int previousSpirit = getSpiritualStrength();
            super.handleSkillSpiritDamage(player, amount);
            if (!getWorld().isClient() && amount > 0) retaliate(player, getSpiritualStrength() < previousSpirit);
        } else {
            damage(getDamageSources().create(ModDamageSources.GHOST, player), amount);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient() || !isAlive() || isInvulnerableTo(source) || amount <= 0) return false;
        if (source.isOf(DamageTypes.GENERIC_KILL) || source.isOf(DamageTypes.OUT_OF_WORLD)) {
            discard();
            return true;
        }
        if (isWild() && rules.enabled() && canFight()
                && (!(source.getAttacker() instanceof PlayerEntity player) || canTarget(player))) {
            rules.bind(this, goalSelector);
            GhostModuleDispatcher.damaged(GhostModules.of(this), source, amount);
        }
        int previousSpirit = getSpiritualStrength();
        if (getMaxSpiritualStrength() > 0 && source.isOf(ModDamageSources.GHOST) && source.getAttacker() == null) {
            boolean processing = ModEvents.processingSpiritDamage.getAndSet(true);
            try {
                return super.damage(source, amount) || getSpiritualStrength() < previousSpirit;
            } finally {
                ModEvents.processingSpiritDamage.set(processing);
            }
        }
        float previousHealth = getHealth();
        boolean damaged = super.damage(source, amount);
        if (source.getAttacker() instanceof LivingEntity attacker) {
            retaliate(attacker, getSpiritualStrength() < previousSpirit || getHealth() < previousHealth);
        }
        return damaged;
    }

    private void retaliate(LivingEntity attacker, boolean hurt) {
        if (!isTargetValid(attacker)) return;
        if (attacker instanceof PlayerEntity player && isWild()) {
            var attack = GhostFragmentRules.Attack.NONE;
            if (canUseInheritedRules()) {
                rules.bind(this, goalSelector);
                attack = rules.attackedBy(this, player);
            }
            if (attack.pursues()) pursueRuleTarget(player, attack.crossedType());
            else if (hurt) pursueRuleTarget(player, null);
        } else if (hurt) {
            setTarget(attacker);
        }
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.put("Fragment", appearance().copy());
        nbt.put("FragmentRules", rules.writeNbt());
        if (partnerId != null) nbt.putUuid("FragmentPartner", partnerId);
        if (rulesUnlockAt >= 0) nbt.putLong("FragmentRulesUnlockAt", rulesUnlockAt);
        if (rejoinAfter >= 0) nbt.putLong("FragmentRejoinAfter", rejoinAfter);
        if (!originalSnapshot.isEmpty()) nbt.put("FragmentOrigin", originalSnapshot.copy());
        nbt.putFloat("FragmentRoll", dataTracker.get(ROLL));
        nbt.putFloat("FragmentSpin", spin);
        nbt.putInt("FragmentTumbleTicks", tumbleTicks);
        if (ownerId != null) nbt.putUuid("FragmentOwner", ownerId);
        if (originalTargetId != null) nbt.putUuid("FragmentOriginalTarget", originalTargetId);
        if (unknownOwner) nbt.putBoolean("FragmentUnknownOwner", true);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (isAlive() && deathTime > 0) deathTime = 0;
        dataTracker.set(APPEARANCE, nbt.getCompound("Fragment"));
        NbtCompound snapshot = nbt.getCompound("FragmentRules").copy();
        if (!snapshot.contains("Modules") && nbt.contains("SmfsAddonModules")) {
            snapshot.put("Modules", nbt.getCompound("SmfsAddonModules"));
        }
        rules.readNbt(this, snapshot);
        partnerId = nbt.containsUuid("FragmentPartner") ? nbt.getUuid("FragmentPartner") : null;
        rulesUnlockAt = nbt.contains("FragmentRulesUnlockAt") ? nbt.getLong("FragmentRulesUnlockAt") : -1;
        rejoinAfter = nbt.contains("FragmentRejoinAfter") ? nbt.getLong("FragmentRejoinAfter") : -1;
        originalSnapshot = nbt.getCompound("FragmentOrigin").copy();
        rulePursuitTicks = 0;
        crossedPursuit = null;
        ruleCooldown = 0;
        previousRoll = nbt.getFloat("FragmentRoll");
        dataTracker.set(ROLL, previousRoll);
        spin = nbt.getFloat("FragmentSpin");
        ownerId = nbt.containsUuid("FragmentOwner") ? nbt.getUuid("FragmentOwner") : null;
        originalTargetId = nbt.containsUuid("FragmentOriginalTarget") ? nbt.getUuid("FragmentOriginalTarget") : null;
        unknownOwner = nbt.getBoolean("FragmentUnknownOwner");
        if (!nbt.contains("FragmentTumbleTicks")) {
            unknownOwner = switch (appearance().getString("Type")) {
                case "smfs:ghost_slave", "smfs:ghost_dream", "smfs:ghost_child", "smfs:player_ghost" -> true;
                default -> false;
            };
            setYaw(appearance().getFloat("BodyYaw"));
            prevBodyYaw = bodyYaw = getYaw();
            if (Math.abs(spin) > 0.08f) startTumbling(MAX_TUMBLE_TICKS);
            else finishTumbling();
        } else if (nbt.getInt("FragmentTumbleTicks") > 0) {
            startTumbling(nbt.getInt("FragmentTumbleTicks"));
        }
        if (!nbt.contains("RecoveryFactor")) {
            float recovery = originalSnapshot.contains("RecoveryFactor") ? originalSnapshot.getFloat("RecoveryFactor") : 0.2F;
            setRecoveryFactor(getMaxSpiritualStrength() > 0 ? recovery * fraction() : 0);
        }
    }
}
