package moe.slq.lsty.client.highlight;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import moe.slq.lsty.LstyMod;
import moe.slq.lsty.client.gui.HighlightConfigScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/**
 * 客户端高亮功能的总入口：持有查询列表、扫描器、渲染状态，并负责配置读写。
 */
public final class HighlightManager {
	private static final HighlightManager INSTANCE = new HighlightManager();

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final long SCAN_BUDGET_NANOS = 2_000_000L; // 每 tick 最多 2ms
	private static final int MAX_QUERIES = 32;
	private static final int MAX_RENDER_BLOCKS = 4096;

	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(
			Identifier.fromNamespaceAndPath(LstyMod.MOD_ID, "main")
	);
	private static final KeyMapping OPEN_UI = new KeyMapping(
			"key.lsty.open_config",
			InputConstants.KEY_C,
			KEY_CATEGORY
	);

	private final List<HighlightQuery> queries = new ArrayList<>();
	private final Map<HighlightQuery, QueryEngine> engines = new IdentityHashMap<>();
	private final List<QueryEngine> engineList = new ArrayList<>();
	private final List<Entity> entityScratch = new ArrayList<>();
	private Map<HighlightQuery, HighlightSnapshot> snapshots = Map.of();
	private volatile Map<Entity, Integer> entityGlowColors = Map.of();
	private List<RenderBlock> renderBlocks = List.of();

	private ClientLevel currentLevel;
	private boolean initialized;
	private int roundRobin;
	private Path configPath;

	private HighlightManager() {
	}

	public static HighlightManager getInstance() {
		return INSTANCE;
	}

	public static void init() {
		INSTANCE.initialize();
	}

