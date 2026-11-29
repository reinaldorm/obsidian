package dev.obsidian.client.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.RegistryMetaHelper;
import com.moulberry.flashback.configuration.FlashbackConfigV1;
import com.moulberry.flashback.screen.EditReplayScreen;
import com.moulberry.flashback.screen.ReplaySummary;
import com.moulberry.flashback.screen.select_replay.ReplaySorting;
import dev.obsidian.ObsidianClient;
import dev.obsidian.client.replay.ReplayScanner;
import dev.obsidian.client.ui.UiDraw;
import dev.obsidian.replay.ReplayBrowserModel;
import dev.obsidian.replay.ReplayFormat;
import dev.obsidian.replay.ReplayItem;
import dev.obsidian.replay.SortMode;
import dev.obsidian.ui.Palette;
import dev.obsidian.ui.TextInput;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Obsidian's replacement for Flashback's "Select Replay" screen: a searchable replay library on the left and
 * the selected replay's details and actions on the right. Styled per {@code docs/design.md}.
 */
public class ReplayBrowserScreen extends Screen {

    private static final int HEADER_H = 30;
    private static final int FOOTER_H = 24;
    private static final int PAD = 8;
    private static final int GAP = 6;
    private static final int ROW_H = 30;
    private static final int THUMB = 22;
    private static final long DOUBLE_CLICK_MS = 300;

    private enum ButtonKind { PRIMARY, SECONDARY, FIELD, DISABLED }

    private record UiButton(float x, float y, float w, float h, MutableComponent label, ButtonKind kind, Runnable action) {
        boolean contains(double mx, double my) {
            return UiDraw.inside(mx, my, this.x, this.y, this.w, this.h);
        }
    }

    private final Screen parent;
    private final Path folder;
    private final boolean isSubfolder;
    private final LinkedHashMap<String, LinkedHashSet<String>> currentNamespaces;
    private final ReplayBrowserModel<ReplayScanner.Entry> model;
    private final TextInput search = new TextInput(64);
    private final Map<String, FaviconTexture> thumbnails = new HashMap<>();
    private final List<UiButton> buttons = new ArrayList<>();
    private UiButton sortDirection;

    private CompletableFuture<List<ReplayItem<ReplayScanner.Entry>>> pending;
    private double scroll;
    private String lastClickKey;
    private long lastClickTime;

    // List geometry from the last layout, used for hit testing.
    private float listX, listY, listW, listH;

