package moe.slq.lsty.client.gui;

import java.util.ArrayList;
import java.util.List;

import moe.slq.lsty.client.highlight.HighlightColors;
import moe.slq.lsty.client.highlight.HighlightManager;
import moe.slq.lsty.client.highlight.HighlightQuery;
import moe.slq.lsty.client.highlight.HighlightSnapshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 主配置界面：一条条查询的增删改 / 启停。
 */
public class HighlightConfigScreen extends MasaScreen {
	private static final int ROW_HEIGHT = 56;

	private int listX;
	private int listY;
	private int listW;
	private int listH;
	private int tabX;
	private int tabY;
	private int tabW;
	private int tabH;
	private int scroll;
	private boolean draggingScrollbar;
	private List<QueryRow> rows = List.of();
	private MasaButton addButton;
	private MasaButton doneButton;

	public HighlightConfigScreen() {
		super(Component.translatable("lsty.gui.title"));
	}

	@Override
	protected int preferredWidth() {
		return 580;
	}

	@Override
	protected int preferredHeight() {
		return 430;
	}

	@Override
	protected void layout() {
		this.tabX = this.panelX + 12;
		this.tabY = this.panelY + 34;
		this.tabW = 96;
		this.tabH = 22;

		this.listX = this.panelX + 12;
		this.listY = this.panelY + 64;
		this.listW = this.panelWidth - 24;
		this.listH = this.panelBottom() - 64 - this.listY;

		this.addButton = this.addRenderableWidget(new MasaButton(
				this.panelX + 12, this.panelBottom() - 56, 100, 20,
				Component.translatable("lsty.gui.add_query"),
				this::addQuery,
				true
		));
		this.doneButton = this.addRenderableWidget(new MasaButton(
				this.panelRight() - 90, this.panelBottom() - 56, 78, 20,
				Component.translatable("lsty.gui.done"),
				this::close
		));

		this.addButton.active = HighlightManager.getInstance().canAddQuery();
		this.rebuildRows();
	}

	@Override
	public void tick() {
		super.tick();
		this.addButton.active = HighlightManager.getInstance().canAddQuery();
		this.rebuildRows();
	}

	private void rebuildRows() {
		int count = HighlightManager.getInstance().queries().size();
		int contentHeight = count * ROW_HEIGHT + 8;
		this.scroll = MasaStyle.clampScroll(this.scroll, contentHeight, this.listH);

		List<QueryRow> rebuilt = new ArrayList<>(count);
		int rowY = this.listY + 4 - this.scroll;
		for (HighlightQuery query : HighlightManager.getInstance().queries()) {
			rebuilt.add(new QueryRow(query, this.listX + 2, rowY, this.listW - 10, ROW_HEIGHT));
			rowY += ROW_HEIGHT;
		}
		this.rows = rebuilt;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// 单个 Tab
		graphics.fill(this.tabX, this.tabY, this.tabX + this.tabW, this.tabY + this.tabH, MasaStyle.ROW_SELECTED);
		graphics.outline(this.tabX, this.tabY, this.tabW, this.tabH, MasaStyle.BORDER);
		graphics.fill(this.tabX + 1, this.tabY + this.tabH - 2, this.tabX + this.tabW - 1, this.tabY + this.tabH, MasaStyle.ACCENT);
		MasaStyle.textCenter(graphics, Component.translatable("lsty.gui.tab.queries"), this.tabX + this.tabW / 2, this.tabY + 7, MasaStyle.TEXT);

		graphics.fill(this.listX, this.listY, this.listX + this.listW, this.listY + this.listH, 0xFF111111);
		graphics.outline(this.listX, this.listY, this.listW, this.listH, MasaStyle.BORDER);

		if (this.rows.isEmpty()) {
			MasaStyle.textCenter(graphics, Component.translatable("lsty.gui.empty"), this.listX + this.listW / 2, this.listY + this.listH / 2 - 12, MasaStyle.TEXT_DIM);
			MasaStyle.textCenter(graphics, Component.translatable("lsty.gui.empty.hint"), this.listX + this.listW / 2, this.listY + this.listH / 2 + 2, MasaStyle.TEXT_DISABLED);
		} else {
			graphics.enableScissor(this.listX + 1, this.listY + 1, this.listX + this.listW - 1, this.listY + this.listH - 1);
			for (int i = 0; i < this.rows.size(); i++) {
				QueryRow row = this.rows.get(i);
				if (row.y + row.height < this.listY || row.y > this.listY + this.listH) {
					continue;
				}
				this.renderRow(graphics, row, i, mouseX, mouseY);
			}
			graphics.disableScissor();
		}

		if (this.contentHeight() > this.listH) {
			MasaStyle.scrollbar(graphics, this.listX + this.listW - 7, this.listY + 2, 6, this.listH - 4, this.contentHeight(), this.listH, this.scroll);
		}

		int blockTotal = 0;
		int entityTotal = 0;
		for (HighlightQuery query : HighlightManager.getInstance().queries()) {
			HighlightSnapshot snapshot = HighlightManager.getInstance().snapshot(query);
			blockTotal += snapshot.blocks().size();
			entityTotal += snapshot.entities().size();
		}

		this.drawFooter(
				graphics,
				Component.translatable("lsty.gui.footer.summary", HighlightManager.getInstance().queries().size(), blockTotal, entityTotal),
				Component.translatable("lsty.gui.footer.esc")
		);
	}

