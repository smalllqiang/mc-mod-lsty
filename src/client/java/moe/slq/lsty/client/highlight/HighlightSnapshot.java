package moe.slq.lsty.client.highlight;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/**
 * 某一 tick 的一条查询最终会显示出来的结果（已经按最大数量截断）。
 */
public record HighlightSnapshot(
		List<BlockPos> blocks,
		List<Entity> entities,
		int rangeChunks,
		boolean scanning,
		boolean saturated,
		int scannedChunks,
		int totalChunks
) {
	public static final HighlightSnapshot EMPTY = new HighlightSnapshot(List.of(), List.of(), 0, false, false, 0, 0);

	public int highlightedCount() {
		return this.blocks.size() + this.entities.size();
	}
}
