package moe.slq.lsty.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * 物品图标的安全绘制。物品组件在进入世界之前还没有绑定，此时不能构造 ItemStack。
 */
public final class MasaIcons {
	private MasaIcons() {
	}

	public static ItemStack of(ItemLike item) {
		return Minecraft.getInstance().level == null ? ItemStack.EMPTY : new ItemStack(item);
	}

	public static ItemStack of(Holder<Item> item) {
		return Minecraft.getInstance().level == null ? ItemStack.EMPTY : new ItemStack(item.value());
	}

	public static void draw(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int color) {
		if (!stack.isEmpty()) {
			graphics.item(stack, x, y);
			return;
		}

		graphics.fill(x + 2, y + 2, x + 14, y + 14, color);
		graphics.outline(x + 1, y + 1, 14, 14, MasaStyle.BORDER_LIGHT);
	}
}
