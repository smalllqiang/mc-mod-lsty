package moe.slq.lsty.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * MaLiLib / Masa 系列模组那种深色、扁平、细边框的 UI 风格。
 */
public final class MasaStyle {
	public static final int OVERLAY = 0xB4000000;
	public static final int PANEL = 0xF0181818;
	public static final int PANEL_BORDER = 0xFF3C3C3C;
	public static final int HEADER = 0xFF232323;
	public static final int FOOTER = 0xFF141414;
	public static final int ROW = 0xFF1D1D1D;
	public static final int ROW_ALT = 0xFF191919;
	public static final int ROW_HOVER = 0xFF272727;
	public static final int ROW_SELECTED = 0xFF1D2C3D;
	public static final int FIELD = 0xFF0E0E0E;
	public static final int BORDER = 0xFF343434;
	public static final int BORDER_LIGHT = 0xFF505050;
	public static final int ACCENT = 0xFF4C9AFF;
	public static final int ACCENT_DARK = 0xFF24527F;
	public static final int TEXT = 0xFFE8E8E8;
	public static final int TEXT_DIM = 0xFF9A9A9A;
	public static final int TEXT_DISABLED = 0xFF666666;
	public static final int ERROR = 0xFFFF6B6B;
	public static final int SUCCESS = 0xFF67D98B;
	public static final int GOLD = 0xFFE8C15A;

	private MasaStyle() {
	}

	public static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		graphics.fill(x, y, x + width, y + height, PANEL);
		graphics.fill(x + 1, y + 1, x + width - 1, y + 31, HEADER);
		graphics.fill(x + 1, y + 1, x + width - 1, y + 2, ACCENT);
		graphics.outline(x, y, width, height, PANEL_BORDER);
	}

	public static void header(GuiGraphicsExtractor graphics, Component title, int x, int y, int width) {
		Font font = Minecraft.getInstance().font;
		String label = font.plainSubstrByWidth(title.getString(), Math.max(20, width - 80));
		graphics.text(font, label, x + 12, y + 11, TEXT, false);
		graphics.text(font, Component.literal("LSTY"), x + width - 12 - font.width("LSTY"), y + 11, ACCENT, false);
	}

	public static void footer(GuiGraphicsExtractor graphics, int x, int y, int width, Component left, Component right) {
		Font font = Minecraft.getInstance().font;
		graphics.fill(x + 1, y, x + width - 1, y + 1, BORDER);
		graphics.fill(x + 1, y + 1, x + width - 1, y + 25, FOOTER);
		int rightWidth = font.width(right);
		String leftLabel = font.plainSubstrByWidth(left.getString(), Math.max(20, width - 32 - rightWidth));
		graphics.text(font, leftLabel, x + 10, y + 9, TEXT_DIM, false);
		graphics.text(font, right, x + width - 10 - rightWidth, y + 9, TEXT_DIM, false);
	}

	public static void text(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
		graphics.text(Minecraft.getInstance().font, text, x, y, color, false);
	}

	public static void textRight(GuiGraphicsExtractor graphics, Component text, int right, int y, int color) {
		Font font = Minecraft.getInstance().font;
		graphics.text(font, text, right - font.width(text), y, color, false);
	}

	public static void textCenter(GuiGraphicsExtractor graphics, Component text, int centerX, int y, int color) {
		Font font = Minecraft.getInstance().font;
		graphics.text(font, text, centerX - font.width(text) / 2, y, color, false);
	}

	public static void row(GuiGraphicsExtractor graphics, int x, int y, int width, int height, boolean hovered, boolean alternate) {
		graphics.fill(x, y, x + width, y + height, hovered ? ROW_HOVER : alternate ? ROW_ALT : ROW);
		graphics.fill(x, y + height - 1, x + width, y + height, 0xFF252525);
	}

	public static void checkbox(GuiGraphicsExtractor graphics, int x, int y, int size, boolean checked, boolean hovered) {
		graphics.fill(x, y, x + size, y + size, hovered ? 0xFF383838 : 0xFF222222);
		graphics.outline(x, y, size, size, checked ? ACCENT : BORDER_LIGHT);
		if (checked) {
			graphics.fill(x + 3, y + 3, x + size - 3, y + size - 3, ACCENT);
		}
	}

	public static void field(GuiGraphicsExtractor graphics, int x, int y, int width, int height, boolean focused) {
		graphics.fill(x, y, x + width, y + height, FIELD);
		graphics.outline(x, y, width, height, focused ? ACCENT : BORDER);
	}

	public static void textButton(GuiGraphicsExtractor graphics, Component label, int x, int y, int width, int height, boolean hovered, int color) {
		graphics.fill(x, y, x + width, y + height, hovered ? 0xFF303030 : 0x00000000);
		graphics.outline(x, y, width, height, hovered ? BORDER_LIGHT : 0x00000000);
		textCenter(graphics, label, x + width / 2, y + (height - 8) / 2, color);
	}

	public static void scrollbar(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int contentHeight, int viewHeight, int scroll) {
		if (contentHeight <= viewHeight || viewHeight <= 0) {
			return;
		}

		graphics.fill(x, y, x + width, y + height, 0xFF101010);
		int thumbHeight = scrollbarThumbHeight(height, contentHeight, viewHeight);
		int thumbY = scrollbarThumbY(y, height, contentHeight, viewHeight, scroll);
		graphics.fill(x + 1, thumbY, x + width - 1, thumbY + thumbHeight, ACCENT_DARK);
		graphics.fill(x + 1, thumbY, x + width - 1, thumbY + 1, ACCENT);
	}

	public static int scrollbarThumbHeight(int trackHeight, int contentHeight, int viewHeight) {
		if (contentHeight <= viewHeight || contentHeight <= 0) {
			return trackHeight;
		}
		return Math.max(16, trackHeight * viewHeight / contentHeight);
	}

	public static int scrollbarThumbY(int trackY, int trackHeight, int contentHeight, int viewHeight, int scroll) {
		int thumbHeight = scrollbarThumbHeight(trackHeight, contentHeight, viewHeight);
		int maxScroll = Math.max(1, contentHeight - viewHeight);
		return trackY + (trackHeight - thumbHeight) * Math.clamp(scroll, 0, maxScroll) / maxScroll;
	}

	public static int clampScroll(int scroll, int contentHeight, int viewHeight) {
		return Math.clamp(scroll, 0, Math.max(0, contentHeight - viewHeight));
	}
}
