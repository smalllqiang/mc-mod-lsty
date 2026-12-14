package moe.slq.lsty.client.highlight;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import moe.slq.lsty.LstyMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 一条高亮查询。名字是它在命令 / UI 里的唯一标识。
 *
 * <p>目标用注册表 id 字符串保存，这样即使某个模组暂时被移除，配置也不会丢；
 * 真正用于扫描的 {@link Block} / {@link EntityType} 缓存会在需要时重建。</p>
 */
public class HighlightQuery {
	public static final int DEFAULT_MAX_COUNT = 1024;
	public static final int MAX_MAX_COUNT = 65536;
	public static final int MAX_RANGE_CHUNKS = 64;
	public static final int MAX_TARGETS_PER_KIND = 128;
	public static final int MAX_NAME_LENGTH = 48;

	private String name = "";
	private boolean enabled = true;
	private Set<String> blocks = new LinkedHashSet<>();
	private Set<String> entities = new LinkedHashSet<>();
	private int maxCount = DEFAULT_MAX_COUNT;
	/** 0 表示自动：跟随客户端已加载 / 视距允许的范围。 */
	private int rangeChunks = 0;
	private int color = HighlightColors.DEFAULT_COLOR;
	private float brightness = 1.0F;

	private transient Set<Block> blockCache;
	private transient Set<EntityType<?>> entityCache;
	private transient boolean cacheDirty = true;

	public HighlightQuery() {
	}

	public HighlightQuery(String name) {
		this.name = name == null ? "" : name;
	}

	public String getName() {
		return this.name;
	}