	private void initialize() {
		if (this.initialized) {
			return;
		}

		this.initialized = true;
		this.configPath = FabricLoader.getInstance().getConfigDir().resolve("lsty").resolve("highlights.json");
		this.load();

		KeyMappingHelper.registerKeyMapping(OPEN_UI);
		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> this.onChunkLoaded(level, chunk));
		ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> this.onChunkUnloaded(level, chunk));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> HighlightCommand.register(dispatcher));
	}

	private void onEndTick(Minecraft minecraft) {
		if (!this.initialized) {
			return;
		}

		if (OPEN_UI.consumeClick() && minecraft.gui.screen() == null && InputConstants.isKeyDown(InputConstants.KEY_O)) {
			this.openConfig(minecraft);
		}

		ClientLevel level = minecraft.level;
		LocalPlayer player = minecraft.player;

		if (level == null || player == null) {
			if (this.currentLevel != null) {
				this.resetLevel(null);
			}
			return;
		}

		if (level != this.currentLevel) {
			this.resetLevel(level);
		}

		int hardRange = Math.max(1, Math.min(minecraft.options.getEffectiveRenderDistance(), HighlightQuery.MAX_RANGE_CHUNKS));
		long deadline = System.nanoTime() + SCAN_BUDGET_NANOS;

		int engineCount = this.engineList.size();
		for (int i = 0; i < engineCount; i++) {
			QueryEngine engine = this.engineList.get((this.roundRobin + i) % engineCount);
			engine.tick(level, player, hardRange, deadline);
		}
		if (engineCount > 0) {
			this.roundRobin = (this.roundRobin + 1) % engineCount;
		}

		boolean needsEntities = false;
		for (HighlightQuery query : this.queries) {
			if (query.isEnabled() && !query.resolvedEntityTypes().isEmpty()) {
				needsEntities = true;
				break;
			}
		}

		this.entityScratch.clear();
		if (needsEntities) {
			for (Entity entity : level.entitiesForRendering()) {
				this.entityScratch.add(entity);
			}
		}

		Map<HighlightQuery, HighlightSnapshot> newSnapshots = new IdentityHashMap<>();
		IdentityHashMap<Entity, Integer> glow = new IdentityHashMap<>();
		Map<Long, RenderBlock> uniqueBlocks = new LinkedHashMap<>();

		for (HighlightQuery query : this.queries) {
			QueryEngine engine = this.engines.get(query);
			if (engine == null) {
				continue;
			}

			HighlightSnapshot snapshot = engine.snapshot(level, player, this.entityScratch);
			newSnapshots.put(query, snapshot);

			if (!query.isEnabled()) {
				continue;
			}

			if (query.brightness() > 0.01F) {
				int glowColor = query.glowColor();
				for (Entity entity : snapshot.entities()) {
					glow.putIfAbsent(entity, glowColor);
				}
			}

			if (uniqueBlocks.size() < MAX_RENDER_BLOCKS) {
				for (BlockPos pos : snapshot.blocks()) {
					if (uniqueBlocks.size() >= MAX_RENDER_BLOCKS) {
						break;
					}
					uniqueBlocks.putIfAbsent(pos.asLong(), new RenderBlock(pos, query.color(), query.brightness()));
				}
			}
		}

		this.snapshots = newSnapshots;
		this.entityGlowColors = Collections.unmodifiableMap(glow);
		this.renderBlocks = List.copyOf(uniqueBlocks.values());

		this.renderGizmos(minecraft);
	}

	private void renderGizmos(Minecraft minecraft) {
		if (this.renderBlocks.isEmpty()) {
			return;
		}

		boolean halo = this.renderBlocks.size() <= 512;

		// 显式建立 collector，确保即使在事件时序之外也不会因为“没有 collector”抛异常。
		try (Gizmos.TemporaryCollection ignored = minecraft.collectPerTickGizmos()) {
			for (RenderBlock block : this.renderBlocks) {
				if (block.brightness() <= 0.01F) {
					continue;
				}

				AABB box = new AABB(block.pos()).inflate(0.002);
				// 原版 gizmo 的“不透明线条”在 always-on-top pass 里不显示，
				// 因此把 alpha 限制在 254 以下，让它走半透明线条渲染路径。
				int alpha = Math.max(24, Math.min(254, Math.round(254.0F * block.brightness())));
				int color = HighlightColors.withAlpha(block.color(), alpha);
				Gizmos.cuboid(box, GizmoStyle.stroke(color, 2.5F)).setAlwaysOnTop();

				if (halo) {
					int haloAlpha = Math.max(8, Math.round(70.0F * block.brightness()));
					int haloColor = HighlightColors.withAlpha(block.color(), haloAlpha);
					Gizmos.cuboid(box.inflate(0.025), GizmoStyle.stroke(haloColor, 4.5F)).setAlwaysOnTop();
				}
			}
		}
	}

	private void resetLevel(ClientLevel level) {
		this.currentLevel = level;
		for (QueryEngine engine : this.engineList) {
			engine.reset(level);
		}
		this.snapshots = Map.of();
		this.entityGlowColors = Map.of();
		this.renderBlocks = List.of();
	}

	private void onChunkLoaded(ClientLevel level, LevelChunk chunk) {
		if (level != this.currentLevel) {
			return;
		}

		for (QueryEngine engine : this.engineList) {
			engine.onChunkLoaded(chunk.getPos().x(), chunk.getPos().z());
		}
	}

	private void onChunkUnloaded(ClientLevel level, LevelChunk chunk) {
		if (level != this.currentLevel) {
			return;
		}

		for (QueryEngine engine : this.engineList) {
			engine.onChunkUnloaded(chunk.getPos().x(), chunk.getPos().z());
		}
	}

	/** ClientLevel#setBlock 的 mixin 在方块变化前调用。 */
	public void onBlockChanged(ClientLevel level, BlockPos pos) {
		if (!this.initialized || level != this.currentLevel) {
			return;
		}

		for (QueryEngine engine : this.engineList) {
			engine.markDirty();
		}
	}

	/** 整块区块数据被服务端重发时调用。 */
	public void onChunkDataReplaced(int chunkX, int chunkZ) {
		if (!this.initialized) {
			return;
		}

		for (QueryEngine engine : this.engineList) {
			engine.markDirty();
		}
	}

	public Map<Entity, Integer> entityGlowColors() {
		return this.entityGlowColors;
	}

	/** 给 Entity#getTeamColor 的 mixin 用；返回 null 表示这条实体不需要高亮。 */
	public Integer getEntityGlowColor(Entity entity) {
		if (!this.initialized) {
			return null;
		}

		return this.entityGlowColors.get(entity);
	}

	public boolean isEntityHighlighted(Entity entity) {
		return this.getEntityGlowColor(entity) != null;
	}

	public HighlightSnapshot snapshot(HighlightQuery query) {
		return this.snapshots.getOrDefault(query, HighlightSnapshot.EMPTY);
	}

	public List<HighlightQuery> queries() {
		return Collections.unmodifiableList(this.queries);
	}

	public HighlightQuery find(String name) {
		if (name == null) {
			return null;
		}

		for (HighlightQuery query : this.queries) {
			if (query.getName().equals(name)) {
				return query;
			}
		}

		for (HighlightQuery query : this.queries) {
			if (query.getName().equalsIgnoreCase(name)) {
				return query;
			}
		}

		return null;
	}

	public boolean canAddQuery() {
		return this.queries.size() < MAX_QUERIES;
	}

	public boolean addQuery(HighlightQuery query) {
		if (query == null || this.queries.size() >= MAX_QUERIES) {
			return false;
		}

		query.sanitize();
		if (query.getName().isBlank()) {
			query.setName(this.suggestName());
		}
		if (this.find(query.getName()) != null) {
			return false;
		}

		this.queries.add(query);
		this.engines.put(query, new QueryEngine(query));
		this.rebuildEngineList();
		this.save();
		return true;
	}

	public boolean replaceQuery(String originalName, HighlightQuery replacement) {
		if (replacement == null) {
			return false;
		}

		HighlightQuery original = this.find(originalName);
		if (original == null) {
			return false;
		}

		replacement.sanitize();
		if (replacement.getName().isBlank()) {
			replacement.setName(original.getName());
		}

		HighlightQuery conflict = this.find(replacement.getName());
		if (conflict != null && conflict != original) {
			return false;
		}

		int index = this.queries.indexOf(original);
		this.queries.set(index, replacement);
		this.engines.remove(original);
		this.engines.put(replacement, new QueryEngine(replacement));
		this.rebuildEngineList();
		this.save();
		return true;
	}

	public boolean removeQuery(String name) {
		HighlightQuery query = this.find(name);
		if (query == null) {
			return false;
		}

		this.queries.remove(query);
		this.engines.remove(query);
		this.rebuildEngineList();
		this.save();
		return true;
	}

	public void clearQueries() {
		this.queries.clear();
		this.engines.clear();
		this.engineList.clear();
		this.snapshots = Map.of();
		this.entityGlowColors = Map.of();
		this.renderBlocks = List.of();
		this.save();
	}

	/** 命令 / UI 直接修改了 query 的字段之后调用。 */
	public void queryMutated(HighlightQuery query) {
		query.sanitize();
		QueryEngine engine = this.engines.get(query);
		if (engine != null) {
			engine.invalidate();
		}
		this.save();
	}

	public String suggestName() {
		String base = Component.translatable("lsty.query.default_name").getString();
		if (base.equals("lsty.query.default_name")) {
			base = "Query";
		}
		for (int i = 1; i < 1000; i++) {
			String candidate = base + " " + i;
			if (this.find(candidate) == null) {
				return candidate;
			}
		}
		return base + " " + System.currentTimeMillis();
	}

	public void openConfig(Minecraft minecraft) {
		minecraft.gui.setScreen(new HighlightConfigScreen());
	}

	private void rebuildEngineList() {
		this.engineList.clear();
		for (HighlightQuery query : this.queries) {
			QueryEngine engine = this.engines.get(query);
			if (engine == null) {
				engine = new QueryEngine(query);
				this.engines.put(query, engine);
			}
			this.engineList.add(engine);
		}
		if (this.engineList.isEmpty()) {
			this.roundRobin = 0;
		} else if (this.roundRobin >= this.engineList.size()) {
			this.roundRobin = 0;
		}
	}

	private void load() {
		if (this.configPath == null || !Files.exists(this.configPath)) {
			return;
		}

		try {
			String json = Files.readString(this.configPath, StandardCharsets.UTF_8);
			HighlightConfig config = GSON.fromJson(json, HighlightConfig.class);
			if (config == null) {
				return;
			}

			if (config.version > HighlightConfig.CURRENT_VERSION) {
				LstyMod.LOGGER.warn("高亮配置版本 {} 高于当前支持的 {}，仍尝试读取", config.version, HighlightConfig.CURRENT_VERSION);
			}

			this.queries.clear();
			this.engines.clear();
			this.engineList.clear();

			if (config.queries != null) {
				for (HighlightQuery query : config.queries) {
					if (query == null || this.queries.size() >= MAX_QUERIES) {
						continue;
					}

					query.sanitize();
					if (query.getName().isBlank()) {
						query.setName(this.suggestName());
					}
					if (this.find(query.getName()) != null) {
						LstyMod.LOGGER.warn("忽略重名的高亮查询 '{}'", query.getName());
						continue;
					}

					this.queries.add(query);
					this.engines.put(query, new QueryEngine(query));
				}
			}

			this.rebuildEngineList();
			LstyMod.LOGGER.info("已加载 {} 条高亮查询", this.queries.size());
		} catch (Exception e) {
			LstyMod.LOGGER.error("读取高亮配置失败: {}", this.configPath, e);
		}
	}

	public void save() {
		if (this.configPath == null) {
			return;
		}

		HighlightConfig config = new HighlightConfig();
		config.queries = new ArrayList<>(this.queries);

		try {
			Files.createDirectories(this.configPath.getParent());
			Path temporary = this.configPath.resolveSibling(this.configPath.getFileName() + ".tmp");
			Files.writeString(temporary, GSON.toJson(config), StandardCharsets.UTF_8);

			try {
				Files.move(temporary, this.configPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temporary, this.configPath, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			LstyMod.LOGGER.error("保存高亮配置失败: {}", this.configPath, e);
		}
	}

	private record RenderBlock(BlockPos pos, int color, float brightness) {
	}
}
