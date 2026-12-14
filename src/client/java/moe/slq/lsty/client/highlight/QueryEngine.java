package moe.slq.lsty.client.highlight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * 一条查询在客户端的扫描状态机。
 *
 * <p>扫描按区块做广度优先：从玩家所在区块开始一圈圈向外，区块内的竖直截面也按
 * 玩家所在截面从近到远。每个区块先用 section 的 palette 快速排除，再用
 * {@link PalettedContainer#get} 逐方块比较。整个扫描有每 tick 的时间预算，
 * 并且一旦达到最大高亮数量就提前结束。</p>
 */
public final class QueryEngine {
	private static final int IDLE_REFRESH_TICKS = 400; // 20 秒做一次兜底刷新
	private static final int RETRY_MISSING_CHUNK_TICKS = 100;
	private static final int DIRTY_RESCAN_DELAY = 10;

	private final HighlightQuery query;
	private ClientLevel level;

	private long centerChunk = Long.MIN_VALUE;
	private int resolvedRange = -1;

	private List<BlockPos> currentBlocks = new ArrayList<>();
	private List<BlockPos> scanBlocks = new ArrayList<>();
	private final LongArrayList queue = new LongArrayList();
	private int queueIndex;
	private int totalChunks;
	private int scannedChunks;
	private int missingChunks;
	private boolean scanning;
	private boolean saturated;
	private int cooldown;
	private boolean dirty;

	private int knownMaxCount = -1;
	private boolean blocksDirty = true;
	private final List<BlockPos> sortedBlocks = new ArrayList<>();
	private double lastSortX = Double.NaN;
	private double lastSortY = Double.NaN;
	private double lastSortZ = Double.NaN;

	public QueryEngine(HighlightQuery query) {
		this.query = query;
	}

	public HighlightQuery query() {
		return this.query;
	}

	public boolean isScanning() {
		return this.scanning;
	}

	public int resolvedRange() {
		return Math.max(0, this.resolvedRange);
	}

	public void reset(ClientLevel level) {
		this.level = level;
		this.clearResults();
		this.centerChunk = Long.MIN_VALUE;
		this.resolvedRange = -1;
		this.knownMaxCount = -1;
		this.sortedBlocks.clear();
		this.lastSortX = Double.NaN;
	}

	/** 查询内容 / 开关被修改：把旧结果也一并丢弃，避免短暂显示已删除的目标。 */
	public void invalidate() {
		this.clearResults();
		this.centerChunk = Long.MIN_VALUE;
		this.resolvedRange = -1;
		this.knownMaxCount = -1;
		this.dirty = true;
		this.cooldown = 0;
	}

	private void clearResults() {
		this.currentBlocks.clear();
		this.scanBlocks.clear();
		this.queue.clear();
		this.queueIndex = 0;
		this.totalChunks = 0;
		this.scannedChunks = 0;
		this.missingChunks = 0;
		this.scanning = false;
		this.saturated = false;
		this.cooldown = 0;
		this.dirty = false;
		this.blocksDirty = true;
	}

	public void markDirty() {
		this.dirty = true;
		if (!this.scanning) {
			this.cooldown = 0;
		}
	}

	public void onChunkLoaded(int chunkX, int chunkZ) {
		this.dirty = true;
		if (!this.scanning) {
			this.cooldown = 0;
		}
	}

	public void onChunkUnloaded(int chunkX, int chunkZ) {
		this.currentBlocks.removeIf(pos -> chunkX == pos.getX() >> 4 && chunkZ == pos.getZ() >> 4);
		this.scanBlocks.removeIf(pos -> chunkX == pos.getX() >> 4 && chunkZ == pos.getZ() >> 4);
		this.blocksDirty = true;
		this.dirty = true;
		if (!this.scanning) {
			this.cooldown = 0;
		}
	}

	public void tick(ClientLevel level, LocalPlayer player, int hardRange, long deadlineNanos) {
		if (this.level != level) {
			this.reset(level);
		}

		int configuredRange = this.query.rangeChunks();
		int range = configuredRange <= 0 ? hardRange : Math.min(configuredRange, hardRange);
		range = Mth.clamp(range, 0, HighlightQuery.MAX_RANGE_CHUNKS);
		int previousRange = this.resolvedRange;
		this.resolvedRange = range;

		if (!this.query.isEnabled() || !this.query.hasTargets()) {
			if (!this.currentBlocks.isEmpty() || this.scanning || this.cooldown != 0) {
				this.clearResults();
			}
			return;
		}

		long playerChunk = ChunkPos.pack(player.chunkPosition().x(), player.chunkPosition().z());
		if (this.centerChunk != playerChunk || previousRange != range) {
			this.centerChunk = playerChunk;
			this.sortedBlocks.clear();
			this.blocksDirty = true;
			this.lastSortX = Double.NaN;
			this.startScan();
		}

		if (this.knownMaxCount != this.query.maxCount()) {
			boolean increased = this.query.maxCount() > this.knownMaxCount;
			this.knownMaxCount = this.query.maxCount();
			this.blocksDirty = true;
			if (increased && !this.scanning) {
				this.startScan();
			}
		}

		if (this.cooldown > 0) {
			this.cooldown--;
			return;
		}

		if (!this.scanning) {
			this.startScan();
		}

		while (this.queueIndex < this.queue.size()) {
			if (System.nanoTime() >= deadlineNanos) {
				return;
			}

			long packedChunk = this.queue.getLong(this.queueIndex++);
			int chunkX = ChunkPos.getX(packedChunk);
			int chunkZ = ChunkPos.getZ(packedChunk);

			// 只读已经存在的区块，绝不触发加载 / 生成。
			LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
			if (chunk == null) {
				this.missingChunks++;
				continue;
			}

			this.scannedChunks++;
			this.scanChunk(chunk, player);

			if (this.saturated) {
				this.queueIndex = this.queue.size();
				break;
			}
		}

		if (this.queueIndex >= this.queue.size()) {
			this.finishScan();
		}
	}

	private void startScan() {
		this.scanBlocks = new ArrayList<>();
		this.queue.clear();
		this.queueIndex = 0;
		this.totalChunks = 0;
		this.scannedChunks = 0;
		this.missingChunks = 0;
		this.saturated = false;
		this.scanning = true;

		int centerX = ChunkPos.getX(this.centerChunk);
		int centerZ = ChunkPos.getZ(this.centerChunk);
		int range = this.resolvedRange;

		for (int radius = 0; radius <= range; radius++) {
			if (radius == 0) {
				this.addChunk(centerX, centerZ);
				continue;
			}

			for (int d = -radius; d <= radius; d++) {
				this.addChunk(centerX + d, centerZ - radius);
				this.addChunk(centerX + d, centerZ + radius);
			}
			for (int d = -radius + 1; d <= radius - 1; d++) {
				this.addChunk(centerX - radius, centerZ + d);
				this.addChunk(centerX + radius, centerZ + d);
			}
		}
	}

	private void addChunk(int chunkX, int chunkZ) {
		this.queue.add(ChunkPos.pack(chunkX, chunkZ));
		this.totalChunks++;
	}

	private void finishScan() {
		this.currentBlocks = this.scanBlocks;
		this.scanBlocks = new ArrayList<>();
		this.scanning = false;
		this.blocksDirty = true;

		if (this.dirty) {
			this.dirty = false;
			this.cooldown = DIRTY_RESCAN_DELAY;
		} else if (this.missingChunks > 0) {
			this.cooldown = RETRY_MISSING_CHUNK_TICKS;
		} else {
			this.cooldown = IDLE_REFRESH_TICKS;
		}
	}

	private void scanChunk(LevelChunk chunk, LocalPlayer player) {
		Set<Block> targets = this.query.resolvedBlocks();
		if (targets.isEmpty()) {
			return;
		}

		int chunkX = chunk.getPos().x();
		int chunkZ = chunk.getPos().z();
		int minSectionY = chunk.getMinSectionY();
		int maxSectionY = chunk.getMaxSectionY();
		int playerSectionY = Mth.clamp(
				SectionPos.blockToSectionCoord(player.getBlockY()),
				minSectionY,
				maxSectionY
		);

		LevelChunkSection[] sections = chunk.getSections();
		int maxDistance = Math.max(playerSectionY - minSectionY, maxSectionY - playerSectionY);

		for (int distance = 0; distance <= maxDistance; distance++) {
			if (distance == 0) {
				if (this.scanSection(chunkX, chunkZ, sections, minSectionY, playerSectionY, targets)) {
					return;
				}
			} else {
				int below = playerSectionY - distance;
				if (below >= minSectionY && this.scanSection(chunkX, chunkZ, sections, minSectionY, below, targets)) {
					return;
				}
				int above = playerSectionY + distance;
				if (above <= maxSectionY && this.scanSection(chunkX, chunkZ, sections, minSectionY, above, targets)) {
					return;
				}
			}
		}
	}

	/**
	 * @return true 表示已达到最大数量，应该结束整条查询的扫描
	 */
	private boolean scanSection(
			int chunkX,
			int chunkZ,
			LevelChunkSection[] sections,
			int minSectionY,
			int sectionY,
			Set<Block> targets
	) {
		int index = sectionY - minSectionY;
		if (index < 0 || index >= sections.length) {
			return false;
		}

		LevelChunkSection section = sections[index];
		if (section == null || section.hasOnlyAir()) {
			return false;
		}

		if (!section.maybeHas(state -> targets.contains(state.getBlock()))) {
			return false;
		}

		PalettedContainer<BlockState> states = section.getStates();
		int baseX = chunkX << 4;
		int baseY = sectionY << 4;
		int baseZ = chunkZ << 4;
		int maxCount = this.query.maxCount();

		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					BlockState state = states.get(x, y, z);
					if (!targets.contains(state.getBlock())) {
						continue;
					}

					this.scanBlocks.add(new BlockPos(baseX + x, baseY + y, baseZ + z));
					if (this.scanBlocks.size() >= maxCount) {
						this.saturated = true;
						return true;
					}
				}
			}
		}

		return false;
	}

	/**
	 * 生成当前 tick 实际展示的结果。方块和实体按距离合并后截断到最大数量。
	 */
	public HighlightSnapshot snapshot(ClientLevel level, LocalPlayer player, List<Entity> allEntities) {
		int range = this.resolvedRange();
		if (!this.query.isEnabled() || !this.query.hasTargets()) {
			return new HighlightSnapshot(List.of(), List.of(), range, false, false, 0, 0);
		}

		int maxCount = this.query.maxCount();
		Set<EntityType<?>> entityTargets = this.query.resolvedEntityTypes();
		List<Entity> matchedEntities = new ArrayList<>();

		if (!entityTargets.isEmpty()) {
			int playerChunkX = player.chunkPosition().x();
			int playerChunkZ = player.chunkPosition().z();
			for (Entity entity : allEntities) {
				if (entity.isRemoved() || !entityTargets.contains(entity.getType())) {
					continue;
				}

				ChunkPos entityChunk = entity.chunkPosition();
				if (Math.abs(entityChunk.x() - playerChunkX) > range || Math.abs(entityChunk.z() - playerChunkZ) > range) {
					continue;
				}

				matchedEntities.add(entity);
			}

			matchedEntities.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(player.getX(), player.getY(), player.getZ())));
			if (matchedEntities.size() > maxCount) {
				matchedEntities = new ArrayList<>(matchedEntities.subList(0, maxCount));
			}
		}

		this.refreshSortedBlocks(player, range);
		int sortedSize = Math.min(this.sortedBlocks.size(), maxCount);

		List<BlockPos> resultBlocks = new ArrayList<>();
		List<Entity> resultEntities = new ArrayList<>();
		int blockIndex = 0;
		int entityIndex = 0;

		while (resultBlocks.size() + resultEntities.size() < maxCount) {
			boolean takeEntity;
			if (blockIndex >= sortedSize) {
				takeEntity = true;
			} else if (entityIndex >= matchedEntities.size()) {
				takeEntity = false;
			} else {
				BlockPos block = this.sortedBlocks.get(blockIndex);
				double blockDistance = blockDistanceSqr(block, player);
				double entityDistance = matchedEntities.get(entityIndex).distanceToSqr(player.getX(), player.getY(), player.getZ());
				takeEntity = entityDistance < blockDistance;
			}

			if (takeEntity) {
				if (entityIndex >= matchedEntities.size()) {
					break;
				}
				resultEntities.add(matchedEntities.get(entityIndex++));
			} else {
				if (blockIndex >= sortedSize) {
					break;
				}
				resultBlocks.add(this.sortedBlocks.get(blockIndex++));
			}
		}

		return new HighlightSnapshot(
				List.copyOf(resultBlocks),
				List.copyOf(resultEntities),
				range,
				this.scanning,
				this.saturated,
				this.scannedChunks,
				this.totalChunks
		);
	}

	private void refreshSortedBlocks(LocalPlayer player, int range) {
		double playerX = player.getX();
		double playerY = player.getY();
		double playerZ = player.getZ();

		boolean moved = Double.isNaN(this.lastSortX)
				|| Math.abs(playerX - this.lastSortX) > 4.0
				|| Math.abs(playerY - this.lastSortY) > 4.0
				|| Math.abs(playerZ - this.lastSortZ) > 4.0;

		if (!this.blocksDirty && !moved) {
			return;
		}

		int playerChunkX = player.chunkPosition().x();
		int playerChunkZ = player.chunkPosition().z();
		this.sortedBlocks.clear();

		for (BlockPos pos : this.currentBlocks) {
			if (Math.abs((pos.getX() >> 4) - playerChunkX) > range || Math.abs((pos.getZ() >> 4) - playerChunkZ) > range) {
				continue;
			}
			this.sortedBlocks.add(pos);
		}

		this.sortedBlocks.sort(Comparator.comparingDouble(pos -> blockDistanceSqr(pos, player)));
		this.blocksDirty = false;
		this.lastSortX = playerX;
		this.lastSortY = playerY;
		this.lastSortZ = playerZ;
	}

	private static double blockDistanceSqr(BlockPos pos, LocalPlayer player) {
		double dx = pos.getX() + 0.5 - player.getX();
		double dy = pos.getY() + 0.5 - player.getY();
		double dz = pos.getZ() + 0.5 - player.getZ();
		return dx * dx + dy * dy + dz * dz;
	}
}
