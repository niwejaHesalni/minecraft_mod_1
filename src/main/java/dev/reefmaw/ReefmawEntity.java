package dev.reefmaw;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.network.NetworkHooks;

public final class ReefmawEntity extends PathfinderMob {
    static final double ATTACK_RANGE = 100.0;
    private static final int CHARGE_TICKS = 24;
    private static final int SHOT_COOLDOWN = 65;
    private static final Vec3 MOUTH = new Vec3(-2.46, 9.85, -34.19);
    private static final EntityDataAccessor<Integer> CHARGE =
            SynchedEntityData.defineId(ReefmawEntity.class, EntityDataSerializers.INT);

    private final ServerBossEvent bossBar = new ServerBossEvent(
            getDisplayName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
    private final ReefmawPart[] parts;
    private Player quarry;
    private int cooldown;
    private double homeY = Double.NaN;
    private float jaw;
    private float previousJaw;

    public ReefmawEntity(EntityType<? extends ReefmawEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
        xpReward = 50;
        parts = new ReefmawPart[] {
                new ReefmawPart(this, -1.0, 11, -29, 8, 10),
                new ReefmawPart(this, 0, 11, -23, 6, 6),
                new ReefmawPart(this, 0, 7, -19, 6, 8),
                new ReefmawPart(this, 0, 1, -24, 6, 8),
                new ReefmawPart(this, 0, -3, -20, 8, 6),
                new ReefmawPart(this, 0, -3, -13, 8, 7),
                new ReefmawPart(this, 0, 2, -9, 7, 9),
                new ReefmawPart(this, 0, 6, -3, 8, 7),
                new ReefmawPart(this, 0, 2, 2, 7, 10),
                new ReefmawPart(this, 0, -1, 7, 6, 8),
                new ReefmawPart(this, 0, 3, 12, 6, 7),
                new ReefmawPart(this, 0, 0, 17, 6, 7),
                new ReefmawPart(this, 0, 0, 22, 5, 7),
                new ReefmawPart(this, 0, 4, 26, 5, 8),
                new ReefmawPart(this, 0, 8, 27, 5, 7)
        };
        // Reserve a contiguous span so child IDs derive from the synchronized parent ID.
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.20)
                .add(Attributes.FOLLOW_RANGE, ATTACK_RANGE)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(CHARGE, 0);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) {
            for (int i = 0; i < parts.length; i++) {
                parts[i].setId(id + i + 1);
            }
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    @Override
    public void tick() {
        super.tick();
        for (ReefmawPart part : parts) {
            part.followParent();
        }

        if (level().isClientSide) {
            previousJaw = jaw;
            float wanted = entityData.get(CHARGE) > 0 ? 1.0F : 0.0F;
            jaw = Mth.lerp(0.23F, jaw, wanted);
        } else {
            bossBar.setProgress(getHealth() / getMaxHealth());
        }
    }

    @Override
    protected void customServerAiStep() {
        if (Double.isNaN(homeY)) {
            homeY = getY();
        }
        if (tickCount % 10 == 1 || (quarry != null && !isEligible(quarry))) {
            quarry = findPlayer();
        }
        if (cooldown > 0) {
            cooldown--;
        }
        steer();
        tickAttack();
    }

    private Player findPlayer() {
        Player nearest = null;
        double best = ATTACK_RANGE * ATTACK_RANGE;
        Vec3 mouth = mouthPosition();
        for (Player player : level().players()) {
            double distance = mouth.distanceToSqr(player.getEyePosition());
            if (distance <= best && isEligible(player)) {
                nearest = player;
                best = distance;
            }
        }
        return nearest;
    }

    boolean isEligible(Player player) {
        return player != null && player.isAlive() && !player.isCreative() && !player.isSpectator()
                && player.level() == level() && !isAlliedTo(player)
                && mouthPosition().distanceToSqr(player.getEyePosition()) <= ATTACK_RANGE * ATTACK_RANGE;
    }

    private void steer() {
        // Surface swimmers show the whole silhouette. A submerged target can draw it deeper.
        double surfaceCycle = homeY - 3.0 + 3.0 * Math.cos(tickCount * 0.035);
        double goalY = quarry != null && quarry.isUnderWater()
                ? Math.min(surfaceCycle, quarry.getY() - 8.0) : surfaceCycle;
        Vec3 horizontal = Vec3.ZERO;
        if (quarry != null) {
            Vec3 toPlayer = quarry.position().subtract(position());
            double distance = toPlayer.horizontalDistance();
            if (distance > 41.0 || (distance > 0.1 && distance < 29.0)) {
                double speed = getAttributeValue(Attributes.MOVEMENT_SPEED);
                horizontal = new Vec3(toPlayer.x, 0, toPlayer.z).normalize()
                        .scale(distance > 41.0 ? speed : -speed * 0.6);
            }
            if (toPlayer.horizontalDistanceSqr() > 20.0 * 20.0 && entityData.get(CHARGE) == 0) {
                float wantedYaw = (float) Math.toDegrees(Math.atan2(toPlayer.x, -toPlayer.z));
                float facing = Mth.approachDegrees(getYRot(), wantedYaw, 1.6F);
                setYRot(facing);
                setYBodyRot(facing);
                setYHeadRot(facing);
            }
        } else {
            horizontal = new Vec3(0, 0, -0.09).yRot(-getYRot() * Mth.DEG_TO_RAD);
            if (!waterUnder(position().add(horizontal.scale(8)))) {
                horizontal = Vec3.ZERO;
                setYRot(Mth.wrapDegrees(getYRot() + 1.0F));
            }
        }

        Vec3 requested = horizontal.add(0, Mth.clamp((goalY - getY()) * 0.05, -0.24, 0.18), 0);
        if (!waterUnder(position().add(requested.scale(5)))) {
            requested = Vec3.ZERO;
        }
        setDeltaMovement(getDeltaMovement().lerp(requested, 0.18));
    }

    private boolean waterUnder(Vec3 point) {
        BlockPos pos = BlockPos.containing(point);
        return level().getFluidState(pos).is(FluidTags.WATER)
                || level().getFluidState(pos.below()).is(FluidTags.WATER)
                || level().getFluidState(pos.below(2)).is(FluidTags.WATER);
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public void travel(Vec3 input) {
        if (!level().isClientSide && isAlive()) {
            move(MoverType.SELF, getDeltaMovement());
        }
    }

    private void tickAttack() {
        int charge = entityData.get(CHARGE);
        if (!isEligible(quarry)) {
            cancelCharge(charge);
            return;
        }
        Vec3 mouth = mouthPosition();
        Vec3 aim = quarry.getEyePosition();
        if (level().clip(new ClipContext(mouth, aim, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) {
            cancelCharge(charge);
            return;
        }

        if (charge > 0) {
            entityData.set(CHARGE, charge - 1);
            if (charge == 1) {
                Vec3 direction = aim.subtract(mouth).normalize();
                if (direction.lengthSqr() > 0.0) {
                    WaterBallEntity fire = new WaterBallEntity(ReefmawMod.WATER_BALL.get(), level());
                    fire.launch(this, mouth, direction);
                    level().addFreshEntity(fire);
                    cooldown = SHOT_COOLDOWN;
                }
            }
        } else if (cooldown == 0) {
            entityData.set(CHARGE, CHARGE_TICKS);
            level().playSound(null, mouth.x, mouth.y, mouth.z, ReefmawMod.ROAR.get(),
                    getSoundSource(), 6.0F, 0.95F + random.nextFloat() * 0.10F);
        }
    }

    private void cancelCharge(int charge) {
        if (charge > 0) {
            entityData.set(CHARGE, 0);
            cooldown = 16;
        }
    }

    Vec3 localToWorld(Vec3 local) {
        return position().add(local.yRot(-getYRot() * Mth.DEG_TO_RAD));
    }

    Vec3 mouthPosition() {
        return localToWorld(MOUTH);
    }

    public float jawOpening(float partialTick) {
        return Mth.lerp(partialTick, previousJaw, jaw);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ReefmawMod.ROAR.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ReefmawMod.ROAR.get();
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossBar.removePlayer(player);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setNoGravity(true);
        if (tag.contains("HomeY")) {
            homeY = tag.getDouble("HomeY");
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (Double.isFinite(homeY)) {
            tag.putDouble("HomeY", homeY);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
