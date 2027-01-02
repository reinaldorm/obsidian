package dev.obsidian.client.parent;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChangeCameraPosition;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import dev.obsidian.ObsidianClient;
import dev.obsidian.mixin.flashback.EditorStateAccessor;
import dev.obsidian.parent.CameraPose;
import dev.obsidian.parent.ParentTransform;
import dev.obsidian.parent.Quat;
import dev.obsidian.ui.Palette;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Draws each null in the world while the camera path preview is on (PR N2 of {@code docs/null-parenting-plan.md}):
 * its three axes (the axes its cameras' values are measured in, in the Graph Editor's X/Y/Z colors), a small box at
 * its center, and a line to every camera parented to it, all at the playhead.
 */
public final class NullMarkers {

    private static final double AXIS = 1.5;
    private static final double BOX = 0.2;

    private NullMarkers() {
    }

    private record Marker(CameraPose pose, List<CameraPose> children) {
    }

    public static void render(PoseStack poseStack, Camera camera, EditorState state) {
        if (Minecraft.getInstance().options.hideGui || state == null) {
            return;
        }
        try {
            List<Marker> markers = collect(state, TimelineWindow.getCursorTick());
            if (!markers.isEmpty()) {
                draw(poseStack, camera, markers);
            }
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("Could not draw null markers", e);
        }
    }

    /**
     * For a parented camera, the keyframe ticks Flashback's camera path should consider: its own and its null's, so
     * the preview covers the whole span the camera plays over. Only the keys are used.
     */
    public static TreeMap<Integer, Keyframe> pathTicks(EditorScene scene, KeyframeTrack track) {
        String parentId = ParentKeyframes.parentIdOf(track);
        KeyframeTrack nul = parentId == null ? null : ParentKeyframes.findNull(scene.keyframeTracks, parentId);
        if (nul == null) {
            return track.keyframesByTick;
        }
        TreeMap<Integer, Keyframe> merged = new TreeMap<>(nul.keyframesByTick);
        merged.putAll(track.keyframesByTick);
        return merged;
    }

    private static List<Marker> collect(EditorState state, int tick) {
        List<Marker> markers = new ArrayList<>();
        RealTimeMapping mapping = ((EditorStateAccessor) state).obsidian$getRealTimeMapping();
        long stamp = state.acquireRead();
        try {
            List<KeyframeTrack> tracks = state.getCurrentScene(stamp).keyframeTracks;
            for (KeyframeTrack track : tracks) {
                String id = ParentKeyframes.nullIdOf(track);
                if (id == null) {
                    continue;
                }
                List<CameraPose> children = new ArrayList<>();
                for (KeyframeTrack child : tracks) {
                    if (child.enabled && id.equals(ParentKeyframes.parentIdOf(child))
                        && child.createKeyframeChange(tick, mapping) instanceof KeyframeChangeCameraPosition at) {
                        children.add(new CameraPose(at.position().x, at.position().y, at.position().z, at.yaw(), at.pitch(), at.roll()));
                    }
                }
                markers.add(new Marker(ParentEval.nullPose(track.keyframesByTick, tick, mapping), children));
            }
        } finally {
            state.release(stamp);
        }
        return markers;
    }

    private static void draw(PoseStack poseStack, Camera camera, List<Marker> markers) {
        Vec3 eye = camera.getPosition();
        double eyeHeight = camera.getEntity() == null ? 0 : camera.getEntity().getEyeHeight();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        for (Marker marker : markers) {
            // Keyframe positions are the player's feet; the view (and Flashback's camera gizmos) sit at eye height.
            double cx = marker.pose.x() - eye.x;
            double cy = marker.pose.y() + eyeHeight - eye.y;
            double cz = marker.pose.z() - eye.z;
            Quat frame = ParentTransform.frame(marker.pose);
            double[][] axes = {frame.rotate(1, 0, 0), frame.rotate(0, 1, 0), frame.rotate(0, 0, 1)};
            for (int a = 0; a < 3; a++) {
                line(buffer, cx, cy, cz, cx + axes[a][0] * AXIS, cy + axes[a][1] * AXIS, cz + axes[a][2] * AXIS, Palette.graphChannel(a), 1f);
            }
            box(buffer, cx, cy, cz, axes);
            for (CameraPose child : marker.children) {
                line(buffer, cx, cy, cz, child.x() - eye.x, child.y() + eyeHeight - eye.y, child.z() - eye.z, Palette.TEXT_MUTED, 0.8f);
            }
        }
        MeshData mesh = buffer.build();
        if (mesh == null) {
            return;
        }
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.lineWidth(2f);
        RenderSystem.setShader(CoreShaders.RENDERTYPE_LINES);
        FogParameters oldFog = RenderSystem.getShaderFog();
        RenderSystem.setShaderFog(FogParameters.NO_FOG);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        Matrix4f oldModelView = new Matrix4f(RenderSystem.getModelViewMatrix());
        RenderSystem.getModelViewMatrix().set(poseStack.last().pose());
        BufferUploader.drawWithShader(mesh);
        RenderSystem.getModelViewMatrix().set(oldModelView);
        RenderSystem.setShaderFog(oldFog);
        RenderSystem.enableCull();
    }

    /** A small cube around the null's center, aligned with its axes. */
    private static void box(BufferBuilder buffer, double cx, double cy, double cz, double[][] axes) {
        double[][] corners = new double[8][];
        for (int i = 0; i < 8; i++) {
            double sx = (i & 1) == 0 ? -BOX : BOX;
            double sy = (i & 2) == 0 ? -BOX : BOX;
            double sz = (i & 4) == 0 ? -BOX : BOX;
            corners[i] = new double[]{
                cx + axes[0][0] * sx + axes[1][0] * sy + axes[2][0] * sz,
                cy + axes[0][1] * sx + axes[1][1] * sy + axes[2][1] * sz,
                cz + axes[0][2] * sx + axes[1][2] * sy + axes[2][2] * sz};
        }
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit < 8; bit <<= 1) {
                int j = i | bit;
                if (j != i) {
                    line(buffer, corners[i][0], corners[i][1], corners[i][2], corners[j][0], corners[j][1], corners[j][2], Palette.TEXT_BODY, 1f);
                }
            }
        }
    }

    private static void line(BufferBuilder buffer, double x1, double y1, double z1, double x2, double y2, double z2, int argb, float alpha) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dz = z2 - z1;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-6) {
            return;
        }
        float nx = (float) (dx / length);
        float ny = (float) (dy / length);
        float nz = (float) (dz / length);
        float r = ((argb >> 16) & 0xFF) / 255f;
        float g = ((argb >> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        buffer.addVertex((float) x1, (float) y1, (float) z1).setColor(r, g, b, alpha).setNormal(nx, ny, nz);
        buffer.addVertex((float) x2, (float) y2, (float) z2).setColor(r, g, b, alpha).setNormal(nx, ny, nz);
    }
}
