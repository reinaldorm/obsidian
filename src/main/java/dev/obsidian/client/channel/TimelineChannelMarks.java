package dev.obsidian.client.channel;

import com.moulberry.flashback.keyframe.Keyframe;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * Timeline marks for separate channels (PR F3 of {@code docs/channels-plan.md}): a keyframe where only some values
 * are keyed gets a small hole in its middle, and hovering it lists the keyed values.
 */
public final class TimelineChannelMarks {

    private TimelineChannelMarks() {
    }

    public static void draw(Keyframe keyframe, ImDrawList list, int size, float midX, float midY, boolean selected) {
        if (!ChannelKeyframes.isPartial(keyframe, keyframe.keyframeType())) {
            return;
        }
        // A hole in the middle: the keyframe is only "partly there".
        float r = Math.max(1.5f, size * 0.4f);
        list.addCircleFilled(midX, midY, r, abgr(Palette.BG_BASE), 12);
        if (Math.abs(ImGui.getMousePosX() - midX) < size && Math.abs(ImGui.getMousePosY() - midY) < size
            && !ImGui.isMouseDown(0) && !ImGui.isMouseDown(1) && ImGui.isWindowHovered()) {
            java.util.List<String> keyed = ChannelKeyframes.keyedNames(keyframe, keyframe.keyframeType());
            java.util.List<String> free = dev.obsidian.client.graph.ValueChannels.of(keyframe.keyframeType()).stream()
                .map(dev.obsidian.client.graph.ValueChannels.Channel::name).filter(name -> !keyed.contains(name)).toList();
            ImGui.setTooltip("Keyed here: " + String.join(", ", keyed) + "\nNot keyed: " + String.join(", ", free)
                + (free.size() == 1 ? " (follows its own keys" : " (follow their own keys") + "; see the Graph Editor)");
        }
    }
}
