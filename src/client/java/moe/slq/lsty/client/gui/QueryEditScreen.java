package moe.slq.lsty.client.gui;

import java.util.ArrayList;
import java.util.List;

import moe.slq.lsty.client.highlight.HighlightColors;
import moe.slq.lsty.client.highlight.HighlightManager;
import moe.slq.lsty.client.highlight.HighlightQuery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 单条查询的编辑界面。编辑的是一份副本，点保存才写回管理器。
 */
public class QueryEditScreen extends MasaScreen {
	private static final int TARGET_ROW_HEIGHT = 24;

	private final Screen parent;
	private final HighlightQuery original;
	private final boolean isNew;
	private final HighlightQuery draft;

	private EditBox nameField;
	private EditBox maxField;
	private EditBox rangeField;
	private EditBox colorField;
	private MasaSlider brightnessSlider;

	private int targetListX;
	private int targetListY;
	private int targetListW;
	private int targetListH;
	private int scroll;
	private boolean draggingScrollbar;
	private List<TargetRef> targetRefs = List.of();
	private boolean targetsDirty = true;

	private int swatchX;
	private int swatchY;
	private int maxRangeY;
	private int colorY;
	private int brightnessY;
	private Component error;

	public QueryEditScreen(Screen parent, HighlightQuery query) {
		super(Component.translatable(query == null ? "lsty.gui.new_query" : "lsty.gui.edit_query"));
		this.parent = parent;
		this.original = query;
		this.isNew = query == null;
		this.draft = query == null
				? new HighlightQuery(HighlightManager.getInstance().suggestName())
				: query.copy();
	}

	@Override
	protected int preferredWidth() {
		return 580;
	}

	@Override
	protected int preferredHeight() {
		return 440;
	}

	@Override
	protected void layout() {
		int fieldX = this.panelX + 90;
		int fieldWidth = this.panelWidth - 100;

		this.nameField = this.addRenderableWidget(new EditBox(this.font, fieldX, this.panelY + 40, fieldWidth, 20, Component.empty()));
		this.nameField.setMaxLength(HighlightQuery.MAX_NAME_LENGTH);
		this.nameField.setBordered(false);
		this.nameField.setTextColor(MasaStyle.TEXT);
		this.nameField.setTextShadow(false);
		this.nameField.setValue(this.draft.getName());

		int addY = this.panelY + 58;
		this.addRenderableWidget(new MasaButton(
				this.panelRight() - 174, addY, 80, 18,
				Component.translatable("lsty.gui.add_block"),
				() -> this.openPicker(true)
		));
		this.addRenderableWidget(new MasaButton(
				this.panelRight() - 90, addY, 80, 18,
				Component.translatable("lsty.gui.add_entity"),
				() -> this.openPicker(false)
		));

		this.targetListX = this.panelX + 12;
		this.targetListY = this.panelY + 84;
		this.targetListW = this.panelWidth - 24;

		this.maxRangeY = this.panelBottom() - 102;
		this.colorY = this.panelBottom() - 78;
		this.brightnessY = this.panelBottom() - 54;
		this.targetListH = Math.max(24, this.maxRangeY - 6 - this.targetListY);

		this.maxField = this.addRenderableWidget(new EditBox(this.font, this.panelX + 84, this.maxRangeY, 64, 20, Component.empty()));
		this.maxField.setMaxLength(5);
		this.maxField.setBordered(false);
		this.maxField.setTextColor(MasaStyle.TEXT);
		this.maxField.setTextShadow(false);
		this.maxField.setValue(Integer.toString(this.draft.maxCount()));

		int rangeX = Math.min(this.panelX + 260, this.panelRight() - 64);
		this.rangeField = this.addRenderableWidget(new EditBox(this.font, rangeX, this.maxRangeY, 56, 20, Component.empty()));
		this.rangeField.setMaxLength(2);
		this.rangeField.setBordered(false);
		this.rangeField.setTextColor(MasaStyle.TEXT);
		this.rangeField.setTextShadow(false);
		this.rangeField.setValue(Integer.toString(this.draft.rangeChunks()));

		this.colorField = this.addRenderableWidget(new EditBox(this.font, this.panelX + 84, this.colorY, 64, 20, Component.empty()));
		this.colorField.setMaxLength(7);
		this.colorField.setBordered(false);
		this.colorField.setTextColor(MasaStyle.TEXT);
		this.colorField.setTextShadow(false);
		this.colorField.setValue(HighlightColors.toHex(this.draft.color()));

		this.swatchX = this.panelX + 155;
		this.swatchY = this.colorY + 2;

		this.brightnessSlider = this.addRenderableWidget(new MasaSlider(
				fieldX, this.brightnessY, this.panelWidth - 100, 18,
				0.0, 1.0, 0.01, this.draft.brightness(),
				value -> this.draft.setBrightness((float) value)
		));

		int buttonY = this.panelBottom() - 34;
		this.addRenderableWidget(new MasaButton(
				this.panelRight() - 168, buttonY, 72, 20,
				Component.translatable("lsty.gui.cancel"),
				this::close
		));
		this.addRenderableWidget(new MasaButton(
				this.panelRight() - 90, buttonY, 78, 20,
				Component.translatable("lsty.gui.save"),
				this::save,
				true
		));

		this.targetsDirty = true;
		this.rebuildTargets();
	}

