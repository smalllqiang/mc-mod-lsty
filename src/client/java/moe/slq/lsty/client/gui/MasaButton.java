package moe.slq.lsty.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 自绘按钮：深色底 + 细边框 + 居中文字。
 */
public class MasaButton extends AbstractWidget {
	private final Runnable onPress;
	private final boolean accent;

	public MasaButton(int x, int y, int width, int height, Component message, Runnable onPress) {
		this(x, y, width, height, message, onPress, false);
	}

	public MasaButton(int x, int y, int width, int height, Component message, Runnable onPress, boolean accent) {
		super(x, y, width, height, message);
		this.onPress = onPress;
		this.accent = accent;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		boolean hovered = this.isHoveredOrFocused();
		int background;
		int border;
		int textColor;

		if (!this.active) {
			background = 0xFF202020;
			border = 0xFF2E2E2E;
			textColor = MasaStyle.TEXT_DISABLED;
		} else if (this.accent) {
			background = hovered ? 0xFF5AA7FF : MasaStyle.ACCENT;
			border = hovered ? 0xFF8CC2FF : MasaStyle.ACCENT;
			textColor = 0xFF0B1624;
		} else {
			background = hovered ? 0xFF333333 : 0xFF282828;
			border = hovered ? MasaStyle.BORDER_LIGHT : MasaStyle.BORDER;
			textColor = MasaStyle.TEXT;
		}

		graphics.fill(this.getX(), this.getY(), this.getRight(), this.getBottom(), background);
		graphics.outline(this.getX(), this.getY(), this.width, this.height, border);

		String label = Minecraft.getInstance().font.plainSubstrByWidth(this.getMessage().getString(), this.width - 8);
		graphics.centeredText(Minecraft.getInstance().font, label, this.getX() + this.width / 2, this.getY() + (this.height - 8) / 2, textColor);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (this.active) {
			this.onPress.run();
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!this.active) {
			return false;
		}

		if (event.isSelection()) {
			this.playDownSound(Minecraft.getInstance().getSoundManager());
			this.onPress.run();
			return true;
		}

		return false;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
