package dev.reefmaw;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

final class ReefmawStorm {
    private static final int DURATION = 95;
    private int ticks;

    void begin(ServerLevel level, ReefmawEntity creature) {
        if (ticks > 0) {
            return;
        }
        ticks = DURATION;
        Vec3 head = surface(level, creature.mouthPosition());
        if (head == null) {
            head = surface(level, creature.position());
        }
        if (head != null) {
            strike(level, head);
            level.playSound(null, head.x, head.y, head.z, SoundEvents.GENERIC_EXPLODE,
                    SoundSource.HOSTILE, 3.0F, 0.62F);
            level.playSound(null, head.x, head.y, head.z, ReefmawMod.ROAR.get(),
                    SoundSource.HOSTILE, 5.0F, 0.74F);
        }
    }

    void tick(ServerLevel level, ReefmawEntity creature) {
        if (ticks <= 0 || --ticks % 4 != 0) {
            return;
        }
        Vec3 head = creature.mouthPosition();
        for (int i = 0; i < 8; i++) {
            double angle = (i * Math.PI / 4.0) + (DURATION - ticks) * 0.22;
            double radius = 6.0 + (DURATION - ticks) * 0.23;
            Vec3 center = i % 2 == 0 ? head : creature.position();
            Vec3 sample = surface(level, center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
            if (sample != null) {
                level.sendParticles(ParticleTypes.SPLASH, sample.x, sample.y + 0.3, sample.z,
                        17, 1.5, 0.55, 1.5, 0.34);
                level.sendParticles(ParticleTypes.CLOUD, sample.x, sample.y + 0.12, sample.z,
                        3, 0.9, 0.15, 0.9, 0.10);
                if (i == 0 && ticks == 40) {
                    strike(level, sample);
                }
            }
        }
    }

    private static void strike(ServerLevel level, Vec3 point) {
        var lightning = EntityType.LIGHTNING_BOLT.create(level);
        if (lightning != null) {
            lightning.moveTo(point.x, point.y, point.z, 0, 0);
            lightning.setVisualOnly(true);
            level.addFreshEntity(lightning);
        }
    }

    private static Vec3 surface(ServerLevel level, Vec3 point) {
        BlockPos pos = BlockPos.containing(point);
        if (!level.hasChunkAt(pos)) {
            return null;
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        return level.getFluidState(new BlockPos(pos.getX(), top - 1, pos.getZ())).is(FluidTags.WATER)
                ? new Vec3(point.x, top, point.z) : null;
    }
}
