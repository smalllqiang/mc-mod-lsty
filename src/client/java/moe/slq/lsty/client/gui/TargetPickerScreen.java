package moe.slq.lsty.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import moe.slq.lsty.client.highlight.HighlightQuery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 方块 / 实体注册表选择器。点击即加入编辑中的查询，可以连续添加多个。
 */
public class TargetPickerScreen extends MasaScreen {
	private static final int ROW_HEIGHT = 24;

	private final QueryEditScreen parent;
	private final boolean blockKind;
	private final HighlightQuery draft;

	private EditBox searchField;
	private MasaButton doneButton;
	private int listX;
	private int listY;
	private int listW;
	private int listH;
	private int scroll;
	private boolean draggingScrollbar;
	private List<TargetEntry> allEntries = List.of();
	private List<TargetEntry> filteredEntries = List.of();
	private Component error;

	public TargetPickerScreen(QueryEditScreen parent, boolean blockKind, HighlightQuery draft) {
		super(Component.translatable(blockKind ? "lsty.gui.pick_block" : "lsty.gui.pick_entity"));
		this.parent = parent;
		this.blockKind = blockKind;
		this.draft = draft;
	}

	@Override
	protected int preferredWidth() {
		return 500;
	}

	@Override
	protected int preferredHeight() {
		return 420;
	}

	@Override
	protected void layout() {
		this.ensureEntries();

		this.searchField = this.addRenderableWidget(new EditBox(
				this.font,
				this.panelX + 12, this.panelY + 40,
				this.panelWidth - 24, 20,
				Component.empty()
		));
		this.searchField.setMaxLength(64);
		this.searchField.setBordered(false);
		this.searchField.setTextColor(MasaStyle.TEXT);
		this.searchField.setTextShadow(false);
		this.searchField.setHint(Component.translatable("lsty.gui.search"));
		this.searchField.setResponder(value -> {
			this.rebuildFiltered();
			this.scroll = 0;
		});
		this.rebuildFiltered();

		this.listX = this.panelX + 12;
		this.listY = this.panelY + 70;
		this.listW = this.panelWidth - 24;
		this.listH = this.panelBottom() - 40 - this.listY;

		this.doneButton = this.addRenderableWidget(new MasaButton(
				this.panelRight() - 90, this.panelBottom() - 30, 78, 20,
				Component.translatable("lsty.gui.done"),
				this::close,
				true
		));
	}

	private void ensureEntries() {
		if (!this.allEntries.isEmpty()) {
			return;
		}

		List<TargetEntry> entries = new ArrayList<>();
		if (this.blockKind) {
			for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
				if (id.getPath().equals("air")) {
					continue;
				}
				Block block = BuiltInRegistries.BLOCK.getValue(id);
				if (block == null || block == Blocks.AIR) {
					continue;
				}
				ItemStack icon = MasaIcons.of(block.asItem());
				if (icon.isEmpty() && Minecraft.getInstance().level != null) {
					icon = MasaIcons.of(Items.BARRIER);
				}
				entries.add(new TargetEntry(id.toString(), block.getName(), icon, (id + " " + block.getName().getString()).toLowerCase()));
			}
		} else {
			for (Identifier id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
				EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
				if (type == null) {
					continue;
				}
				ItemStack icon = SpawnEggItem.byId(type)
						.map(holder -> MasaIcons.of(holder.value()))
						.orElseGet(() -> MasaIcons.of(Items.BARRIER));
				entries.add(new TargetEntry(id.toString(), type.getDescription(), icon, (id + " " + type.getDescription().getString()).toLowerCase()));
			}
		}

