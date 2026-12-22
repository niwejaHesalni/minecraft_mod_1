package dev.reefmaw.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

final class ReefmawMesh {
    private static final int MAGIC = 0x52464d31;
    private static final int VALUES_PER_VERTEX = 8;
    private static final String RESOURCE = "/assets/reefmaw/mesh/leviathan.bin";

    private final float[] data;

    private ReefmawMesh(float[] data) {
        this.data = data;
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
            int vertices = input.readInt();
            if (vertices <= 0 || vertices > 100_000 || vertices % 4 != 0) {
                throw new IOException("Invalid Reefmaw mesh vertex count: " + vertices);
            }
            float[] data = new float[vertices * VALUES_PER_VERTEX];
            for (int i = 0; i < data.length; i++) {
                data[i] = input.readFloat();
            }
            if (input.read() != -1) {
                throw new IOException("Unexpected bytes after Reefmaw mesh");
            }
            return new ReefmawMesh(data);
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to load " + RESOURCE, exception);
        }
    }

    void render(VertexConsumer vertices, PoseStack.Pose pose, int light, int overlay) {
        for (int i = 0; i < data.length; i += VALUES_PER_VERTEX) {
            vertices.vertex(pose.pose(), data[i], data[i + 1], data[i + 2])
                    .color(255, 255, 255, 255)
                    .uv(data[i + 3], data[i + 4])
                    .overlayCoords(overlay)
                    .uv2(light)
                    .normal(pose.normal(), data[i + 5], data[i + 6], data[i + 7])
                    .endVertex();
        }
    }
}
