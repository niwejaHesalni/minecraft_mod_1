package dev.reefmaw;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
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

    public static final RegistryObject<EntityType<ReefmawEntity>> REEFMAW =
            ENTITY_TYPES.register("reefmaw", () -> EntityType.Builder
                    .<ReefmawEntity>of(ReefmawEntity::new, MobCategory.MISC)
                    .sized(2.0F, 2.0F)
                    .fireImmune()
                    .clientTrackingRange(24)
                    .updateInterval(3)
                    .build(ID + ":reefmaw"));

    public ReefmawMod() {
        ENTITY_TYPES.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