    public ReplayBrowserScreen(Screen parent, Path folder) {
        super(Component.literal("Replays"));
        this.parent = parent;
        this.folder = folder;
        this.isSubfolder = !folder.toAbsolutePath().normalize().equals(Flashback.getReplayFolder().toAbsolutePath().normalize());
        this.currentNamespaces = RegistryMetaHelper.calculateNamespacesForRegistries();
        FlashbackConfigV1 config = Flashback.getConfig();
        this.model = new ReplayBrowserModel<>(fromFlashback(config.internal.replaySorting), config.internal.sortDescending);
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void added() {
        super.added();
        this.reload();
    }

    @Override
    public void removed() {
        this.closeThumbnails();
        super.removed();
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void reload() {
        this.pending = ReplayScanner.scan(this.folder, this.currentNamespaces);
    }

    private void pollScan() {
        if (this.pending == null || !this.pending.isDone()) {
            return;
        }
        List<ReplayItem<ReplayScanner.Entry>> items;
        try {
            items = this.pending.join();
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.error("Failed to load replays", e);
            items = List.of();
        }
        this.pending = null;
        String keep = this.model.selected() == null ? null : this.model.selected().key();
        this.model.setItems(items);
        this.rebuildThumbnails(items);
        if (keep != null) {
            for (ReplayItem<ReplayScanner.Entry> item : this.model.visible()) {
                if (item.key().equals(keep)) {
                    this.model.select(item);
                }
            }
        }
    }

    private void rebuildThumbnails(List<ReplayItem<ReplayScanner.Entry>> items) {
        this.closeThumbnails();
        for (ReplayItem<ReplayScanner.Entry> item : items) {
            byte[] bytes = item.payload().iconBytes();
            if (bytes == null) {
                continue;
            }
            FaviconTexture texture = FaviconTexture.forWorld(this.minecraft.getTextureManager(),
                "obsidian-replay/" + this.folder.resolve(item.key()));
            try {
                texture.upload(NativeImage.read(bytes));
                this.thumbnails.put(item.key(), texture);
            } catch (Throwable t) {
                ObsidianClient.LOGGER.warn("Invalid thumbnail in replay {}", item.key(), t);
                texture.close();
            }
        }
    }

    private void closeThumbnails() {
        this.thumbnails.values().forEach(FaviconTexture::close);
        this.thumbnails.clear();
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, Palette.BG_BASE);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.pollScan();
        this.buttons.clear();
        this.renderBackground(g, mouseX, mouseY, partialTick);

        int panelW = Math.max(150, Math.min(280, Math.round(this.width * 0.32f)));
        this.listX = PAD;
        this.listY = HEADER_H + GAP;
        this.listW = this.width - PAD * 2 - GAP - panelW;
        this.listH = this.height - HEADER_H - FOOTER_H - GAP * 2;

        this.renderHeader(g, mouseX, mouseY);
        this.renderList(g, mouseX, mouseY);
        this.renderDetails(g, this.listX + this.listW + GAP, this.listY, panelW, this.listH, mouseX, mouseY);
        this.renderFooter(g, mouseX, mouseY);

        for (UiButton button : this.buttons) {
            this.renderButton(g, button, mouseX, mouseY);
        }
        this.drawSortArrow(g, this.sortDirection, this.model.descending());
        this.renderRowTooltip(g, mouseX, mouseY);
    }

    private void renderHeader(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, this.width, HEADER_H, Palette.BG_SURFACE);

        String titleText = this.isSubfolder ? this.folder.getFileName().toString() : "Replays";
        int titleEnd = UiDraw.text(g, UiDraw.title(titleText), PAD + 4, 10, Palette.TEXT_PRIMARY);
        if (this.model.isLoaded()) {
            UiDraw.text(g, UiDraw.body(ReplayFormat.replayCount(this.model.totalReplays())), titleEnd + 6, 12, Palette.TEXT_MUTED);
        }

        // Right side, laid out right-to-left: sort direction, sort mode, search.
        float right = this.width - PAD;
        float h = 18;
        float y = (HEADER_H - h) / 2f;

        this.sortDirection = new UiButton(right - h, y, h, h, UiDraw.body(""), ButtonKind.FIELD, this::toggleSortDirection);
        this.buttons.add(this.sortDirection);
        right -= h + 4;

        MutableComponent sortLabel = UiDraw.body("Sort: " + this.model.sortMode().label());
        float sortW = Math.max(UiDraw.width(UiDraw.body("Sort: Length")), UiDraw.width(sortLabel)) + 16;
        this.buttons.add(new UiButton(right - sortW, y, sortW, h, sortLabel, ButtonKind.FIELD, this::cycleSortMode));
        right -= sortW + 6;

        float searchW = Math.max(90, Math.min(170, right - titleEnd - 60));
        float sx = right - searchW;
        UiDraw.roundRect(g, sx, y, searchW, h, 4, Palette.CONTROL);
        int textY = (int) y + 5;
        if (this.search.isEmpty()) {
            UiDraw.text(g, UiDraw.body("Search replays…"), (int) sx + 9, textY, Palette.TEXT_MUTED);
        }
        MutableComponent typed = UiDraw.fit(this.search.text(), UiDraw.FONT_BODY, (int) searchW - 16);
        int caretX = this.search.isEmpty() ? (int) sx + 7 : UiDraw.text(g, typed, (int) sx + 7, textY, Palette.TEXT_PRIMARY) + 1;
        if ((Util.getMillis() / 500) % 2 == 0) {
            UiDraw.roundRect(g, caretX, y + 4, 1, h - 8, 0, Palette.ACCENT);
        }
    }

