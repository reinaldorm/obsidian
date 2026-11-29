package dev.obsidian.client.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImGuiStyle;
import imgui.moulberry90.flag.ImGuiCol;

import static dev.obsidian.ui.ImColors.abgr;

/**
 * Restyles Flashback's Dear ImGui editor to the Obsidian palette and shapes (see {@code docs/design.md}).
 * Applied after Flashback's own defaults, and again whenever the UI scale changes.
 */
public final class ObsidianTheme {

    private static volatile boolean stale;

    private ObsidianTheme() {
    }

    public static void apply(ImGuiStyle style) {
        applyColors(style);
        applySizes(style, ReplayUI.getUiScale());
        stale = false;
    }

    /** Fonts (and so the UI scale) changed; re-apply sizes on the next frame. */
    public static void markStale() {
        stale = true;
    }

    public static void applyIfStale(ImGuiStyle style) {
        if (stale) {
            apply(style);
        }
    }

    private static void applyColors(ImGuiStyle s) {
        int transparent = 0;

        s.setColor(ImGuiCol.Text, abgr(Palette.TEXT_PRIMARY));
        s.setColor(ImGuiCol.TextDisabled, abgr(Palette.TEXT_MUTED));
        s.setColor(ImGuiCol.TextSelectedBg, abgr(Palette.ACCENT, 0x70));

        s.setColor(ImGuiCol.WindowBg, abgr(Palette.BG_SURFACE));
        s.setColor(ImGuiCol.ChildBg, transparent);
        s.setColor(ImGuiCol.PopupBg, abgr(Palette.BG_RAISED));
        s.setColor(ImGuiCol.Border, abgr(Palette.LINE_GRID));
        s.setColor(ImGuiCol.BorderShadow, transparent);
        s.setColor(ImGuiCol.MenuBarBg, abgr(Palette.BG_TOOLBAR));
        s.setColor(ImGuiCol.ModalWindowDimBg, abgr(Palette.BG_BASE, 0xA0));

        s.setColor(ImGuiCol.TitleBg, abgr(Palette.BG_TOOLBAR));
        s.setColor(ImGuiCol.TitleBgActive, abgr(Palette.BG_TOOLBAR));
        s.setColor(ImGuiCol.TitleBgCollapsed, abgr(Palette.BG_TOOLBAR));

        // Controls use their own step so they stay visible on panels, cards and popups alike.
        s.setColor(ImGuiCol.FrameBg, abgr(Palette.CONTROL));
        s.setColor(ImGuiCol.FrameBgHovered, abgr(Palette.CONTROL_HOVER));
        s.setColor(ImGuiCol.FrameBgActive, abgr(Palette.CONTROL_HOVER));

        s.setColor(ImGuiCol.Button, abgr(Palette.CONTROL));
        s.setColor(ImGuiCol.ButtonHovered, abgr(Palette.CONTROL_HOVER));
        s.setColor(ImGuiCol.ButtonActive, abgr(Palette.ACCENT_DIM));

        s.setColor(ImGuiCol.CheckMark, abgr(Palette.ACCENT));
        s.setColor(ImGuiCol.SliderGrab, abgr(Palette.ACCENT));
        s.setColor(ImGuiCol.SliderGrabActive, abgr(Palette.ACCENT_HOVER));

        s.setColor(ImGuiCol.Header, abgr(Palette.ACCENT_DIM));
        s.setColor(ImGuiCol.HeaderHovered, abgr(Palette.BG_RAISED_HOVER));
        s.setColor(ImGuiCol.HeaderActive, abgr(Palette.ACCENT));

        s.setColor(ImGuiCol.Separator, abgr(Palette.LINE_GRID));
        s.setColor(ImGuiCol.SeparatorHovered, abgr(Palette.ACCENT_DIM));
        s.setColor(ImGuiCol.SeparatorActive, abgr(Palette.ACCENT));

        s.setColor(ImGuiCol.ResizeGrip, transparent);
        s.setColor(ImGuiCol.ResizeGripHovered, abgr(Palette.ACCENT_DIM));
        s.setColor(ImGuiCol.ResizeGripActive, abgr(Palette.ACCENT));

        s.setColor(ImGuiCol.ScrollbarBg, transparent);
        s.setColor(ImGuiCol.ScrollbarGrab, abgr(Palette.BG_RAISED));
        s.setColor(ImGuiCol.ScrollbarGrabHovered, abgr(Palette.BG_RAISED_HOVER));
        s.setColor(ImGuiCol.ScrollbarGrabActive, abgr(Palette.ACCENT_DIM));

        s.setColor(ImGuiCol.Tab, abgr(Palette.BG_RAISED));
        s.setColor(ImGuiCol.TabHovered, abgr(Palette.BG_RAISED_HOVER));
        s.setColor(ImGuiCol.TabSelected, abgr(Palette.ACCENT));
        s.setColor(ImGuiCol.TabSelectedOverline, transparent);
        s.setColor(ImGuiCol.TabDimmed, abgr(Palette.BG_RAISED));
        s.setColor(ImGuiCol.TabDimmedSelected, abgr(Palette.ACCENT_DIM));
        s.setColor(ImGuiCol.TabDimmedSelectedOverline, transparent);

        s.setColor(ImGuiCol.DockingPreview, abgr(Palette.ACCENT, 0x70));
        s.setColor(ImGuiCol.DockingEmptyBg, abgr(Palette.BG_BASE));

        s.setColor(ImGuiCol.PlotLines, abgr(Palette.ACCENT));
        s.setColor(ImGuiCol.PlotLinesHovered, abgr(Palette.ACCENT_HOVER));
        s.setColor(ImGuiCol.PlotHistogram, abgr(Palette.ACCENT));
        s.setColor(ImGuiCol.PlotHistogramHovered, abgr(Palette.ACCENT_HOVER));

        s.setColor(ImGuiCol.TableHeaderBg, abgr(Palette.BG_RAISED));
        s.setColor(ImGuiCol.TableBorderStrong, abgr(Palette.LINE_GRID));
        s.setColor(ImGuiCol.TableBorderLight, abgr(Palette.LINE_GRID));
        s.setColor(ImGuiCol.TableRowBg, transparent);
        s.setColor(ImGuiCol.TableRowBgAlt, abgr(Palette.TEXT_PRIMARY, 0x08));

        s.setColor(ImGuiCol.DragDropTarget, abgr(Palette.ACCENT));
        s.setColor(ImGuiCol.NavHighlight, abgr(Palette.ACCENT));
        s.setColor(ImGuiCol.NavWindowingHighlight, abgr(Palette.ACCENT));
        s.setColor(ImGuiCol.NavWindowingDimBg, abgr(Palette.BG_BASE, 0xA0));
    }

    private static void applySizes(ImGuiStyle s, float scale) {
        s.setWindowRounding(0); // docked panels sit edge to edge
        s.setChildRounding(6 * scale);
        s.setPopupRounding(6 * scale);
        s.setFrameRounding(4 * scale);
        s.setGrabRounding(4 * scale);
        s.setTabRounding(4 * scale);
        s.setScrollbarRounding(6 * scale);

        s.setWindowBorderSize(0);
        s.setChildBorderSize(0);
        s.setPopupBorderSize(0);
        s.setFrameBorderSize(0);
        s.setTabBorderSize(0);
        s.setDockingSeparatorSize(Math.max(1, 2 * scale));

        s.setWindowPadding(10 * scale, 10 * scale);
        s.setFramePadding(8 * scale, 4 * scale);
        s.setItemSpacing(8 * scale, 6 * scale);
        s.setItemInnerSpacing(6 * scale, 4 * scale);
        s.setCellPadding(6 * scale, 3 * scale);
        s.setIndentSpacing(14 * scale);
        s.setScrollbarSize(10 * scale);
        s.setGrabMinSize(10 * scale);
        s.setSeparatorTextBorderSize(1);
    }
}
