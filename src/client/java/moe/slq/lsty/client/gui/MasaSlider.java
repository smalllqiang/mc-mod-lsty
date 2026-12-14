package moe.slq.lsty.client.gui;

import java.util.function.DoubleConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Masa 风格的横向滑块，当前用于亮度。
 */
public class MasaSlider extends AbstractWidget {
	private final double min;
	private final double max;
	private final double step;
	private final DoubleConsumer onChange;
	private double value;

	public MasaSlider(int x, int y, int width, int height, double min, double max, double step, double value, DoubleConsumer onChange) {
		super(x, y, width, height, Component.empty());
		this.min = min;
		this.max = max;
		this.step = step;
		this.onChange = onChange;
		this.value = Math.clamp(value, min, max);
	}

	public double value() {
		return this.value;
	}

	public void setValue(double value) {
		this.value = Math.clamp(value, this.min, this.max);
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int trackLeft = this.getX() + 3;
		int trackRight = this.getRight() - 3;
		int trackY = this.getBottom() - 7;
		double progress = (this.value - this.min) / (this.max - this.min);
		int knobCenter = trackLeft + (int) Math.round((trackRight - trackLeft) * progress);

		graphics.fill(this.getX(), this.getY(), this.getRight(), this.getBottom(), MasaStyle.FIELD);
		graphics.outline(this.getX(), this.getY(), this.width, this.height, this.isHoveredOrFocused() ? MasaStyle.BORDER_LIGHT : MasaStyle.BORDER);
		graphics.fill(trackLeft, trackY, trackRight, trackY + 4, 0xFF2A2A2A);
		graphics.fill(trackLeft, trackY, knobCenter, trackY + 4, MasaStyle.ACCENT);
		graphics.fill(knobCenter - 4, this.getY() + 9, knobCenter + 4, this.getBottom() - 2, MasaStyle.ACCENT);

		String label = Math.round(this.value * 100.0) + "%";
		graphics.text(Minecraft.getInstance().font, label, this.getRight() - 5 - Minecraft.getInstance().font.width(label), this.getY() + 2, MasaStyle.TEXT, false);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		this.updateFromMouse(event.x());
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		this.updateFromMouse(event.x());
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isLeft()) {
			this.setValue(this.value - (this.max - this.min) / 20.0);
			this.onChange.accept(this.value);
			return true;
		}
		if (event.isRight()) {
			this.setValue(this.value + (this.max - this.min) / 20.0);
			this.onChange.accept(this.value);
			return true;
		}
		return false;
	}

	private void updateFromMouse(double mouseX) {
		double progress = (mouseX - (this.getX() + 3)) / Math.max(1.0, this.width - 6);
		double raw = this.min + Math.clamp(progress, 0.0, 1.0) * (this.max - this.min);
		if (this.step > 0.0) {
			raw = Math.round(raw / this.step) * this.step;
		}
		this.value = Math.clamp(raw, this.min, this.max);
		this.onChange.accept(this.value);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