    private void renderList(GuiGraphics g, int mouseX, int mouseY) {
        UiDraw.roundRect(g, this.listX, this.listY, this.listW, this.listH, 6, Palette.BG_SURFACE);
        List<ReplayItem<ReplayScanner.Entry>> rows = this.model.visible();
        int cx = (int) (this.listX + this.listW / 2);
        int cy = (int) (this.listY + this.listH / 2);

        if (!this.model.isLoaded()) {
            UiDraw.textCentered(g, UiDraw.body("Loading replays…"), cx, cy - 4, Palette.TEXT_MUTED);
            return;
        }
        if (this.model.isEmptyLibrary()) {
            UiDraw.textCentered(g, UiDraw.bold(this.isSubfolder ? "This folder is empty" : "No replays yet"), cx, cy - 22, Palette.TEXT_PRIMARY);
            UiDraw.textCentered(g, UiDraw.body("Record one in game, or load a replay file."), cx, cy - 8, Palette.TEXT_MUTED);
            MutableComponent label = UiDraw.body("Load replay file…");
            float w = UiDraw.width(label) + 20;
            this.buttons.add(new UiButton(cx - w / 2, cy + 8, w, 18, label, ButtonKind.FIELD, this::loadFromFile));
            return;
        }
        if (rows.isEmpty()) {
            UiDraw.textCentered(g, UiDraw.body("No replays match \"" + this.search.text() + "\"."), cx, cy - 12, Palette.TEXT_MUTED);
            MutableComponent label = UiDraw.body("Clear search");
            float w = UiDraw.width(label) + 20;
            this.buttons.add(new UiButton(cx - w / 2, cy + 2, w, 18, label, ButtonKind.FIELD, () -> this.setQuery("")));
            return;
        }

        float contentH = rows.size() * ROW_H + 8;
        float maxScroll = Math.max(0, contentH - this.listH);
        this.scroll = Math.max(0, Math.min(maxScroll, this.scroll));
        boolean scrollbar = maxScroll > 0;
        float rowX = this.listX + 4;
        float rowW = this.listW - 8 - (scrollbar ? 5 : 0);

        g.enableScissor((int) this.listX, (int) this.listY + 2, (int) (this.listX + this.listW), (int) (this.listY + this.listH) - 2);
        ReplayItem<ReplayScanner.Entry> selected = this.model.selected();
        boolean listHovered = UiDraw.inside(mouseX, mouseY, this.listX, this.listY, this.listW, this.listH);
        for (int i = 0; i < rows.size(); i++) {
            float rowY = (float) (this.listY + 4 + i * ROW_H - this.scroll);
            if (rowY + ROW_H < this.listY || rowY > this.listY + this.listH) {
                continue;
            }
            ReplayItem<ReplayScanner.Entry> item = rows.get(i);
            boolean isSelected = selected != null && selected.key().equals(item.key());
            boolean hovered = listHovered && UiDraw.inside(mouseX, mouseY, rowX, rowY, rowW, ROW_H - 2);
            this.renderRow(g, item, rowX, rowY, rowW, ROW_H - 2, isSelected, hovered);
        }
        g.disableScissor();

        if (scrollbar) {
            float trackX = this.listX + this.listW - 6;
            float trackH = this.listH - 8;
            float thumbH = Math.max(16, trackH * this.listH / contentH);
            float thumbY = (float) (this.listY + 4 + (trackH - thumbH) * (this.scroll / maxScroll));
            UiDraw.roundRect(g, trackX, this.listY + 4, 3, trackH, 1.5f, Palette.BG_RAISED);
            UiDraw.roundRect(g, trackX, thumbY, 3, thumbH, 1.5f, Palette.BG_RAISED_HOVER);
        }
    }

