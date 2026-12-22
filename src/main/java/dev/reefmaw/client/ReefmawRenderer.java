package dev.reefmaw.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.reefmaw.ReefmawEntity;
import dev.reefmaw.ReefmawMod;
import dev.reefmaw.ReefmawMotion;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public final class ReefmawRenderer extends EntityRenderer<ReefmawEntity> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(ReefmawMod.ID, "textures/entity/reefmaw.png");
    private static final ReefmawMesh MESH = ReefmawMesh.load();

    public ReefmawRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(ReefmawEntity entity, Frustum frustum,
                                double cameraX, double cameraY, double cameraZ) {
        // The base entity's small anchor box does not cover the giant rendered mesh.
        return !entity.isInvisible() && entity.distanceToSqr(cameraX, cameraY, cameraZ) < 192.0 * 192.0;
    }

    @Override
    public void render(ReefmawEntity entity, float yaw, float partialTick, PoseStack stack,
                       MultiBufferSource buffers, int packedLight) {
        stack.pushPose();
        float time = ReefmawMotion.time(entity.level().getGameTime(), partialTick);
        stack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int light = LightTexture.pack(Math.max(4, LightTexture.block(packedLight)), LightTexture.sky(packedLight));
        MESH.render(vertices, stack, light, OverlayTexture.NO_OVERLAY, time, entity.jawOpening(partialTick), entity.groundBlend(partialTick), entity.headTurn(partialTick));
        stack.popPose();
        super.render(entity, yaw, partialTick, stack, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ReefmawEntity entity) {
        return TEXTURE;
    }
}
