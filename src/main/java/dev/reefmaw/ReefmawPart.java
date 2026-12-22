package dev.reefmaw;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

final class ReefmawPart extends PartEntity<ReefmawEntity> {
    private static final Box[] BOXES = readBoxes();
    private final Box box;
    private final boolean head;
    private final EntityDimensions size;

    private ReefmawPart(ReefmawEntity parent, Box box, boolean head) {
        super(parent);
        this.box = box;
        this.head = head;
        size = EntityDimensions.fixed(box.width(), box.height());
        refreshDimensions();
    }

    static ReefmawPart[] createParts(ReefmawEntity parent) {
        ReefmawPart[] parts = new ReefmawPart[BOXES.length];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = new ReefmawPart(parent, BOXES[i], i == 0);
        }
        return parts;
    }

    private static Box[] readBoxes() {
        var resource = ReefmawPart.class.getResourceAsStream("/assets/reefmaw/mesh/hitboxes.bin");
        if (resource == null) {
            throw new IllegalStateException("Missing Reefmaw hitboxes");
        }
        try (var input = new DataInputStream(new BufferedInputStream(resource))) {
            if (input.readInt() != 0x52464831) {
                throw new IOException("Invalid Reefmaw hitbox header");
            }
            int count = input.readInt();
            if (count <= 0 || count > 100) {
                throw new IOException("Invalid Reefmaw hitbox count");
            }
            Box[] boxes = new Box[count];
            for (int i = 0; i < count; i++) {
                boxes[i] = new Box(readPosition(input), readPosition(input), input.readFloat(), input.readFloat());
            }
            if (input.read() != -1) {
                throw new IOException("Unexpected data after the Reefmaw hitboxes");
            }
            return boxes;
        } catch (IOException error) {
            throw new UncheckedIOException("Unable to read Reefmaw hitboxes", error);
        }
    }

    private static Vec3 readPosition(DataInputStream input) throws IOException {
        return new Vec3(input.readFloat(), input.readFloat(), input.readFloat());
    }

    void followParent(float phase, float ground) {
        Vec3 point = box.swimming().lerp(box.ground(), ground);
        float z = (float) point.z;
        Vec3 animated = point.add(ReefmawMotion.sway(z, phase, ground),
                ReefmawMotion.lift(z, phase, ground), 0);
        if (head) {
            animated = ReefmawMotion.turnHead(animated, ground, getParent().headTurn(1.0F));
        }
        Vec3 center = getParent().localToWorld(animated);
        // Keep the land boxes at ground level even where the slithering mesh tapers.
        double bottom = Mth.lerp(ground, center.y - size.height * 0.5,
                Math.max(getParent().getY(), center.y - size.height * 0.5));
        setPos(center.x, bottom, center.z);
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

    private record Box(Vec3 swimming, Vec3 ground, float width, float height) {
    }
}
