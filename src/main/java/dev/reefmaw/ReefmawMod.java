package dev.reefmaw;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(ReefmawMod.ID)
public final class ReefmawMod {
    public static final String ID = "reefmaw";

    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);

    public static final RegistryObject<EntityType<ReefmawEntity>> REEFMAW =
            ENTITY_TYPES.register("reefmaw", () -> EntityType.Builder
                    .<ReefmawEntity>of(ReefmawEntity::new, MobCategory.MONSTER)
                    .sized(2.0F, 2.0F)
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build(ID + ":reefmaw"));

    public static final RegistryObject<EntityType<WaterBallEntity>> WATER_BALL =
            ENTITY_TYPES.register("water_ball", () -> EntityType.Builder
                    .<WaterBallEntity>of(WaterBallEntity::new, MobCategory.MISC)
                    .sized(5.5F, 5.5F)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .build(ID + ":water_ball"));

    public static final RegistryObject<SoundEvent> ROAR = SOUNDS.register("roar",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ID, "roar")));

    public ReefmawMod() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITY_TYPES.register(bus);
        SOUNDS.register(bus);
        bus.addListener(this::registerAttributes);
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(REEFMAW.get(), ReefmawEntity.attributes().build());
    }
}