    private void renderRow(GuiGraphics g, ReplayItem<ReplayScanner.Entry> item, float x, float y, float w, float h,
                           boolean selected, boolean hovered) {
        int background = selected ? Palette.ACCENT : hovered ? Palette.BG_RAISED : Palette.BG_SURFACE;
        if (background != Palette.BG_SURFACE) {
            UiDraw.roundRect(g, x, y, w, h, 4, background);
        }
        int primary = Palette.TEXT_PRIMARY;
        int secondary = selected ? Palette.withAlpha(Palette.TEXT_PRIMARY, 0xC0) : Palette.TEXT_MUTED;
        int nameColor = item.canOpen() ? primary : secondary;

        float tx = x + 4;
        float ty = y + (h - THUMB) / 2f;
        if (item.isFolder()) {
            this.drawFolderGlyph(g, tx, ty, THUMB, selected ? Palette.withAlpha(Palette.TEXT_PRIMARY, 0x60) : Palette.BG_RAISED_HOVER, background);
        } else {
            this.drawThumbnail(g, item, tx, ty, THUMB, 3, background);
        }

        int textX = (int) (tx + THUMB + 7);
        int right = (int) (x + w - 7);
        String rightTop;
        String rightBottom;
        String subtitle;
        if (item.isFolder()) {
            rightTop = "";
            rightBottom = "";
            subtitle = ReplayFormat.replayCount(item.replayCount());
        } else {
            rightTop = ReplayFormat.duration(item.durationTicks());
            rightBottom = ReplayFormat.shortDate(item.createdMillis(), Instant.now(), ZoneId.systemDefault());
            if (!item.canOpen()) {
                subtitle = "Different Minecraft version";
            } else {
                subtitle = item.worldName() != null ? item.worldName() : item.key();
            }
        }
        int rightWidth = Math.max(UiDraw.width(UiDraw.body(rightTop)), UiDraw.width(UiDraw.body(rightBottom)));
        int textWidth = right - textX - rightWidth - 8;

        UiDraw.text(g, UiDraw.fit(item.name(), UiDraw.FONT_BOLD, textWidth), textX, (int) y + 5, nameColor);
        UiDraw.text(g, UiDraw.fit(subtitle, UiDraw.FONT_BODY, textWidth), textX, (int) y + 16, secondary);
        UiDraw.textRight(g, UiDraw.body(rightTop), right, (int) y + 5, primary);
        UiDraw.textRight(g, UiDraw.body(rightBottom), right, (int) y + 16, secondary);
    }

    private void drawThumbnail(GuiGraphics g, ReplayItem<ReplayScanner.Entry> item, float x, float y, float size, float radius, int background) {
        FaviconTexture texture = this.thumbnails.get(item.key());
        if (texture == null) {
            UiDraw.roundRect(g, x, y, size, size, radius, Palette.BG_RAISED_HOVER);
            return;
        }
        RenderSystem.enableBlend();
        g.blit(texture.textureLocation(), Math.round(x), Math.round(y), 0, 0, Math.round(size), Math.round(size), Math.round(size), Math.round(size));
        RenderSystem.disableBlend();
        UiDraw.maskCorners(g, Math.round(x), Math.round(y), Math.round(size), Math.round(size), radius, background);
    }

    private void drawFolderGlyph(GuiGraphics g, float x, float y, float size, int color, int background) {
        float bodyH = size * 0.62f;
        float bodyY = y + (size - bodyH) / 2f + 1.5f;
        UiDraw.roundRect(g, x + 1, bodyY - 3, size * 0.42f, 5, 1.5f, color);
        UiDraw.roundRect(g, x + 1, bodyY, size - 2, bodyH, 2.5f, color);
    }

