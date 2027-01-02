package dev.obsidian.client.parent;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.client.editor.GraphEditorWindow;
import dev.obsidian.parent.ParentNames;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiHoveredFlags;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Null parenting in the Timeline's track list ({@code docs/null-parenting-plan.md}, PR N2): icons, names and
 * tooltips in the track header, the track menu items and the "Null" entry of the add-element list. Drawing only; the
 * mixin ({@code MixinTimelineParenting}) pushes the chosen edit inside Flashback's own write upgrade.
 */
public final class ParentTimeline {

    /** Material "filter_center_focus": a frame with a center point, for an invisible pivot. */
    public static final String ICON_NULL = "\ue3dc";
    /** Material "subdirectory_arrow_right": a camera hanging under its null. */
    public static final String ICON_CHILD = "\ue5da";
    private static final String ICON_CAMERA = "\ue04b";

    private ParentTimeline() {
    }

    // ------------------------------------------------------------------ track header

    /** The icon before a track's name: a null icon for nulls, an arrow for parented cameras. */
    public static String icon(KeyframeTrack track, String original) {
        if (ParentKeyframes.isNull(track)) {
            return ICON_NULL;
        }
        if (ParentKeyframes.parentIdOf(track) != null) {
            return ICON_CHILD;
        }
        return original;
    }

    /** The default name of an unnamed track: "Null" for nulls. */
    public static String name(KeyframeTrack track, String original) {
        return ParentKeyframes.isNull(track) ? ParentNames.NULL : original;
    }

    /**
     * Nulls are disabled for Flashback (so it never uses them as the camera) but they are in use, so their name and
     * keyframes are drawn like an enabled track's.
     */
    public static boolean drawnEnabled(KeyframeTrack track, boolean enabled) {
        return enabled || ParentKeyframes.isNull(track);
    }

    /** Tooltip over a null's or parented camera's name. Call right after the name was drawn. */
    public static void nameTooltip(List<KeyframeTrack> tracks, KeyframeTrack track) {
        if (!ImGui.isItemHovered()) {
            return;
        }
        String nullId = ParentKeyframes.nullIdOf(track);
        if (nullId != null) {
            long children = tracks.stream().filter(t -> nullId.equals(ParentKeyframes.parentIdOf(t))).count();
            ImGui.setTooltip(children == 0
                ? "Null: parent a camera track to it (track menu > Parent to) and moving the null carries that camera.\nA null never drives the camera itself."
                : "Null: moves the " + (children == 1 ? "camera" : children + " cameras") + " parented to it.\nA null never drives the camera itself.");
            return;
        }
        String parentId = ParentKeyframes.parentIdOf(track);
        if (parentId != null) {
            KeyframeTrack nul = ParentKeyframes.findNull(tracks, parentId);
            ImGui.setTooltip(nul == null
                ? "Parented to a null that was removed: plays its own keyframes.\nUndo brings the null back, or unparent this camera."
                : "Parented to " + displayName(tracks, nul) + ": its keyframes are relative to the null, which carries it.");
        }
    }

    /** Tooltip of the (inactive) enable toggle on a null track. */
    public static String toggleTooltip(KeyframeTrack track, String original) {
        return ParentKeyframes.isNull(track) ? "A null never drives the camera; it moves the cameras parented to it." : original;
    }

    public static String displayName(List<KeyframeTrack> tracks, KeyframeTrack track) {
        if (track.customName != null) {
            return track.customName;
        }
        return ParentKeyframes.isNull(track) ? ParentNames.NULL : track.keyframeType.name();
    }

    // ------------------------------------------------------------------ track menu

    public enum Kind { MAKE_NULL, MAKE_CAMERA, PARENT, UNPARENT }

    /** A chosen menu item: what to do to which track (and, for PARENT, which null). */
    public record Choice(Kind kind, int track, int nul) {

        @Nullable
        public EditorSceneHistoryEntry entry(EditorScene scene) {
            return switch (this.kind) {
                case MAKE_NULL -> ParentEditing.makeNullEntry(scene, this.track);
                case MAKE_CAMERA -> ParentEditing.makeCameraEntry(scene, this.track);
                case PARENT -> ParentEditing.parentEntry(scene, this.track, this.nul);
                case UNPARENT -> ParentEditing.unparentEntry(scene, this.track);
            };
        }

        /** Runs after the entry was pushed. */
        public void after(EditorScene scene) {
            if (this.kind == Kind.MAKE_NULL) {
                ParentEditing.nameNull(scene, this.track);
            }
        }
    }

    /** Draws the parenting items at the end of a camera track's menu; returns the item clicked, if any. */
    @Nullable
    public static Choice trackMenu(List<KeyframeTrack> tracks, int index) {
        if (index < 0 || index >= tracks.size() || !ParentKeyframes.isCamera(tracks.get(index))) {
            return null;
        }
        KeyframeTrack track = tracks.get(index);
        Choice choice = null;
        ImGui.separator();
        if (ParentKeyframes.isNull(track)) {
            if (ImGui.menuItem(ICON_CAMERA + " Make camera")) {
                choice = new Choice(Kind.MAKE_CAMERA, index, -1);
            }
            tooltip("Turn this null back into a camera track (left disabled).\nCameras parented to it play their own keyframes again.");
            return choice;
        }
        boolean hasKeys = !track.keyframesByTick.isEmpty();
        if (ImGui.menuItem(ICON_NULL + " Make null", "", false, hasKeys)) {
            choice = new Choice(Kind.MAKE_NULL, index, -1);
        }
        tooltip(hasKeys
            ? "Turn this track into a null: it stops driving the camera and moves the cameras you parent to it."
            : "Add a keyframe first: a null needs one.");

        String parentId = ParentKeyframes.parentIdOf(track);
        boolean anyNull = tracks.stream().anyMatch(ParentKeyframes::isNull);
        if (ImGui.beginMenu(GraphEditorWindow.ICON_LINK + " Parent to", anyNull && hasKeys)) {
            for (int i = 0; i < tracks.size(); i++) {
                KeyframeTrack nul = tracks.get(i);
                if (!ParentKeyframes.isNull(nul)) {
                    continue;
                }
                boolean current = ParentKeyframes.nullIdOf(nul).equals(parentId);
                if (ImGui.menuItem(ICON_NULL + " " + displayName(tracks, nul) + "##parent" + i, "", current, !current)) {
                    choice = new Choice(Kind.PARENT, index, i);
                }
                tooltip(current ? "Already parented to this null."
                    : "The keyframes stay where they are; moving the null then carries this camera.");
            }
            ImGui.endMenu();
        } else if (!anyNull || !hasKeys) {
            tooltip(!hasKeys ? "Add a keyframe first."
                : "Make a null first: Add Element > Null, or Make null on another camera track.");
        }

        if (parentId != null) {
            if (ImGui.menuItem(GraphEditorWindow.ICON_UNLINK + " Unparent")) {
                choice = new Choice(Kind.UNPARENT, index, -1);
            }
            tooltip("The keyframes stay where they are now; the null no longer moves this camera.");
        }
        return choice;
    }

    // ------------------------------------------------------------------ add element

    /** Draws the "Null" entry of the add-element list; true when clicked. */
    public static boolean addNullItem() {
        boolean clicked = ImGui.selectable(ParentNames.NULL);
        tooltip("A null moves the cameras parented to it. It starts at the current view.");
        return clicked;
    }

    private static void tooltip(String text) {
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGui.setTooltip(text);
        }
    }
}