	@Override
	public void tick() {
		super.tick();
		if (this.targetsDirty) {
			this.rebuildTargets();
		}
		this.scroll = MasaStyle.clampScroll(this.scroll, this.targetContentHeight(), this.targetListH);
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		MasaStyle.text(graphics, Component.translatable("lsty.gui.name"), this.panelX + 12, this.panelY + 46, MasaStyle.TEXT_DIM);
		this.drawField(graphics, this.nameField);

		MasaStyle.text(graphics, Component.translatable("lsty.gui.targets"), this.panelX + 12, this.panelY + 64, MasaStyle.TEXT_DIM);

		graphics.fill(this.targetListX, this.targetListY, this.targetListX + this.targetListW, this.targetListY + this.targetListH, 0xFF111111);
		graphics.outline(this.targetListX, this.targetListY, this.targetListW, this.targetListH, MasaStyle.BORDER);

		if (this.targetRefs.isEmpty()) {
			MasaStyle.textCenter(
					graphics,
					Component.translatable("lsty.gui.no_targets"),
					this.targetListX + this.targetListW / 2,
					this.targetListY + this.targetListH / 2 - 4,
					MasaStyle.TEXT_DISABLED
			);
		} else {
			graphics.enableScissor(this.targetListX + 1, this.targetListY + 1, this.targetListX + this.targetListW - 1, this.targetListY + this.targetListH - 1);
			int rowY = this.targetListY + 2 - this.scroll;
			for (TargetRef ref : this.targetRefs) {
				if (rowY + TARGET_ROW_HEIGHT >= this.targetListY && rowY <= this.targetListY + this.targetListH) {
					this.renderTargetRow(graphics, ref, this.targetListX + 2, rowY, this.targetListW - 10, mouseX, mouseY);
				}
				rowY += TARGET_ROW_HEIGHT;
			}
			graphics.disableScissor();
		}

		if (this.targetContentHeight() > this.targetListH) {
			MasaStyle.scrollbar(graphics, this.targetListX + this.targetListW - 7, this.targetListY + 2, 6, this.targetListH - 4, this.targetContentHeight(), this.targetListH, this.scroll);
		}

		// 最大数量 / 范围
		MasaStyle.text(graphics, Component.translatable("lsty.gui.max_count"), this.panelX + 12, this.maxRangeY + 6, MasaStyle.TEXT_DIM);
		this.drawField(graphics, this.maxField);
		MasaStyle.text(graphics, Component.translatable("lsty.gui.range"), this.panelX + 160, this.maxRangeY + 6, MasaStyle.TEXT_DIM);
		this.drawField(graphics, this.rangeField);

		// 颜色
		MasaStyle.text(graphics, Component.translatable("lsty.gui.color"), this.panelX + 12, this.colorY + 6, MasaStyle.TEXT_DIM);
		this.drawField(graphics, this.colorField);
		this.drawColorSwatches(graphics, mouseX, mouseY);

		// 亮度
		MasaStyle.text(graphics, Component.translatable("lsty.gui.brightness"), this.panelX + 12, this.brightnessY + 6, MasaStyle.TEXT_DIM);

		if (this.error != null) {
			String message = this.font.plainSubstrByWidth(this.error.getString(), Math.max(20, this.panelWidth - 24));
			graphics.text(this.font, message, this.panelX + 12, this.panelBottom() - 13, MasaStyle.ERROR, false);
		}
	}

	private void drawField(GuiGraphicsExtractor graphics, EditBox field) {
		MasaStyle.field(
				graphics,
				field.getX() - 4, field.getY() - 2,
				field.getWidth() + 8, field.getHeight() + 4,
				field.isFocused()
		);
	}