    private void renderDetails(GuiGraphics g, float x, float y, float w, float h, int mouseX, int mouseY) {
        UiDraw.roundRect(g, x, y, w, h, 6, Palette.BG_SURFACE);
        ReplayItem<ReplayScanner.Entry> item = this.model.selected();
        int inner = (int) w - 20;
        int left = (int) x + 10;

        if (item == null) {
            String hint = this.model.isLoaded() && !this.model.visible().isEmpty() ? "Select a replay to see its details." : "";
            this.drawWrapped(g, UiDraw.body(hint), left, (int) (y + h / 2) - 8, inner, Palette.TEXT_MUTED, 3, true);
            return;
        }

        // Identity block: thumbnail + name + world.
        float thumb = h < 200 ? 32 : h < 320 ? 40 : 56;
        if (item.isFolder()) {
            this.drawFolderGlyph(g, left, y + 10, thumb, Palette.BG_RAISED_HOVER, Palette.BG_SURFACE);
        } else {
            this.drawThumbnail(g, item, left, y + 10, thumb, 5, Palette.BG_SURFACE);
        }
        int nameX = (int) (left + thumb + 8);
        int nameW = (int) (x + w - 10) - nameX;
        int nameY = (int) (y + 10 + thumb / 2) - 11;
        UiDraw.text(g, UiDraw.fit(item.name(), UiDraw.FONT_BOLD, nameW), nameX, nameY, Palette.TEXT_PRIMARY);
        String sub = item.isFolder() ? ReplayFormat.replayCount(item.replayCount())
            : item.worldName() != null ? item.worldName() : "Unknown world";
        UiDraw.text(g, UiDraw.fit(sub, UiDraw.FONT_BODY, nameW), nameX, nameY + 13, Palette.TEXT_MUTED);

        float cursor = y + 10 + thumb + 8;

        // Buttons are anchored to the bottom of the panel.
        if (item.isFolder()) {
            this.buttons.add(new UiButton(left, y + h - 10 - 20, inner, 20, UiDraw.bold("Open folder"), ButtonKind.PRIMARY, () -> this.openFolder(item)));
            return;
        }
        float half = (inner - 4) / 2f;
        float buttonsTop = y + h - 8 - 16 - 3 - 20;
        ReplaySummary summary = item.payload().summary();
        if (item.canOpen()) {
            this.buttons.add(new UiButton(left, buttonsTop, inner, 20, UiDraw.bold("Open replay"), ButtonKind.PRIMARY, () -> this.openReplay(summary)));
        } else {
            this.buttons.add(new UiButton(left, buttonsTop, inner, 20, UiDraw.bold("Can't open"), ButtonKind.DISABLED, () -> {}));
        }
        this.buttons.add(new UiButton(left, buttonsTop + 23, half, 16, UiDraw.body("Edit"), ButtonKind.SECONDARY, () -> this.editReplay(summary)));
        this.buttons.add(new UiButton(left + half + 4, buttonsTop + 23, half, 16, UiDraw.body("Delete"), ButtonKind.SECONDARY, () -> this.deleteReplay(item)));

        // Compatibility note takes priority over the less important detail rows.
        List<FormattedCharSequence> note = List.of();
        if (item.status() != ReplayItem.Status.OK && item.statusMessage() != null) {
            note = this.font.split(UiDraw.body(item.statusMessage()), inner);
            note = note.subList(0, Math.min(3, note.size()));
        }
        float noteH = note.isEmpty() ? 0 : note.size() * 10 + 4;

        String version = summary.getReplayMetadata().versionString;
        String[][] rows = {
            {"Recorded", this.recordedText(item, inner - UiDraw.width(UiDraw.body("Recorded")) - 10)},
            {"Length", ReplayFormat.duration(item.durationTicks())},
            {"Size", ReplayFormat.fileSize(item.fileSizeBytes())},
            {"Version", version == null ? "Unknown" : version},
            {"File", item.key()},
        };
        int rowH = 12;
        float available = buttonsTop - 6 - cursor - noteH;
        boolean heading = available >= 22 + rows.length * rowH + 6;
        float chrome = heading ? 22 + 6 : 6 + 4;
        int shown = (int) Math.max(0, Math.min(rows.length, Math.floor((available - chrome) / rowH)));
        if (shown > 0) {
            float cardH = chrome + shown * rowH;
            UiDraw.roundRect(g, x + 6, cursor, w - 12, cardH, 6, Palette.BG_RAISED);
            float rowsTop = cursor + 6;
            if (heading) {
                MutableComponent title = UiDraw.bold("Details");
                UiDraw.text(g, title, left, (int) cursor + 7, Palette.TEXT_PRIMARY);
                UiDraw.roundRect(g, left, cursor + 17.5f, UiDraw.width(title), 1.5f, 0, Palette.ACCENT);
                rowsTop = cursor + 22;
            }
            for (int i = 0; i < shown; i++) {
                int rowY = (int) (rowsTop + i * rowH) + 1;
                MutableComponent label = UiDraw.body(rows[i][0]);
                int labelW = UiDraw.width(label);
                UiDraw.text(g, label, left, rowY, Palette.TEXT_MUTED);
                UiDraw.textRight(g, UiDraw.fit(rows[i][1], UiDraw.FONT_BODY, inner - labelW - 10), (int) (x + w - 10), rowY, Palette.TEXT_BODY);
            }
            cursor += cardH + 6;
        }

        int noteColor = item.canOpen() ? Palette.TEXT_BODY : Palette.TEXT_MUTED;
        for (int i = 0; i < note.size(); i++) {
            g.drawString(this.font, note.get(i), left, (int) cursor + i * 10, noteColor, false);
        }
    }

