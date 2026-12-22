package dev.reefmaw.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.reefmaw.ReefmawMod;
import dev.reefmaw.WaterBallEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public final class WaterBallRenderer extends EntityRenderer<WaterBallEntity> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(ReefmawMod.ID, "textures/entity/water_ball.png");
    private static final int RINGS = 12;
    private static final int SEGMENTS = 20;
    private static final SphereVertex[][] SPHERE = makeSphere();

    public WaterBallRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(WaterBallEntity ball, float yaw, float partialTick, PoseStack stack,
                       MultiBufferSource buffers, int packedLight) {
        stack.pushPose();
        float age = ball.tickCount + partialTick;
        stack.mulPose(Axis.YP.rotationDegrees(age * 10));
        stack.mulPose(Axis.ZP.rotationDegrees(21));
        var pose = stack.last();
        var vertices = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        int light = LightTexture.pack(Math.max(10, LightTexture.block(packedLight)), LightTexture.sky(packedLight));
        for (int ring = 0; ring < RINGS; ring++) {
            for (int sector = 0; sector < SEGMENTS; sector++) {
                drawVertex(vertices, pose, light, SPHERE[ring][sector]);
                drawVertex(vertices, pose, light, SPHERE[ring][sector + 1]);
                drawVertex(vertices, pose, light, SPHERE[ring + 1][sector + 1]);
                drawVertex(vertices, pose, light, SPHERE[ring + 1][sector]);
            }
        }
        stack.popPose();
        super.render(ball, yaw, partialTick, stack, buffers, packedLight);
    }

    private static SphereVertex[][] makeSphere() {
        SphereVertex[][] grid = new SphereVertex[RINGS + 1][SEGMENTS + 1];
        for (int ring = 0; ring <= RINGS; ring++) {
            float v = (float) ring / RINGS;
            double pitch = Math.PI * v;
            for (int sector = 0; sector <= SEGMENTS; sector++) {
                float u = (float) sector / SEGMENTS;
                double angle = 2.0 * Math.PI * u;
                grid[ring][sector] = new SphereVertex(
                        (float) (Math.sin(pitch) * Math.cos(angle)), (float) Math.cos(pitch),
                        (float) (Math.sin(pitch) * Math.sin(angle)), u, v);
            }
        }
        return grid;
    }

    private static void drawVertex(VertexConsumer out, PoseStack.Pose pose, int light, SphereVertex p) {
        float r = WaterBallEntity.RADIUS;
        out.vertex(pose.pose(), p.x() * r, p.y() * r, p.z() * r)
                .color(255, 255, 255, 205)
                .uv(p.u(), p.v())
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(pose.normal(), p.x(), p.y(), p.z())
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(WaterBallEntity entity) {
        return TEXTURE;
    }

    private record SphereVertex(float x, float y, float z, float u, float v) {
    }
}
