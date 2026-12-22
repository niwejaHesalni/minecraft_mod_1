package dev.reefmaw.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import net.minecraft.util.Mth;

final class ReefmawMesh {
    private static final int MAGIC = 0x52464d32;
    private static final int VALUES_PER_VERTEX = 8;
    private static final String RESOURCE = "/assets/reefmaw/mesh/leviathan.bin";

    private final Part[] parts;

    private ReefmawMesh(Part[] parts) {
        this.parts = parts;
    }

    static ReefmawMesh load() {
        InputStream resource = ReefmawMesh.class.getResourceAsStream(RESOURCE);
        if (resource == null) {
            throw new IllegalStateException("Missing Reefmaw mesh " + RESOURCE);
        }
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(resource))) {
            if (input.readInt() != MAGIC) {
                throw new IOException("Invalid Reefmaw mesh header");
            }
            int count = input.readInt();
            if (count <= 0 || count > 256) {
                throw new IOException("Invalid Reefmaw mesh part count: " + count);
            }
            Part[] parts = new Part[count];
            int totalVertices = 0;
            for (int part = 0; part < count; part++) {
                int kind = input.readInt();
                int parent = input.readInt();
                float x = input.readFloat();
                float y = input.readFloat();
                float z = input.readFloat();
                int vertices = input.readInt();
                if (kind < 0 || kind > 6 || (part == 0 ? parent != -1 : parent < 0 || parent >= part)
                        || vertices < 0 || vertices > 100_000 || vertices % 4 != 0) {
                    throw new IOException("Invalid Reefmaw mesh part " + part);
                }
                totalVertices += vertices;
                if (totalVertices > 100_000) {
                    throw new IOException("Reefmaw mesh has too many vertices");
                }
                float[] data = new float[vertices * VALUES_PER_VERTEX];
                for (int i = 0; i < data.length; i++) {
                    data[i] = input.readFloat();
                }
                parts[part] = new Part(kind, parent, x, y, z, data);
            }
            if (input.read() != -1) {
                throw new IOException("Unexpected bytes after Reefmaw mesh");
            }
            return new ReefmawMesh(parts);
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to load " + RESOURCE, exception);
        }
    }

    void render(VertexConsumer vertices, PoseStack stack, int light, int overlay, float time, float jaw) {
        for (int i = 0; i < parts.length; i++) {
            stack.pushPose();
            applyPose(i, stack, time, jaw);
            PoseStack.Pose pose = stack.last();
            float[] data = parts[i].vertices();
            for (int v = 0; v < data.length; v += VALUES_PER_VERTEX) {
                vertices.vertex(pose.pose(), data[v], data[v + 1], data[v + 2])
                        .color(255, 255, 255, 255)
                        .uv(data[v + 3], data[v + 4])
                        .overlayCoords(overlay)
                        .uv2(light)
                        .normal(pose.normal(), data[v + 5], data[v + 6], data[v + 7])
                        .endVertex();
            }
            stack.popPose();
        }
    }

    private void applyPose(int index, PoseStack stack, float time, float jaw) {
        Part part = parts[index];
        if (part.parent() >= 0) {
            applyPose(part.parent(), stack, time, jaw);
        }
        if (part.kind() == 0) {
            return;
        }

        float phase = time * 0.105F;
        stack.translate(part.x(), part.y(), part.z());
        switch (part.kind()) {
            case 1 -> {
                stack.mulPose(Axis.YP.rotationDegrees(Mth.sin(phase) * 3.5F * (1 - jaw)));
                stack.mulPose(Axis.XP.rotationDegrees(Mth.cos(phase) * 2.3F + jaw * 4.0F));
            }
            case 2 -> stack.mulPose(Axis.XP.rotationDegrees(21.0F - 34.0F * jaw + Mth.sin(phase) * 3.0F));
            case 3, 4 -> {
                float side = part.kind() == 3 ? -1.0F : 1.0F;
                float stroke = Mth.sin(phase * 1.65F + part.z() * 0.19F);
                stack.mulPose(Axis.ZP.rotationDegrees(side * (stroke * 19.0F)));
                stack.mulPose(Axis.YP.rotationDegrees(side * (stroke * 9.0F)));
            }
            case 5 -> stack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(phase - part.z() * 0.18F) * 7.0F));
            case 6 -> {
                float strength = Mth.clamp((part.z() - 14.0F) * 0.09F, 0.0F, 1.0F);
                float wave = phase - part.z() * 0.24F;
                stack.translate(Mth.sin(wave) * strength * 1.25F, Mth.cos(wave) * strength * 0.25F, 0.0F);
                stack.mulPose(Axis.YP.rotationDegrees(Mth.cos(wave) * strength * 7.0F));
            }
            default -> throw new IllegalStateException("Unknown Reefmaw animation part");
        }
        stack.translate(-part.x(), -part.y(), -part.z());
    }

    private record Part(int kind, int parent, float x, float y, float z, float[] vertices) {
    }
}
