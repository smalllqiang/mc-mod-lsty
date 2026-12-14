package moe.slq.lsty.client.gui;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * 通用 Masa 风格确认框。
 */
public class ConfirmScreen extends MasaScreen {
	private final Screen parent;
	private final Component message;
	private final Runnable onConfirm;

	public ConfirmScreen(Screen parent, Component title, Component message, Runnable onConfirm) {
		super(title);
		this.parent = parent;
		this.message = message;
		this.onConfirm = onConfirm;
	}

	@Override
	protected int preferredWidth() {
		return 360;
	}

	@Override
	protected int preferredHeight() {
		return 156;
	}

	@Override
	protected void layout() {
		int buttonY = this.panelBottom() - 30;
		this.addRenderableWidget(new MasaButton(
				this.panelRight() - 88, buttonY, 74, 20,
				Component.translatable("lsty.gui.cancel"),
				this::close
		));
		this.addRenderableWidget(new MasaButton(
				this.panelRight() - 168, buttonY, 74, 20,
				Component.translatable("lsty.gui.confirm"),
				this::confirm,
				true
		));
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		List<FormattedCharSequence> lines = this.font.split(this.message, this.panelWidth - 40);
		int y = this.panelY + 48;
		for (FormattedCharSequence line : lines) {
			graphics.centeredText(this.font, line, this.panelX + this.panelWidth / 2, y, MasaStyle.TEXT);
			y += 11;
		}
	}

	private void confirm() {
		this.onConfirm.run();
		this.close();
	}

	private void close() {
		this.minecraft.gui.setScreen(this.parent);
	}

	@Override
	public void onClose() {
		this.close();
	}
}