	public void setName(String name) {
		this.name = name == null ? "" : name.trim();
		if (this.name.length() > MAX_NAME_LENGTH) {
			this.name = this.name.substring(0, MAX_NAME_LENGTH);
		}
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public Set<String> blockIds() {
		return Collections.unmodifiableSet(this.blocks);
	}

	public Set<String> entityIds() {
		return Collections.unmodifiableSet(this.entities);
	}

	public int maxCount() {
		return this.maxCount;
	}

	public void setMaxCount(int maxCount) {
		this.maxCount = Mth.clamp(maxCount, 1, MAX_MAX_COUNT);
	}

	/** 配置值；0 表示自动。 */
	public int rangeChunks() {
		return this.rangeChunks;
	}

	public void setRangeChunks(int rangeChunks) {
		this.rangeChunks = Mth.clamp(rangeChunks, 0, MAX_RANGE_CHUNKS);
	}

	public int color() {
		return this.color;
	}

	public void setColor(int color) {
		this.color = color & 0xFFFFFF;
	}

	public float brightness() {
		return this.brightness;
	}

	/** 实体走原版 Glowing 描边，颜色只能由 RGB 表示，亮度用压暗实现。 */
	public int glowColor() {
		return HighlightColors.scaleRgb(this.color, 0.25F + 0.75F * this.brightness);
	}

	public void setBrightness(float brightness) {
		this.brightness = Mth.clamp(brightness, 0.0F, 1.0F);
	}

	public boolean hasTargets() {
		return !this.blocks.isEmpty() || !this.entities.isEmpty();
	}

	public int targetCount() {
		return this.blocks.size() + this.entities.size();
	}

	public boolean addBlock(Block block) {
		if (block == null || block == Blocks.AIR) {
			return false;
		}

		Identifier id = BuiltInRegistries.BLOCK.getKey(block);
		return id != null && this.addBlockId(id.toString());
	}

	public boolean addBlockId(String id) {
		if (id == null || id.isBlank() || this.blocks.size() >= MAX_TARGETS_PER_KIND) {
			return false;
		}

		Identifier identifier = Identifier.tryParse(id);
		if (identifier == null) {
			return false;
		}

		Block block = BuiltInRegistries.BLOCK.getValue(identifier);
		if (block == null || block == Blocks.AIR) {
			return false;
		}

		if (this.blocks.add(identifier.toString())) {
			this.cacheDirty = true;
			return true;
		}

		return false;
	}

	public boolean addEntityType(EntityType<?> type) {
		if (type == null) {
			return false;
		}

		Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
		return id != null && this.addEntityId(id.toString());
	}

	public boolean addEntityId(String id) {
		if (id == null || id.isBlank() || this.entities.size() >= MAX_TARGETS_PER_KIND) {
			return false;
		}

		Identifier identifier = Identifier.tryParse(id);
		if (identifier == null) {
			return false;
		}

		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(identifier);
		if (type == null) {
			return false;
		}

		if (this.entities.add(identifier.toString())) {
			this.cacheDirty = true;
			return true;
		}

		return false;
	}

	public boolean removeBlockId(String id) {
		if (this.blocks.remove(id)) {
			this.cacheDirty = true;
			return true;
		}

		return false;
	}

	public boolean removeEntityId(String id) {
		if (this.entities.remove(id)) {
			this.cacheDirty = true;
			return true;
		}

		return false;
	}

	public boolean hasBlockId(String id) {
		return this.blocks.contains(id);
	}

	public boolean hasEntityId(String id) {
		return this.entities.contains(id);
	}

	public Set<Block> resolvedBlocks() {
		this.resolve();
		return this.blockCache;
	}

	public Set<EntityType<?>> resolvedEntityTypes() {
		this.resolve();
		return this.entityCache;
	}

	private void resolve() {
		if (!this.cacheDirty && this.blockCache != null && this.entityCache != null) {
			return;
		}

		Set<Block> resolvedBlocks = new LinkedHashSet<>();
		for (String id : this.blocks) {
			Identifier identifier = Identifier.tryParse(id);
			if (identifier == null) {
				continue;
			}

			Block block = BuiltInRegistries.BLOCK.getValue(identifier);
			if (block != null && block != Blocks.AIR) {
				resolvedBlocks.add(block);
			} else {
				LstyMod.LOGGER.warn("高亮查询 '{}' 里包含未知方块 {}，已忽略", this.name, id);
			}
		}

		Set<EntityType<?>> resolvedEntities = new LinkedHashSet<>();
		for (String id : this.entities) {
			Identifier identifier = Identifier.tryParse(id);
			if (identifier == null) {
				continue;
			}

			EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(identifier);
			if (type != null) {
				resolvedEntities.add(type);
			} else {
				LstyMod.LOGGER.warn("高亮查询 '{}' 里包含未知实体 {}，已忽略", this.name, id);
			}
		}

		this.blockCache = Collections.unmodifiableSet(resolvedBlocks);
		this.entityCache = Collections.unmodifiableSet(resolvedEntities);
		this.cacheDirty = false;
	}

	/** 修复从 JSON 或命令里读进来的越界值。 */
	public HighlightQuery sanitize() {
		this.setName(this.name);
		this.maxCount = Mth.clamp(this.maxCount, 1, MAX_MAX_COUNT);
		this.rangeChunks = Mth.clamp(this.rangeChunks, 0, MAX_RANGE_CHUNKS);
		this.brightness = Mth.clamp(this.brightness, 0.0F, 1.0F);
		this.color &= 0xFFFFFF;

		if (this.blocks == null) {
			this.blocks = new LinkedHashSet<>();
		}
		if (this.entities == null) {
			this.entities = new LinkedHashSet<>();
		}

		// 未知 id 保留在配置里，等对应模组回来还能恢复；只在解析缓存里忽略。
		this.blocks.removeIf(id -> {
			if (id == null || id.isBlank()) {
				return true;
			}
			Identifier identifier = Identifier.tryParse(id);
			Block block = identifier == null ? null : BuiltInRegistries.BLOCK.getValue(identifier);
			return block == Blocks.AIR;
		});
		this.entities.removeIf(id -> id == null || id.isBlank());

		if (this.blocks.size() > MAX_TARGETS_PER_KIND) {
			this.blocks = new LinkedHashSet<>(this.blocks.stream().limit(MAX_TARGETS_PER_KIND).toList());
		}
		if (this.entities.size() > MAX_TARGETS_PER_KIND) {
			this.entities = new LinkedHashSet<>(this.entities.stream().limit(MAX_TARGETS_PER_KIND).toList());
		}

		this.cacheDirty = true;
		this.resolve();
		return this;
	}

	public HighlightQuery copy() {
		HighlightQuery copy = new HighlightQuery(this.name);
		copy.enabled = this.enabled;
		copy.blocks = new LinkedHashSet<>(this.blocks);
		copy.entities = new LinkedHashSet<>(this.entities);
		copy.maxCount = this.maxCount;
		copy.rangeChunks = this.rangeChunks;
		copy.color = this.color;
		copy.brightness = this.brightness;
		return copy;
	}
}
