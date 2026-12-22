package dev.reefmaw;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

final class ReefmawPart extends PartEntity<ReefmawEntity> {
    private final Vec3 localCenter;
    private final EntityDimensions size;

    ReefmawPart(ReefmawEntity parent, double x, double y, double z, float width, float height) {
        super(parent);
        localCenter = new Vec3(x, y, z);
        size = EntityDimensions.fixed(width, height);
        refreshDimensions();
    }

    void followParent() {
        Vec3 center = getParent().localToWorld(localCenter);
        setPos(center.x, center.y - size.height * 0.5, center.z);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size == null ? super.getDimensions(pose) : size;
    }

    @Override
    public boolean isPickable() {
        return getParent().isAlive();
    }

    @Override
    public boolean is(Entity other) {
        return other == this || other == getParent();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return getParent().hurt(source, amount);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