	private void drawColorSwatches(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		for (int i = 0; i < HighlightColors.PRESETS.length; i++) {
			int x = this.swatchX + i * 18;
			if (x + 14 > this.panelRight() - 8) {
				break;
			}
			int color = HighlightColors.PRESETS[i];
			boolean hovered = this.isInside(mouseX, mouseY, x, this.swatchY, 14, 14);
			boolean selected = (this.draft.color() & 0xFFFFFF) == color;
			graphics.fill(x, this.swatchY, x + 14, this.swatchY + 14, HighlightColors.opaque(color));
			graphics.outline(x, this.swatchY, 14, 14, selected ? MasaStyle.ACCENT : hovered ? MasaStyle.BORDER_LIGHT : MasaStyle.BORDER);
		}
	}

	private void renderTargetRow(GuiGraphicsExtractor graphics, TargetRef ref, int x, int y, int width, int mouseX, int mouseY) {
		boolean hovered = this.isInside(mouseX, mouseY, x, y, width, TARGET_ROW_HEIGHT - 2);
		graphics.fill(x, y, x + width, y + TARGET_ROW_HEIGHT - 2, hovered ? MasaStyle.ROW_HOVER : MasaStyle.ROW);
		MasaIcons.draw(graphics, ref.icon(), x + 2, y + 3, MasaStyle.BORDER_LIGHT);

		String name = this.font.plainSubstrByWidth(ref.name().getString(), width - 70);
		graphics.text(this.font, name, x + 22, y + 3, MasaStyle.TEXT, false);
		String id = this.font.plainSubstrByWidth(ref.id(), width - 70);
		graphics.text(this.font, id, x + 22, y + 13, MasaStyle.TEXT_DISABLED, false);

		int removeX = x + width - 18;
		boolean removeHovered = this.isInside(mouseX, mouseY, removeX, y + 3, 14, 14);
		MasaStyle.textButton(graphics, Component.literal("X"), removeX, y + 3, 14, 14, removeHovered, MasaStyle.ERROR);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}

		if (event.button() != 1) {
			return false;
		}

		if (this.targetContentHeight() > this.targetListH
				&& this.isInside(event.x(), event.y(), this.targetListX + this.targetListW - 9, this.targetListY + 2, 8, this.targetListH - 4)) {
			this.draggingScrollbar = true;
			this.updateScrollFromMouse(event.y());
			return true;
		}

		for (int i = 0; i < HighlightColors.PRESETS.length; i++) {
			int x = this.swatchX + i * 18;
			if (x + 14 > this.panelRight() - 8) {
				break;
			}
			if (this.isInside(event.x(), event.y(), x, this.swatchY, 14, 14)) {
				this.colorField.setValue(HighlightColors.toHex(HighlightColors.PRESETS[i]));
				this.draft.setColor(HighlightColors.PRESETS[i]);
				this.error = null;
				return true;
			}
		}

