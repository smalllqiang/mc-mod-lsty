package moe.slq.lsty.client.highlight;

import java.util.Locale;

import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * 高亮颜色的解析 / 格式化 / 亮度处理。
 */
public final class HighlightColors {
	/** 原生 Glowing 的默认颜色（白色）。 */
	public static final int DEFAULT_COLOR = 0xFFFFFF;

	/** 命令和 UI 里可以点选的常用颜色。 */
	public static final int[] PRESETS = {
		0xFFFFFF, 0xFF5555, 0xFF9A3C, 0xFFD84A, 0x62D96B,
		0x45D6D6, 0x4C9AFF, 0xA46BFF, 0xFF6BD6, 0xB0B0B0
	};

	private HighlightColors() {
	}

	/**
	 * 解析 {@code #RRGGBB}、{@code RRGGBB}、{@code #RGB} 或 {@code RGB}。
	 *
	 * @return 解析出的 RGB 值，非法时返回 -1
	 */
	public static int parseHex(String input) {
		if (input == null) {
			return -1;
		}

		String value = input.trim();
		if (value.startsWith("#")) {
			value = value.substring(1);
		}

		try {
			return switch (value.length()) {
				case 3 -> {
					int r = Integer.parseInt(value.substring(0, 1), 16) * 17;
					int g = Integer.parseInt(value.substring(1, 2), 16) * 17;
					int b = Integer.parseInt(value.substring(2, 3), 16) * 17;
					yield r << 16 | g << 8 | b;
				}
				case 6 -> Integer.parseInt(value, 16) & 0xFFFFFF;
				default -> -1;
			};
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	public static String toHex(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	public static int opaque(int rgb) {
		return 0xFF000000 | (rgb & 0xFFFFFF);
	}

	/** 把 RGB 按比例压暗，用于实体原版描边（原版会强制 alpha 为 255）。 */
	public static int scaleRgb(int rgb, float factor) {
		float clamped = Mth.clamp(factor, 0.0F, 1.0F);
		int r = Math.round(ARGB.red(rgb) * clamped);
		int g = Math.round(ARGB.green(rgb) * clamped);
		int b = Math.round(ARGB.blue(rgb) * clamped);
		return ARGB.color(r, g, b);
	}

	/** 给方块描边加上由亮度决定的 alpha。 */
	public static int withBrightnessAlpha(int rgb, float brightness, int minimumAlpha) {
		int alpha = Math.max(minimumAlpha, Math.round(255.0F * Mth.clamp(brightness, 0.0F, 1.0F)));
		return withAlpha(rgb, alpha);
	}

	public static int withAlpha(int rgb, int alpha) {
		return ARGB.color(Mth.clamp(alpha, 0, 255), ARGB.red(rgb), ARGB.green(rgb), ARGB.blue(rgb));
	}
}
