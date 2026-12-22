package dev.reefmaw;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ReefmawMod.ID)
public final class ReefmawCoasts {
    private static final int REGION_SIZE = 10_000;

    private ReefmawCoasts() {
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getDifficulty() == Difficulty.PEACEFUL
                || level.getGameTime() % 160 != 0) {
            return;
        }

        SpawnedRegions data = level.getDataStorage().computeIfAbsent(
                SpawnedRegions::load, SpawnedRegions::new, "reefmaw_coastal_spawns");
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) {
                trySpawn(level, player, data);
            }
        }
    }

    private static void trySpawn(ServerLevel level, ServerPlayer player, SpawnedRegions data) {
        int sea = level.getSeaLevel();
        BlockPos beach = findBeach(level, player.blockPosition(), sea);
        if (beach == null) {
            return;
        }
        // Select a position offshore and orient the whole body along the shoreline.
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8.0;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            BlockPos anchor = BlockPos.containing(beach.getX() + dx * 64, sea - 18, beach.getZ() + dz * 64);
            long key = region(anchor);
            if (data.spawned.contains(key) || !isDeepOcean(level, anchor)) {
                continue;
            }
            float yaw = (float) Math.toDegrees(Math.atan2(dz, dx));
            Vec3 center = Vec3.atCenterOf(anchor);
            Vec3 along = new Vec3(0, 0, 1).yRot(-yaw * ((float) Math.PI / 180));
            if (!isDeepOcean(level, BlockPos.containing(center.add(along.scale(42))))
                    || !isDeepOcean(level, BlockPos.containing(center.subtract(along.scale(36))))) {
                continue;
            }

            ReefmawEntity reefmaw = ReefmawMod.REEFMAW.get().create(level);
            if (reefmaw != null) {
                reefmaw.moveTo(center.x, center.y, center.z, yaw, 0.0F);
                if (level.addFreshEntity(reefmaw)) {
                    data.spawned.add(key);
                    data.setDirty();
                    return;
                }
            }
        }
    }

    private static BlockPos findBeach(ServerLevel level, BlockPos near, int sea) {
        BlockPos best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int x = -64; x <= 64; x += 8) {
            for (int z = -64; z <= 64; z += 8) {
                int distance = x*x + z*z;
                if (distance >= bestDistance) {
                    continue;
                }
                BlockPos probe = new BlockPos(near.getX()+x, sea, near.getZ()+z);
                if (!level.hasChunkAt(probe)) {
                    continue;
                }
                var biome = level.getBiome(probe);
                if (biome.is(Biomes.BEACH) || biome.is(Biomes.SNOWY_BEACH)
                        || biome.is(Biomes.STONY_SHORE)) {
                    best = probe;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    private static boolean isDeepOcean(ServerLevel level, BlockPos point) {
        if (!level.hasChunkAt(point) || !level.getBiome(point).is(BiomeTags.IS_OCEAN)) {
            return false;
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, point.getX(), point.getZ());
        return level.getFluidState(new BlockPos(point.getX(), top - 1, point.getZ())).is(FluidTags.WATER)
                && level.getFluidState(point).is(FluidTags.WATER)
                && level.getFluidState(point.below(4)).is(FluidTags.WATER);
    }

    private static long region(BlockPos pos) {
        return ChunkPos.asLong(Math.floorDiv(pos.getX(), REGION_SIZE), Math.floorDiv(pos.getZ(), REGION_SIZE));
    }

    private static final class SpawnedRegions extends SavedData {
        private final Set<Long> spawned = new HashSet<>();

        private static SpawnedRegions load(CompoundTag tag) {
            SpawnedRegions data = new SpawnedRegions();
            for (long key : tag.getLongArray("Spawned")) {
                data.spawned.add(key);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putLongArray("Spawned", spawned.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
    }
}
