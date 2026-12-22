package dev.reefmaw.client;

import dev.reefmaw.ReefmawMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ReefmawMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ReefmawClient {
    private ReefmawClient() {
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ReefmawMod.REEFMAW.get(), ReefmawRenderer::new);
        event.registerEntityRenderer(ReefmawMod.WATER_BALL.get(), WaterBallRenderer::new);
    }
}
