package dev.reefmaw;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Model-space wave shared by the renderer, mouth and hitboxes. */
public final class ReefmawMotion {
    private static final Vec3 HIGH_HEAD = new Vec3(0, 11.875, -26.625);
    private static final Vec3 LOW_HEAD = new Vec3(0, 5.161068, -39.172043);

    private ReefmawMotion() {
    }

    public static float time(long tick, float partialTick) {
        return (tick % 1_000_000L) + partialTick;
    }

    public static float sway(float z, float time, float ground) {
        float tail = Mth.clamp((z + 47.0F) / 86.0F, 0.0F, 1.0F);
        float frequency = Mth.lerp(ground, 0.13F, 0.18F);
        float wavelength = Mth.lerp(ground, 0.26F, 0.31F);
        float strength = Mth.lerp(ground, 0.34F + tail * tail * 8.8F, 0.70F + tail * tail * 5.8F);
        float phase = time * frequency - z * wavelength;
        return (Mth.sin(phase) + 0.12F * tail * Mth.sin(phase * 2.0F - 0.4F)) * strength;
    }

    public static float lift(float z, float time, float ground) {
        float tail = Mth.clamp((z + 32.0F) / 62.0F, 0.0F, 1.0F);
        return Mth.sin(time * 0.085F - z * 0.23F) * (0.09F + 0.37F * tail) * (1.0F - ground);
    }

    public static Vec3 headPivot(float blend) {
        return HIGH_HEAD.lerp(LOW_HEAD, blend);
    }

    public static Vec3 turnHead(Vec3 point, float blend, float degrees) {
        Vec3 pivot = headPivot(blend);
        return pivot.add(point.subtract(pivot).yRot(degrees * Mth.DEG_TO_RAD));
    }
}