		if (this.isInside(event.x(), event.y(), this.targetListX, this.targetListY, this.targetListW, this.targetListH)) {
			int rowY = this.targetListY + 2 - this.scroll;
			for (TargetRef ref : this.targetRefs) {
				int removeX = this.targetListX + 2 + this.targetListW - 10 - 18;
				if (this.isInside(event.x(), event.y(), removeX, rowY + 3, 14, 14)) {
					if (ref.block()) {
						this.draft.removeBlockId(ref.id());
					} else {
						this.draft.removeEntityId(ref.id());
					}
					this.targetsDirty = true;
					this.error = null;
					return true;
				}
				rowY += TARGET_ROW_HEIGHT;
			}
		}

		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
			return true;
		}

		if (this.isInside(mouseX, mouseY, this.targetListX, this.targetListY, this.targetListW, this.targetListH)) {
			this.scroll = MasaStyle.clampScroll(this.scroll - (int) Math.round(scrollY * 24.0), this.targetContentHeight(), this.targetListH);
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

	@Override
	public boolean keyPressed(KeyEvent event) {
		return super.keyPressed(event);
	}

	private void updateScrollFromMouse(double mouseY) {
		int trackY = this.targetListY + 2;
		int trackH = this.targetListH - 4;
		int thumbH = MasaStyle.scrollbarThumbHeight(trackH, this.targetContentHeight(), this.targetListH);
		int maxScroll = Math.max(0, this.targetContentHeight() - this.targetListH);
		if (maxScroll == 0 || trackH <= thumbH) {
			this.scroll = 0;
		} else {
			double progress = (mouseY - trackY - thumbH / 2.0) / (trackH - thumbH);
			this.scroll = Mth.clamp((int) Math.round(progress * maxScroll), 0, maxScroll);
		}
	}

	private int targetContentHeight() {
		return this.targetRefs.size() * TARGET_ROW_HEIGHT + 4;
	}

	private void rebuildTargets() {
		List<TargetRef> rebuilt = new ArrayList<>();

		for (String id : this.draft.blockIds()) {
			Identifier identifier = Identifier.tryParse(id);
			Block block = identifier == null ? null : BuiltInRegistries.BLOCK.getValue(identifier);
			Component name = block == null ? Component.literal(id) : block.getName();
			ItemStack icon = block == null ? MasaIcons.of(Items.BARRIER) : iconForBlock(block);
			rebuilt.add(new TargetRef(true, id, name, icon));
		}

		for (String id : this.draft.entityIds()) {
			Identifier identifier = Identifier.tryParse(id);
			EntityType<?> type = identifier == null ? null : BuiltInRegistries.ENTITY_TYPE.getValue(identifier);
			Component name = type == null ? Component.literal(id) : type.getDescription();
			ItemStack icon = type == null
					? MasaIcons.of(Items.BARRIER)
					: SpawnEggItem.byId(type).map(holder -> MasaIcons.of(holder.value())).orElseGet(() -> MasaIcons.of(Items.BARRIER));
			rebuilt.add(new TargetRef(false, id, name, icon));
		}

		this.targetRefs = rebuilt;
		this.targetsDirty = false;
		this.scroll = MasaStyle.clampScroll(this.scroll, this.targetContentHeight(), this.targetListH);
	}

	private static ItemStack iconForBlock(Block block) {
		if (block == Blocks.AIR) {
			return MasaIcons.of(Items.BARRIER);
		}
		ItemStack stack = MasaIcons.of(block.asItem());
		if (stack.isEmpty() && Minecraft.getInstance().level != null) {
			return MasaIcons.of(Items.BARRIER);
		}
		return stack;
	}

	private void openPicker(boolean block) {
		this.syncDraftFromFields();
		this.minecraft.gui.setScreen(new TargetPickerScreen(this, block, this.draft));
	}

	private void syncDraftFromFields() {
		if (this.nameField == null) {
			return;
		}

		this.draft.setName(this.nameField.getValue());

		Integer max = parseInt(this.maxField.getValue());
		if (max != null) {
			this.draft.setMaxCount(max);
		}
		Integer range = parseInt(this.rangeField.getValue());
		if (range != null) {
			this.draft.setRangeChunks(range);
		}
		int color = HighlightColors.parseHex(this.colorField.getValue());
		if (color >= 0) {
			this.draft.setColor(color);
		}
	}

	private void save() {
		String name = this.nameField.getValue().trim();
		if (name.isBlank()) {
			this.error = Component.translatable("lsty.gui.error.name_empty");
			return;
		}

		Integer max = parseInt(this.maxField.getValue());
		if (max == null || max < 1 || max > HighlightQuery.MAX_MAX_COUNT) {
			this.error = Component.translatable("lsty.gui.error.max");
			return;
		}

		Integer range = parseInt(this.rangeField.getValue());
		if (range == null || range < 0 || range > HighlightQuery.MAX_RANGE_CHUNKS) {
			this.error = Component.translatable("lsty.gui.error.range");
			return;
		}

		int color = HighlightColors.parseHex(this.colorField.getValue());
		if (color < 0) {
			this.error = Component.translatable("lsty.gui.error.color");
			return;
		}

		if (this.draft.blockIds().isEmpty() && this.draft.entityIds().isEmpty()) {
			this.error = Component.translatable("lsty.gui.error.targets");
			return;
		}

		HighlightQuery conflict = HighlightManager.getInstance().find(name);
		if (conflict != null && (this.isNew || !name.equals(this.original.getName()))) {
			this.error = Component.translatable("lsty.gui.error.name_exists", name);
			return;
		}

		this.draft.setName(name);
		this.draft.setMaxCount(max);
		this.draft.setRangeChunks(range);
		this.draft.setColor(color);

		HighlightManager manager = HighlightManager.getInstance();
		boolean saved = this.isNew
				? manager.addQuery(this.draft)
				: manager.replaceQuery(this.original.getName(), this.draft);
		if (!saved) {
			this.error = Component.translatable("lsty.gui.error.save");
			return;
		}

		this.minecraft.gui.setScreen(this.parent);
	}

	private static Integer parseInt(String value) {
		try {
			return Integer.parseInt(value.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private void close() {
		this.minecraft.gui.setScreen(this.parent);
	}

	@Override
	public void onClose() {
		this.close();
	}

	private record TargetRef(boolean block, String id, Component name, ItemStack icon) {
	}
}
