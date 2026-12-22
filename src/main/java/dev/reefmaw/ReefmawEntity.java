package dev.reefmaw;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.network.NetworkHooks;

public final class ReefmawEntity extends PathfinderMob {
    static final double ATTACK_RANGE = 50.0;
    private static final int CHARGE_TICKS = 24;
    private static final int SHOT_COOLDOWN = 65;
    private static final Vec3 MOUTH = new Vec3(-2.46, 9.85, -34.19);
    private static final Vec3 LOW_MOUTH = new Vec3(-2.46, 4.4, -46.9);
    private static final float REST_HEAD_YAW = 17.0F;
    private static final float MAX_HEAD_TURN = 33.0F;
    private static final double FIRE_CONE = 0.9510565163; // cos(18 degrees)
    private static final EntityDataAccessor<Integer> CHARGE =
            SynchedEntityData.defineId(ReefmawEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Boolean> SWIMMING_POSE =
            SynchedEntityData.defineId(ReefmawEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Boolean> DIVE =
            SynchedEntityData.defineId(ReefmawEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> HEAD_YAW =
            SynchedEntityData.defineId(ReefmawEntity.class, EntityDataSerializers.FLOAT);

    private final ReefmawStorm storm = new ReefmawStorm();
    private final ServerBossEvent bossBar = new ServerBossEvent(
            getDisplayName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
    private final ReefmawPart[] parts;
    private Player quarry;
    private int cooldown;
    private double surfaceY = Double.NaN;
    private BlockPos shoreline;
    private Vec3 patrol;
    private int waterSearchDelay;
    private int patrolDelay;
    private boolean poseInitialized;
    private float ground;
    private float previousGround;
    private float jaw;
    private float previousJaw;
    private float aimYaw;
    private float previousAimYaw;

    public ReefmawEntity(EntityType<? extends ReefmawEntity> type, Level level) {
        super(type, level);
        setNoGravity(false);
        getNavigation().setCanFloat(true);
        setPersistenceRequired();
        xpReward = 30;
        parts = ReefmawPart.createParts(this);
        // Reserve a contiguous span so child IDs derive from the synchronized parent ID.
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.FOLLOW_RANGE, ATTACK_RANGE)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(CHARGE, 0);
        entityData.define(SWIMMING_POSE, false);
        entityData.define(DIVE, false);
        entityData.define(HEAD_YAW, 0.0F);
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
        if (!level().isClientSide) {
            setNoGravity(supportedByWater());
        }
        super.tick();

        float targetPose = entityData.get(SWIMMING_POSE) ? (entityData.get(DIVE) ? 0.68F : 0.0F) : 1.0F;
        if (!poseInitialized) {
            ground = targetPose;
            poseInitialized = true;
        }
        previousGround = ground;
        ground = Mth.approach(ground, targetPose, 0.055F);
        previousAimYaw = aimYaw;
        aimYaw = level().isClientSide
                ? Mth.approach(aimYaw, entityData.get(HEAD_YAW), 2.1F) : entityData.get(HEAD_YAW);
        float phase = ReefmawMotion.time(level().getGameTime(), 0.0F);
        for (ReefmawPart part : parts) {
            part.followParent(phase, ground);
        }

        if (level().isClientSide) {
            previousJaw = jaw;
            float wanted = entityData.get(CHARGE) > 0 ? 1.0F : 0.0F;
            jaw = Mth.lerp(0.23F, jaw, wanted);
        } else {
            bossBar.setProgress(getHealth() / getMaxHealth());
            if (level() instanceof ServerLevel server && isAlive()) {
                storm.tick(server, this);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        boolean swimming = supportedByWater();
        boolean wasSwimming = entityData.get(SWIMMING_POSE);
        entityData.set(SWIMMING_POSE, swimming);
        if (!swimming) {
            entityData.set(DIVE, false);
            entityData.set(HEAD_YAW, 0.0F);
            quarry = null;
            cancelCharge(entityData.get(CHARGE));
            seekWater();
            return;
        }

        if (!wasSwimming) {
            getNavigation().stop();
            getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0.0);
            shoreline = null;
            patrol = null;
            surfaceY = Double.NaN;
        }
        if (quarry == null || tickCount % 10 == 1 || !isEligible(quarry)) {
            quarry = findPlayer();
        }
        if (cooldown > 0) {
            cooldown--;
        }
        swim();
        aimHead();
        tickAttack();
    }

    private void seekWater() {
        if (!onGround() && !isInLava()) {
            return; // Falling uses the normal Minecraft gravity and collision rules.
        }
        if (--waterSearchDelay <= 0) {
            shoreline = closestShoreline();
            waterSearchDelay = 40;
            if (shoreline != null) {
                if (!getNavigation().moveTo(shoreline.getX() + 0.5, shoreline.getY(),
                        shoreline.getZ() + 0.5, 1.35)) {
                    getNavigation().stop();
                }
            } else if (getNavigation().isDone()) {
                double angle = random.nextDouble() * Math.PI * 2;
                getNavigation().moveTo(getX() + Math.cos(angle) * 12, getY(),
                        getZ() + Math.sin(angle) * 12, 1.0);
            }
        }
        if (shoreline != null && getNavigation().isDone()) {
            // The final block can be water, which a ground navigator may reject.
            getMoveControl().setWantedPosition(shoreline.getX() + 0.5, shoreline.getY(),
                    shoreline.getZ() + 0.5, 1.15);
        } else if (shoreline == null && getNavigation().isDone()) {
            // Continue exploring loaded terrain when a scan finds no shoreline.
            Vec3 forward = new Vec3(0, 0, 8).yRot(-getYRot() * Mth.DEG_TO_RAD);
            getMoveControl().setWantedPosition(getX() + forward.x, getY(), getZ() + forward.z, 1.0);
        }

        Vec3 movement = getDeltaMovement();
        if (movement.horizontalDistanceSqr() > 0.0003) {
            face(movement, 5.0F);
        }
    }

    private BlockPos closestShoreline() {
        BlockPos near = searchWater(12, 1);
        return near != null ? near : searchWater(80, 4);
    }

    private BlockPos searchWater(int radius, int stride) {
        BlockPos chosen = null;
        double best = Double.POSITIVE_INFINITY;
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx += stride) {
            for (int dz = -radius; dz <= radius; dz += stride) {
                int distance = dx * dx + dz * dz;
                if (distance > radius * radius || distance >= best) {
                    continue;
                }
                int x = getBlockX() + dx;
                int z = getBlockZ() + dz;
                if (!level().hasChunkAt(probe.set(x, getBlockY(), z))) {
                    continue;
                }
                int top = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                probe.set(x, top, z);
                if (!level().getFluidState(probe).is(FluidTags.WATER)) {
                    continue;
                }
                double dy = top - getY();
                double score = distance + dy * dy * 2.0;
                if (score < best) {
                    best = score;
                    chosen = probe.immutable();
                }
            }
        }
        return chosen;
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

    private void swim() {
        int surface = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                getBlockX(), getBlockZ());
        if (level().getFluidState(BlockPos.containing(getX(), surface - 1, getZ())).is(FluidTags.WATER)) {
            surfaceY = surface;
        } else if (Double.isNaN(surfaceY)) {
            surfaceY = getY() + 2.0;
        }

        // It spends most of its patrol below the surface and rises for short passes.
        long cycle = (tickCount + (long) (getId() & 63)) % 440;
        double rise = cycle < 275 ? 0.0 : Math.sin(Math.PI * (cycle - 275) / 165.0);
        double goalY = surfaceY - 19.0 + rise * 17.0;
        Vec3 horizontal;
        double speed = getAttributeValue(Attributes.MOVEMENT_SPEED);
        if (quarry != null) {
            Vec3 difference = quarry.position().subtract(position());
            double distance = difference.horizontalDistance();
            Vec3 heading = new Vec3(difference.x, 0, difference.z).normalize();
            if (distance > 40.0) {
                horizontal = heading.scale(speed * 1.30);
            } else if (distance < 28.0) {
                horizontal = heading.scale(-speed * 0.85);
            } else {
                horizontal = new Vec3(-heading.z, 0, heading.x).scale(speed * 0.65);
            }
            if (distance > 5.0) {
                face(difference, 2.35F);
            }
            goalY = quarry.isUnderWater() ? Math.min(surfaceY - 6.0, quarry.getY() - 10.0)
                    : surfaceY - 3.2;
        } else {
            horizontal = patrolHeading().scale(speed * 0.72);
            if (horizontal.horizontalDistanceSqr() > 0.0001) {
                face(horizontal, 1.5F);
            }
        }

        entityData.set(DIVE, surfaceY - getY() > 13.0);
        double vertical = Mth.clamp((goalY - getY()) * 0.062, -0.30, 0.29);
        Vec3 motion = horizontal.add(0, vertical, 0);
        Vec3 next = position().add(motion.scale(7));
        int currentCoast = oceanFootprint(position(), getYRot(), entityData.get(HEAD_YAW));
        if (!isWetAt(next) || oceanFootprint(next, getYRot(), entityData.get(HEAD_YAW)) < currentCoast) {
            Vec3 side = new Vec3(-horizontal.z, vertical, horizontal.x);
            Vec3 left = position().add(side.scale(7));
            Vec3 right = position().add(-side.x * 7, side.y * 7, -side.z * 7);
            if (isWetAt(left) && oceanFootprint(left, getYRot(), entityData.get(HEAD_YAW)) >= currentCoast) {
                motion = side;
            } else if (isWetAt(right) && oceanFootprint(right, getYRot(), entityData.get(HEAD_YAW)) >= currentCoast) {
                motion = new Vec3(-side.x, side.y, -side.z);
            } else {
                motion = isWetAt(position().add(0, vertical * 4, 0))
                        ? new Vec3(0, vertical, 0) : Vec3.ZERO;
            }
            patrol = null;
        }

        Vec3 blended = getDeltaMovement().lerp(motion, 0.26);
        Vec3 immediate = position().add(blended);
        setDeltaMovement(isWetAt(immediate)
                && oceanFootprint(immediate, getYRot(), entityData.get(HEAD_YAW)) >= currentCoast
                ? blended : Vec3.ZERO);
    }

    private Vec3 patrolHeading() {
        if (--patrolDelay <= 0 || patrol == null || patrol.distanceToSqr(position()) < 9.0) {
            patrol = null;
            patrolDelay = 90;
            for (int i = 0; i < 12; i++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double length = 12.0 + random.nextInt(25);
                Vec3 trial = new Vec3(Math.cos(angle) * length, 0, Math.sin(angle) * length);
                if (isWetAt(position().add(trial.scale(0.33)))
                        && isWetAt(position().add(trial.scale(0.67))) && isWetAt(position().add(trial))) {
                    patrol = position().add(trial);
                    break;
                }
            }
        }
        return patrol == null ? Vec3.ZERO
                : new Vec3(patrol.x - getX(), 0, patrol.z - getZ()).normalize();
    }

    private void face(Vec3 direction, float turnSpeed) {
        float wanted = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        float facing = Mth.approachDegrees(getYRot(), wanted, turnSpeed);
        if (supportedByWater() && oceanFootprint(position(), facing, entityData.get(HEAD_YAW))
                < oceanFootprint(position(), getYRot(), entityData.get(HEAD_YAW))) {
            return;
        }
        setYRot(facing);
        setYBodyRot(facing);
        setYHeadRot(facing);
    }

    private boolean supportedByWater() {
        return isInWater() || isWetAt(position());
    }

    private boolean isWetAt(Vec3 point) {
        BlockPos pos = BlockPos.containing(point.x, point.y - 0.22, point.z);
        return level().hasChunkAt(pos) && level().getFluidState(pos).is(FluidTags.WATER);
    }

    private boolean openWaterColumn(Vec3 point) {
        BlockPos pos = BlockPos.containing(point);
        if (!level().hasChunkAt(pos)) {
            return false;
        }
        int wetTop = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - 1;
        return level().getFluidState(new BlockPos(pos.getX(), wetTop, pos.getZ())).is(FluidTags.WATER);
    }

    private int oceanFootprint(Vec3 base, float bodyYaw, float headYaw) {
        float rotation = (180.0F - bodyYaw) * Mth.DEG_TO_RAD;
        Vec3 nose = base.add(posedMouth(headYaw).yRot(rotation));
        Vec3 tail = base.add(new Vec3(0, 0, 29 + 11 * ground).yRot(rotation));
        Vec3 side = new Vec3(3, 0, 0).yRot(rotation);
        int head = openWaterColumn(nose) && openWaterColumn(nose.add(side))
                && openWaterColumn(nose.subtract(side)) ? 2 : 0;
        return head + (openWaterColumn(tail) ? 1 : 0);
    }

    private void aimHead() {
        float current = entityData.get(HEAD_YAW);
        float desired = 0.0F;
        if (quarry != null) {
            Vec3 pivot = localToWorld(ReefmawMotion.headPivot(ground));
            Vec3 target = quarry.getEyePosition().subtract(pivot)
                    .yRot(-(180.0F - getYRot()) * Mth.DEG_TO_RAD);
            float angle = (float) Math.toDegrees(Math.atan2(-target.x, -target.z));
            desired = Mth.clamp(Mth.wrapDegrees(angle - REST_HEAD_YAW), -MAX_HEAD_TURN, MAX_HEAD_TURN);
        }
        float next = Mth.approach(current, desired, 1.25F);
        if (oceanFootprint(position(), getYRot(), next)
                >= oceanFootprint(position(), getYRot(), current)) {
            entityData.set(HEAD_YAW, next);
        }
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public void travel(Vec3 input) {
        if (!supportedByWater()) {
            super.travel(input);
        } else if (!level().isClientSide && isAlive()) {
            move(MoverType.SELF, getDeltaMovement());
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL)) {
            return super.hurt(source, amount);
        }
        if (!source.is(DamageTypes.PLAYER_ATTACK) || !(source.getEntity() instanceof Player player)
                || source.getDirectEntity() != player || !(player.getMainHandItem().getItem() instanceof SwordItem)) {
            return false;
        }
        boolean applied = super.hurt(source, amount);
        if (applied && supportedByWater() && level() instanceof ServerLevel server) {
            storm.begin(server, this);
        }
        return applied;
    }

    private void tickAttack() {
        int charge = entityData.get(CHARGE);
        if (!isEligible(quarry)) {
            cancelCharge(charge);
            return;
        }
        Vec3 mouth = mouthPosition();
        Vec3 aim = quarry.getEyePosition();
        Vec3 delta = aim.subtract(mouth);
        Vec3 targetHeading = new Vec3(delta.x, 0, delta.z).normalize();
        Vec3 headFront = new Vec3(0, 0, -1).yRot(
                (180.0F - getYRot() + REST_HEAD_YAW + entityData.get(HEAD_YAW)) * Mth.DEG_TO_RAD);
        if (targetHeading.dot(headFront) < FIRE_CONE || !openWaterColumn(mouth)
                || oceanFootprint(position(), getYRot(), entityData.get(HEAD_YAW)) < 2
                || level().clip(new ClipContext(mouth, aim, ClipContext.Block.COLLIDER,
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
        return position().add(local.yRot((180.0F - getYRot()) * Mth.DEG_TO_RAD));
    }

    private Vec3 posedMouth(float headYaw) {
        float time = ReefmawMotion.time(level().getGameTime(), 0.0F);
        Vec3 mouth = MOUTH.lerp(LOW_MOUTH, ground);
        float z = (float) mouth.z;
        mouth = mouth.add(ReefmawMotion.sway(z, time, ground), ReefmawMotion.lift(z, time, ground), 0);
        return ReefmawMotion.turnHead(mouth, ground, headYaw);
    }

    Vec3 mouthPosition() {
        return localToWorld(posedMouth(entityData.get(HEAD_YAW)));
    }

    public float headTurn(float partialTick) {
        return Mth.lerp(partialTick, previousAimYaw, aimYaw);
    }

    public float groundBlend(float partialTick) {
        return Mth.lerp(partialTick, previousGround, ground);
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
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
