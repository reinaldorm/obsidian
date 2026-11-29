package dev.obsidian.client.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import dev.obsidian.timeline.MasterKeyframes;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;

import java.util.function.IntToDoubleFunction;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * Draws master keyframes in the timeline header strip, to the right of the scene dropdown and "+": a purple circle
 * with an "M" at every tick that holds keyframes. Positions come from the keyframes Flashback actually drew this
 * frame (including dragged ones at their live position), collected in {@link #frame()}.
 */
public final class MasterKeyframeOverlay {

    public static final String MENU_ID = "##ObsidianMasterKeyframeMenu";

    private static final MasterKeyframes.Frame FRAME = new MasterKeyframes.Frame();
    private static int menuTick = -1;

    private MasterKeyframeOverlay() {
    }

    public static MasterKeyframes.Frame frame() {
        return FRAME;
    }

    /** Tick whose master opened the right-click menu, or -1. */
    public static int menuTick() {
        return menuTick;
    }

    public static void setMenuTick(int tick) {
        menuTick = tick;
    }

    private static float bandTop() {
        return TimelineHeader.headerTop() + TimelineHeader.layout().padY();
    }

    private static float bandHeight() {
        return TimelineHeader.layout().rowHeight();
    }

    public static float radius() {
        return bandHeight() * 0.42f;
    }

    /** Whether the point is in the master strip: header row height, right of the track names, inside the timeline. */
    public static boolean inStrip(float mouseX, float mouseY, float areaLeft, float areaRight) {
        float top = TimelineHeader.headerTop();
        return mouseX > areaLeft && mouseX < areaRight && mouseY >= top && mouseY < top + TimelineHeader.layout().height();
    }

    /**
     * Draws the masters collected this frame. {@code areaLeft}/{@code areaRight} bound the keyframe area;
     * {@code tickToX} maps a tick to a screen X.
     */
    public static void draw(float areaLeft, float areaRight, float areaBottom, IntToDoubleFunction tickToX,
                            float mouseX, float mouseY, IntToCount keyframesAt) {
        int[] ticks = FRAME.ticks();
        if (ticks.length == 0) {
            return;
        }
        float scale = ReplayUI.getUiScale();
        float r = radius();
        float cy = bandTop() + bandHeight() / 2f;
        boolean stripHovered = inStrip(mouseX, mouseY, areaLeft, areaRight) && ImGui.isWindowHovered();
        int hovered = stripHovered ? MasterKeyframes.hitTest(ticks, tickToX, mouseX, r) : -1;

        ImDrawList draw = ImGui.getWindowDrawList();
        draw.pushClipRect(areaLeft + 1, TimelineHeader.headerTop(), areaRight, areaBottom);

        if (hovered >= 0) {
            // Guide down through the tracks this master controls.
            float gx = (float) tickToX.applyAsDouble(hovered);
            draw.addLine(gx, cy + r, gx, areaBottom, abgr(Palette.ACCENT, 0x70), Math.max(1, scale));
        }

        int fontSize = Math.max(8, Math.round(r * 1.25f));
        for (int tick : ticks) {
            float cx = (float) tickToX.applyAsDouble(tick);
            if (cx < areaLeft - r || cx > areaRight + r) {
                continue;
            }
            boolean selected = FRAME.isSelected(tick);
            int fill = tick == hovered ? Palette.ACCENT_HOVER : Palette.ACCENT;
            draw.addCircleFilled(cx, cy, r, abgr(fill), 24);
            if (selected) {
                draw.addCircle(cx, cy, r + Math.max(1.5f, 2 * scale), abgr(Palette.TEXT_PRIMARY), 24, Math.max(1, 1.5f * scale));
            }
            float textW = ImGui.getFont().calcTextSizeAX(fontSize, Float.MAX_VALUE, 0, "M");
            draw.addText(ImGui.getFont(), fontSize, cx - textW / 2f, cy - fontSize / 2f, abgr(Palette.TEXT_PRIMARY), "M");
        }
        draw.popClipRect();

        if (hovered >= 0) {
            int count = keyframesAt.count(hovered);
            ImGui.setTooltip(count == 1 ? "1 keyframe" : count + " keyframes");
        }
    }

    /** Number of keyframes (all tracks) at a tick, for the hover tooltip. */
    @FunctionalInterface
    public interface IntToCount {
        int count(int tick);
    }
}