	private void renderRow(GuiGraphicsExtractor graphics, QueryRow row, int index, int mouseX, int mouseY) {
		boolean inList = this.isInside(mouseX, mouseY, this.listX, this.listY, this.listW, this.listH);
		boolean hovered = inList && this.isInside(mouseX, mouseY, row.x, row.y, row.width, row.height);
		HighlightQuery query = row.query;
		HighlightSnapshot snapshot = HighlightManager.getInstance().snapshot(query);

		MasaStyle.row(graphics, row.x, row.y, row.width, row.height, hovered, (index & 1) == 1);

		int checkX = row.x + 8;
		int checkY = row.y + 20;
		MasaStyle.checkbox(graphics, checkX, checkY, 12, query.isEnabled(), hovered);

		int nameColor = query.isEnabled() ? MasaStyle.TEXT : MasaStyle.TEXT_DISABLED;
		String displayName = this.font.plainSubstrByWidth(query.getName(), Math.max(20, row.width - 170));
		MasaStyle.text(graphics, Component.literal(displayName), row.x + 28, row.y + 7, nameColor);

		int contentRight = row.x + row.width - 8;
		MasaStyle.textButton(
				graphics, Component.translatable("lsty.gui.edit"),
				contentRight - 72, row.y + 6, 32, 15,
				this.isInside(mouseX, mouseY, contentRight - 72, row.y + 6, 32, 15),
				MasaStyle.TEXT
		);
		MasaStyle.textButton(
				graphics, Component.translatable("lsty.gui.delete"),
				contentRight - 36, row.y + 6, 32, 15,
				this.isInside(mouseX, mouseY, contentRight - 36, row.y + 6, 32, 15),
				MasaStyle.ERROR
		);

		int swatchX = contentRight - 92;
		graphics.fill(swatchX, row.y + 8, swatchX + 10, row.y + 18, HighlightColors.opaque(query.color()));
		graphics.outline(swatchX, row.y + 8, 10, 10, MasaStyle.BORDER_LIGHT);

		int range = query.rangeChunks() == 0 ? snapshot.rangeChunks() : Math.min(query.rangeChunks(), snapshot.rangeChunks());
		if (range <= 0) {
			range = snapshot.rangeChunks();
		}

		Component meta = Component.translatable(
				"lsty.gui.query.meta",
				query.blockIds().size(),
				query.entityIds().size(),
				range,
				query.maxCount()
		);
		String metaLabel = this.font.plainSubstrByWidth(meta.getString(), Math.max(20, row.width - 140));
		MasaStyle.text(graphics, Component.literal(metaLabel), row.x + 28, row.y + 22, MasaStyle.TEXT_DIM);

		int statusColor = snapshot.scanning() ? MasaStyle.GOLD : snapshot.saturated() ? MasaStyle.SUCCESS : MasaStyle.TEXT_DIM;
		Component live = Component.translatable("lsty.gui.query.live", snapshot.blocks().size(), snapshot.entities().size());
		if (snapshot.scanning()) {
			live = live.copy().append(Component.translatable("lsty.gui.query.scanning", snapshot.scannedChunks(), snapshot.totalChunks()));
		}
		if (!query.hasTargets()) {
			live = Component.translatable("lsty.gui.query.no_targets").withStyle(style -> style.withColor(MasaStyle.ERROR));
			statusColor = MasaStyle.ERROR;
		}
		String liveLabel = this.font.plainSubstrByWidth(live.getString(), Math.max(20, row.width - 140));
		graphics.text(this.font, liveLabel, row.x + 28, row.y + 36, statusColor, false);
	}

