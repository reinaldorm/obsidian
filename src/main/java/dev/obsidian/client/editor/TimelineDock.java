package dev.obsidian.client.editor;

import imgui.moulberry90.ImGui;

/**
 * Where Flashback's Timeline window is docked, so Obsidian's timeline-area tabs (e.g. the Graph Editor) can join its
 * dock node, plus a request to select the Timeline tab (dev tooling). Call {@link #applyRequests()} once per editor
 * frame, inside the ImGui frame.
 */
public final class TimelineDock {

    private static int dockId;
    private static boolean timelineFocusRequested;

    private TimelineDock() {
    }

    public static void setDockId(int id) {
        dockId = id;
    }

    /** Dock node of the Timeline window, or 0 when it floats. */
    public static int dockId() {
        return dockId;
    }

    public static void requestTimelineFocus() {
        timelineFocusRequested = true;
    }

    public static void applyRequests() {
        if (timelineFocusRequested) {
            ImGui.setWindowFocus("###Timeline");
            timelineFocusRequested = false;
        }
    }
}
