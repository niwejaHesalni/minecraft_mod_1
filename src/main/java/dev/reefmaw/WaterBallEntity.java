package dev.reefmaw;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

public final class WaterBallEntity extends Entity {
    public static final float RADIUS = 2.75F;
    private static final float DAMAGE = 6.0F;
    private static final double SPEED = 1.25;
    private static final int MAX_LIFE = 88;
    private UUID shooterId;
    private int age;

    public WaterBallEntity(EntityType<? extends WaterBallEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    void launch(ReefmawEntity shooter, Vec3 origin, Vec3 direction) {
        shooterId = shooter.getUUID();
        setPos(origin.x, origin.y, origin.z);
        setDeltaMovement(direction.scale(SPEED));
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 from = position();
        Vec3 end = from.add(getDeltaMovement());
        if (level() instanceof ServerLevel world) {
            Entity source = shooterId == null ? null : world.getEntity(shooterId);
            if (++age > MAX_LIFE || !(source instanceof ReefmawEntity shooter) || !shooter.isAlive()
                    || !world.hasChunkAt(BlockPos.containing(end))) {
                discard();
                return;
            }

            HitResult block = world.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this));
            Vec3 pathEnd = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
            Vec3 impact = pathEnd;
            Player victim = null;
            double nearest = Double.POSITIVE_INFINITY;
            AABB sweep = new AABB(from, pathEnd).inflate(RADIUS + 1.0);
            for (Player player : world.getEntitiesOfClass(Player.class, sweep, shooter::isEligible)) {
                AABB target = player.getBoundingBox().inflate(RADIUS);
                Vec3 contact = target.contains(from) ? from : target.clip(from, pathEnd).orElse(null);
                if (contact == null) {
                    continue;
                }
                double distance = contact.distanceToSqr(from);
                HitResult cover = world.clip(new ClipContext(contact, player.getEyePosition(),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                if (distance < nearest && cover.getType() == HitResult.Type.MISS) {
                    nearest = distance;
                    victim = player;
                    impact = contact;
                }
            }

            if (victim != null) {
                victim.hurt(damageSources().mobProjectile(this, shooter), DAMAGE);
                splash(world, impact);
                return;
            }
            if (block.getType() != HitResult.Type.MISS) {
                splash(world, impact);
                return;
            }
        } else if (tickCount % 2 == 0) {
            var particle = isInWater() ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH;
            for (int i = 0; i < 5; i++) {
                level().addParticle(particle, from.x + random.nextGaussian() * 0.9,
                        from.y + random.nextGaussian() * 0.9, from.z + random.nextGaussian() * 0.9,
                        0.0, 0.015, 0.0);
            }
        }
        setPos(end.x, end.y, end.z);
    }

    private void splash(ServerLevel level, Vec3 impact) {
        level.sendParticles(ParticleTypes.SPLASH, impact.x, impact.y, impact.z,
                65, 1.7, 1.2, 1.7, 0.19);
        level.sendParticles(ParticleTypes.BUBBLE, impact.x, impact.y, impact.z,
                30, 1.5, 1.0, 1.5, 0.05);
        level.playSound(null, impact.x, impact.y, impact.z,
                SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 2.8F, 0.62F);
        discard();
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
        shooterId = tag.hasUUID("Shooter") ? tag.getUUID("Shooter") : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
        if (shooterId != null) {
            tag.putUUID("Shooter", shooterId);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