	private int contentHeight() {
		return this.rows.size() * ROW_HEIGHT + 8;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}

		if (event.button() != 1) {
			return false;
		}

		if (this.contentHeight() > this.listH
				&& this.isInside(event.x(), event.y(), this.listX + this.listW - 9, this.listY + 2, 8, this.listH - 4)) {
			this.draggingScrollbar = true;
			this.updateScrollFromMouse(event.y());
			return true;
		}

		if (!this.isInside(event.x(), event.y(), this.listX, this.listY, this.listW, this.listH)) {
			return false;
		}

		for (QueryRow row : this.rows) {
			if (!this.isInside(event.x(), event.y(), row.x, row.y, row.width, row.height)) {
				continue;
			}

			if (this.isInside(event.x(), event.y(), row.x + 8, row.y + 18, 16, 16)) {
				row.query.setEnabled(!row.query.isEnabled());
				HighlightManager.getInstance().queryMutated(row.query);
				return true;
			}

			int contentRight = row.x + row.width - 8;
			if (this.isInside(event.x(), event.y(), contentRight - 36, row.y + 6, 32, 15)) {
				this.deleteQuery(row.query);
				return true;
			}

			this.editQuery(row.query);
			return true;
		}

		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
			return true;
		}

		if (this.isInside(mouseX, mouseY, this.listX, this.listY, this.listW, this.listH)) {
			this.scroll = MasaStyle.clampScroll(this.scroll - (int) Math.round(scrollY * 28.0), this.contentHeight(), this.listH);
			this.rebuildRows();
			return true;
		}

		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (this.draggingScrollbar) {
			this.updateScrollFromMouse(event.y());
			return true;
		}

		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		this.draggingScrollbar = false;
		return super.mouseReleased(event);
	}

	private void updateScrollFromMouse(double mouseY) {
		int trackY = this.listY + 2;
		int trackH = this.listH - 4;
		int thumbH = MasaStyle.scrollbarThumbHeight(trackH, this.contentHeight(), this.listH);
		int maxScroll = Math.max(0, this.contentHeight() - this.listH);
		if (maxScroll == 0 || trackH <= thumbH) {
			this.scroll = 0;
		} else {
			double progress = (mouseY - trackY - thumbH / 2.0) / (trackH - thumbH);
			this.scroll = Mth.clamp((int) Math.round(progress * maxScroll), 0, maxScroll);
		}
		this.rebuildRows();
	}

	private void addQuery() {
		if (HighlightManager.getInstance().canAddQuery()) {
			this.minecraft.gui.setScreen(new QueryEditScreen(this, null));
		}
	}

	private void editQuery(HighlightQuery query) {
		this.minecraft.gui.setScreen(new QueryEditScreen(this, query));
	}

	private void deleteQuery(HighlightQuery query) {
		this.minecraft.gui.setScreen(new ConfirmScreen(
				this,
				Component.translatable("lsty.gui.delete.title"),
				Component.translatable("lsty.gui.delete.message", query.getName()),
				() -> HighlightManager.getInstance().removeQuery(query.getName())
		));
	}

	private void close() {
		this.minecraft.gui.setScreen(null);
	}

	@Override
	public void onClose() {
		this.close();
	}

	private record QueryRow(HighlightQuery query, int x, int y, int width, int height) {
	}
}