		entries.sort(Comparator.comparing(TargetEntry::id));
		this.allEntries = entries;
		this.rebuildFiltered();
	}

	private void rebuildFiltered() {
		String query = this.searchField == null ? "" : this.searchField.getValue().trim().toLowerCase();
		if (query.isEmpty()) {
			this.filteredEntries = this.allEntries;
			return;
		}

		List<TargetEntry> filtered = new ArrayList<>();
		for (TargetEntry entry : this.allEntries) {
			if (entry.search().contains(query)) {
				filtered.add(entry);
			}
		}
		this.filteredEntries = filtered;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		MasaStyle.field(graphics, this.searchField.getX() - 4, this.searchField.getY() - 2, this.searchField.getWidth() + 8, this.searchField.getHeight() + 4, this.searchField.isFocused());

		graphics.fill(this.listX, this.listY, this.listX + this.listW, this.listY + this.listH, 0xFF111111);
		graphics.outline(this.listX, this.listY, this.listW, this.listH, MasaStyle.BORDER);

		if (this.filteredEntries.isEmpty()) {
			MasaStyle.textCenter(graphics, Component.translatable("lsty.gui.no_results"), this.listX + this.listW / 2, this.listY + this.listH / 2 - 4, MasaStyle.TEXT_DISABLED);
		} else {
			graphics.enableScissor(this.listX + 1, this.listY + 1, this.listX + this.listW - 1, this.listY + this.listH - 1);
			int rowY = this.listY + 2 - this.scroll;
			for (int i = 0; i < this.filteredEntries.size(); i++) {
				if (rowY + ROW_HEIGHT >= this.listY && rowY <= this.listY + this.listH) {
					this.renderEntry(graphics, this.filteredEntries.get(i), i, rowY, mouseX, mouseY);
				}
				rowY += ROW_HEIGHT;
			}
			graphics.disableScissor();
		}

		if (this.filteredContentHeight() > this.listH) {
			MasaStyle.scrollbar(graphics, this.listX + this.listW - 7, this.listY + 2, 6, this.listH - 4, this.filteredContentHeight(), this.listH, this.scroll);
		}

		MasaStyle.text(
				graphics,
				Component.translatable("lsty.gui.picker.count", this.draft.blockIds().size(), this.draft.entityIds().size()),
				this.panelX + 12, this.panelBottom() - 24,
				MasaStyle.TEXT_DIM
		);

		if (this.error != null) {
			MasaStyle.text(graphics, this.error, this.panelX + 12, this.panelBottom() - 12, MasaStyle.ERROR);
		}
	}

	private void renderEntry(GuiGraphicsExtractor graphics, TargetEntry entry, int index, int rowY, int mouseX, int mouseY) {
		int x = this.listX + 2;
		int width = this.listW - 10;
		boolean hovered = this.isInside(mouseX, mouseY, x, rowY, width, ROW_HEIGHT - 2);
		boolean added = this.blockKind ? this.draft.hasBlockId(entry.id()) : this.draft.hasEntityId(entry.id());

		graphics.fill(x, rowY, x + width, rowY + ROW_HEIGHT - 2, hovered ? MasaStyle.ROW_HOVER : (index & 1) == 1 ? MasaStyle.ROW_ALT : MasaStyle.ROW);
		MasaIcons.draw(graphics, entry.icon(), x + 2, rowY + 3, MasaStyle.BORDER_LIGHT);

		String name = this.font.plainSubstrByWidth(entry.name().getString(), width - 110);
		graphics.text(this.font, name, x + 22, rowY + 3, added ? MasaStyle.SUCCESS : MasaStyle.TEXT, false);
		String id = this.font.plainSubstrByWidth(entry.id(), width - 110);
		graphics.text(this.font, id, x + 22, rowY + 13, MasaStyle.TEXT_DISABLED, false);

		Component status = Component.translatable(added ? "lsty.gui.picker.added" : "lsty.gui.picker.add");
		MasaStyle.textRight(graphics, status, x + width - 8, rowY + 8, added ? MasaStyle.SUCCESS : MasaStyle.TEXT_DIM);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}

		if (event.button() != 1) {
			return false;
		}

		if (this.filteredContentHeight() > this.listH
				&& this.isInside(event.x(), event.y(), this.listX + this.listW - 9, this.listY + 2, 8, this.listH - 4)) {
			this.draggingScrollbar = true;
			this.updateScrollFromMouse(event.y());
			return true;
		}

		if (!this.isInside(event.x(), event.y(), this.listX, this.listY, this.listW, this.listH)) {
			return false;
		}

		int rowY = this.listY + 2 - this.scroll;
		for (TargetEntry entry : this.filteredEntries) {
			if (this.isInside(event.x(), event.y(), this.listX + 2, rowY, this.listW - 10, ROW_HEIGHT - 2)) {
				boolean added = this.blockKind ? this.draft.addBlockId(entry.id()) : this.draft.addEntityId(entry.id());
				if (!added) {
					boolean already = this.blockKind ? this.draft.hasBlockId(entry.id()) : this.draft.hasEntityId(entry.id());
					this.error = already
							? Component.translatable("lsty.gui.picker.already")
							: Component.translatable("lsty.gui.picker.limit");
				} else {
					this.error = null;
				}
				return true;
			}
			rowY += ROW_HEIGHT;
		}

		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
			return true;
		}

		if (this.isInside(mouseX, mouseY, this.listX, this.listY, this.listW, this.listH)) {
			this.scroll = MasaStyle.clampScroll(this.scroll - (int) Math.round(scrollY * 28.0), this.filteredContentHeight(), this.listH);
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
		int thumbH = MasaStyle.scrollbarThumbHeight(trackH, this.filteredContentHeight(), this.listH);
		int maxScroll = Math.max(0, this.filteredContentHeight() - this.listH);
		if (maxScroll == 0 || trackH <= thumbH) {
			this.scroll = 0;
		} else {
			double progress = (mouseY - trackY - thumbH / 2.0) / (trackH - thumbH);
			this.scroll = Math.clamp((int) Math.round(progress * maxScroll), 0, maxScroll);
		}
	}

	private int filteredContentHeight() {
		return this.filteredEntries.size() * ROW_HEIGHT + 4;
	}

	private void close() {
		this.minecraft.gui.setScreen(this.parent);
	}

	@Override
	public void onClose() {
		this.close();
	}

	private record TargetEntry(String id, Component name, ItemStack icon, String search) {
	}
}