    private String recordedText(ReplayItem<ReplayScanner.Entry> item, int maxWidth) {
        String full = ReplayFormat.fullDate(item.createdMillis(), ZoneId.systemDefault());
        if (UiDraw.width(UiDraw.body(full)) <= maxWidth) {
            return full;
        }
        return ReplayFormat.shortDate(item.createdMillis(), Instant.now(), ZoneId.systemDefault());
    }

    private void drawWrapped(GuiGraphics g, MutableComponent text, int x, int y, int width, int color, int maxLines, boolean centered) {
        List<FormattedCharSequence> lines = this.font.split(text, width);
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
            FormattedCharSequence line = lines.get(i);
            int lx = centered ? x + (width - this.font.width(line)) / 2 : x;
            g.drawString(this.font, line, lx, y + i * 10, color, false);
        }
    }

    private void renderFooter(GuiGraphics g, int mouseX, int mouseY) {
        int top = this.height - FOOTER_H;
        g.fill(0, top, this.width, this.height, Palette.BG_TOOLBAR);

        float right = this.width - PAD;
        float h = 16;
        float y = top + (FOOTER_H - h) / 2f;
        String[] labels = {"Back", "Flashback options", "Load replay file…"};
        Runnable[] actions = {this::onClose, () -> Flashback.openConfigScreen(this), this::loadFromFile};
        for (int i = 0; i < labels.length; i++) {
            MutableComponent label = UiDraw.body(labels[i]);
            float w = UiDraw.width(label) + 14;
            this.buttons.add(new UiButton(right - w, y, w, h, label, ButtonKind.SECONDARY, actions[i]));
            right -= w + 2;
        }

        String hint = this.hintText();
        UiDraw.text(g, UiDraw.fit(hint, UiDraw.FONT_BODY, (int) right - PAD - 8), PAD + 4, top + 8, Palette.TEXT_MUTED);
    }

    private String hintText() {
        ReplayItem<ReplayScanner.Entry> item = this.model.selected();
        if (item == null) {
            return "Type to search replays.";
        }
        if (item.isFolder()) {
            return "Double-click to open the folder.";
        }
        if (!item.canOpen()) {
            return "Recorded on another Minecraft version.";
        }
        return "Double-click or press Enter to open.";
    }

    /** Arrow drawn as shapes (Sora has no arrow glyph): stem plus a triangular head, pointing down or up. */
    private void drawSortArrow(GuiGraphics g, UiButton b, boolean down) {
        float cx = b.x() + b.w() / 2f;
        float top = b.y() + 4.5f;
        float bottom = b.y() + b.h() - 4.5f;
        UiDraw.roundRect(g, cx - 0.6f, top + (down ? 0 : 2), 1.2f, bottom - top - 2, 0.6f, Palette.TEXT_BODY);
        int steps = 4;
        for (int i = 0; i < steps; i++) {
            float half = 0.6f + i * 0.9f;
            float rowY = down ? bottom - 1 - i * 0.9f : top + i * 0.9f;
            UiDraw.roundRect(g, cx - half, rowY, half * 2, 1.0f, 0, Palette.TEXT_BODY);
        }
    }

    private void renderButton(GuiGraphics g, UiButton b, int mouseX, int mouseY) {
        boolean hovered = b.contains(mouseX, mouseY);
        int fill;
        int text;
        switch (b.kind()) {
            case PRIMARY -> {
                fill = hovered ? Palette.ACCENT_HOVER : Palette.ACCENT;
                text = Palette.TEXT_PRIMARY;
            }
            case FIELD -> {
                fill = hovered ? Palette.CONTROL_HOVER : Palette.CONTROL;
                text = Palette.TEXT_BODY;
            }
            case DISABLED -> {
                fill = Palette.BG_RAISED;
                text = Palette.TEXT_MUTED;
            }
            default -> {
                fill = hovered ? Palette.CONTROL_HOVER : Palette.CONTROL;
                text = hovered ? Palette.TEXT_PRIMARY : Palette.TEXT_BODY;
            }
        }
        if (fill != 0) {
            UiDraw.roundRect(g, b.x(), b.y(), b.w(), b.h(), 4, fill);
        }
        int textY = Math.round(b.y() + (b.h() - 8) / 2f);
        UiDraw.textCentered(g, b.label(), Math.round(b.x() + b.w() / 2f), textY, text);
    }

    private void renderRowTooltip(GuiGraphics g, int mouseX, int mouseY) {
        ReplayItem<ReplayScanner.Entry> item = this.rowAt(mouseX, mouseY);
        if (item != null && item.status() != ReplayItem.Status.OK && item.statusMessage() != null) {
            List<FormattedCharSequence> lines = this.font.split(UiDraw.body(item.statusMessage()), 170);
            int tw = 0;
            for (FormattedCharSequence line : lines) {
                tw = Math.max(tw, this.font.width(line));
            }
            int boxW = tw + 14;
            int boxH = lines.size() * 10 + 10;
            int bx = Math.min(mouseX + 10, this.width - boxW - 4);
            int by = Math.min(mouseY + 10, this.height - boxH - 4);
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            UiDraw.roundRect(g, bx, by, boxW, boxH, 5, Palette.BG_RAISED_HOVER);
            for (int i = 0; i < lines.size(); i++) {
                g.drawString(this.font, lines.get(i), bx + 7, by + 6 + i * 10, Palette.TEXT_PRIMARY, false);
            }
            g.pose().popPose();
        }
    }

    // ---------------------------------------------------------------- input

    @Nullable
    private ReplayItem<ReplayScanner.Entry> rowAt(double mouseX, double mouseY) {
        if (!UiDraw.inside(mouseX, mouseY, this.listX, this.listY, this.listW, this.listH)) {
            return null;
        }
        int index = (int) Math.floor((mouseY - this.listY - 4 + this.scroll) / ROW_H);
        List<ReplayItem<ReplayScanner.Entry>> rows = this.model.visible();
        return index >= 0 && index < rows.size() ? rows.get(index) : null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        for (UiButton b : List.copyOf(this.buttons)) {
            if (b.contains(mouseX, mouseY) && b.kind() != ButtonKind.DISABLED) {
                this.click();
                b.action().run();
                return true;
            }
        }
        ReplayItem<ReplayScanner.Entry> item = this.rowAt(mouseX, mouseY);
        if (item != null) {
            long now = Util.getMillis();
            boolean doubleClick = item.key().equals(this.lastClickKey) && now - this.lastClickTime < DOUBLE_CLICK_MS;
            this.model.select(item);
            this.lastClickKey = item.key();
            this.lastClickTime = now;
            if (doubleClick) {
                this.activate(item);
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (UiDraw.inside(mouseX, mouseY, this.listX, this.listY, this.listW, this.listH)) {
            this.scroll -= scrollY * ROW_H;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> {
                if (!this.search.isEmpty()) {
                    this.setQuery("");
                } else {
                    this.onClose();
                }
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> this.moveSelection(1);
            case GLFW.GLFW_KEY_UP -> this.moveSelection(-1);
            case GLFW.GLFW_KEY_PAGE_DOWN -> this.moveSelection(Math.max(1, (int) (this.listH / ROW_H) - 1));
            case GLFW.GLFW_KEY_PAGE_UP -> this.moveSelection(-Math.max(1, (int) (this.listH / ROW_H) - 1));
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                ReplayItem<ReplayScanner.Entry> item = this.model.selected();
                if (item != null) {
                    this.click();
                    this.activate(item);
                }
            }
            case GLFW.GLFW_KEY_DELETE -> {
                ReplayItem<ReplayScanner.Entry> item = this.model.selected();
                if (item != null && !item.isFolder()) {
                    this.deleteReplay(item);
                }
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                boolean changed = hasControlDown() ? this.search.deleteWord() : this.search.backspace();
                if (changed) {
                    this.applySearch();
                }
            }
            default -> {
                return super.keyPressed(key, scanCode, modifiers);
            }
        }
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (this.search.type(c)) {
            this.applySearch();
            return true;
        }
        return false;
    }

    private void moveSelection(int delta) {
        this.model.moveSelection(delta);
        int index = this.model.selectedIndex();
        if (index >= 0) {
            float top = index * ROW_H;
            float bottom = top + ROW_H + 8;
            if (top < this.scroll) {
                this.scroll = top;
            } else if (bottom > this.scroll + this.listH) {
                this.scroll = bottom - this.listH;
            }
        }
    }

    private void setQuery(String query) {
        this.search.clear();
        for (char c : query.toCharArray()) {
            this.search.type(c);
        }
        this.applySearch();
    }

    private void applySearch() {
        this.model.setQuery(this.search.text());
        this.scroll = 0;
    }

    private void click() {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    // ---------------------------------------------------------------- actions

    private void activate(ReplayItem<ReplayScanner.Entry> item) {
        if (item.isFolder()) {
            this.openFolder(item);
        } else if (item.canOpen()) {
            this.openReplay(item.payload().summary());
        }
    }

    private void openFolder(ReplayItem<ReplayScanner.Entry> item) {
        this.minecraft.setScreen(new ReplayBrowserScreen(this, item.payload().folder()));
    }

    private void openReplay(ReplaySummary summary) {
        if (!summary.canOpen()) {
            return;
        }
        if (summary.hasNamespaceMismatch()) {
            Component message = RegistryMetaHelper.createMismatchWarning(this.currentNamespaces, summary.getReplayMetadata().namespacesForRegistries);
            this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
                if (confirmed) {
                    this.startReplay(summary);
                } else {
                    this.minecraft.setScreen(this);
                }
            }, Component.translatable("flashback.screen_registry_mismatch"), message,
                Component.translatable("selectWorld.backupJoinSkipButton"), CommonComponents.GUI_CANCEL));
        } else {
            this.startReplay(summary);
        }
    }

    private void startReplay(ReplaySummary summary) {
        this.minecraft.forceSetScreen(new GenericMessageScreen(Component.translatable("flashback.select_replay.data_read")));
        Flashback.openReplayWorld(summary.getPath());
    }

    private void editReplay(ReplaySummary summary) {
        this.minecraft.setScreen(new EditReplayScreen(this, summary));
    }

    private void deleteReplay(ReplayItem<ReplayScanner.Entry> item) {
        ReplaySummary summary = item.payload().summary();
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                try {
                    Files.delete(summary.getPath());
                    this.model.select(null);
                } catch (IOException e) {
                    SystemToast.onWorldDeleteFailure(this.minecraft, summary.getReplayId());
                    ObsidianClient.LOGGER.error("Failed to delete replay {}", summary.getReplayId(), e);
                }
            }
            this.minecraft.setScreen(this);
        }, Component.literal("Delete \"" + item.name() + "\"?"),
            Component.literal("The replay file will be deleted permanently. This can't be undone."),
            Component.literal("Delete replay"), CommonComponents.GUI_CANCEL));
    }

    private void loadFromFile() {
        Flashback.openReplayFromFileBrowser();
    }

    private void cycleSortMode() {
        this.setSort(this.model.sortMode().next(), this.model.descending());
    }

    private void toggleSortDirection() {
        this.setSort(this.model.sortMode(), !this.model.descending());
    }

    private void setSort(SortMode mode, boolean descending) {
        this.model.setSort(mode, descending);
        FlashbackConfigV1 config = Flashback.getConfig();
        config.internal.replaySorting = toFlashback(mode);
        config.internal.sortDescending = descending;
        config.delayedSaveToDefaultFolder();
    }

    // Flashback's sort enum and ours list the same orders in the same sequence; share the saved preference.
    private static SortMode fromFlashback(ReplaySorting sorting) {
        SortMode[] modes = SortMode.values();
        return sorting != null && sorting.ordinal() < modes.length ? modes[sorting.ordinal()] : SortMode.CREATED;
    }

    private static ReplaySorting toFlashback(SortMode mode) {
        ReplaySorting[] values = ReplaySorting.values();
        return mode.ordinal() < values.length ? values[mode.ordinal()] : ReplaySorting.CREATED_DATE;
    }
}
