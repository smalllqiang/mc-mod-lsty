package moe.slq.lsty.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 所有 Masa 风格界面的公共壳：深色遮罩 + 居中的面板 + 子控件。
 */
public abstract class MasaScreen extends Screen {
	protected int panelX;
	protected int panelY;
	protected int panelWidth;
	protected int panelHeight;

	protected MasaScreen(Component title) {
		super(title);
	}

	protected int preferredWidth() {
		return 560;
	}

	protected int preferredHeight() {
		return 430;
	}

	@Override
	protected void init() {
		super.init();
		this.panelWidth = Math.max(160, Math.min(this.preferredWidth(), this.width - 16));
		this.panelHeight = Math.max(120, Math.min(this.preferredHeight(), this.height - 16));
		this.panelX = (this.width - this.panelWidth) / 2;
		this.panelY = (this.height - this.panelHeight) / 2;
		this.layout();
	}

	protected abstract void layout();

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, this.width, this.height, MasaStyle.OVERLAY);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		float partialTick = graphics.partialTicks();
		MasaStyle.panel(graphics, this.panelX, this.panelY, this.panelWidth, this.panelHeight);
		MasaStyle.header(graphics, this.title, this.panelX, this.panelY, this.panelWidth);
		this.renderContent(graphics, mouseX, mouseY, partialTick);
		super.extractRenderState(graphics);
		this.renderOverlay(graphics, mouseX, mouseY, partialTick);
	}

	protected void renderContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
	}

	protected void renderOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
	}

	protected int panelRight() {
		return this.panelX + this.panelWidth;
	}

	protected int panelBottom() {
		return this.panelY + this.panelHeight;
	}

	protected boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	protected void drawFooter(GuiGraphicsExtractor graphics, Component left, Component right) {
		MasaStyle.footer(graphics, this.panelX, this.panelBottom() - 26, this.panelWidth, left, right);
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}
}
