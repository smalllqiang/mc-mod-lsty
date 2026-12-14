# 高亮查询：设计与边界

本文说明 lsty 第一个功能（方块/实体高亮查询）的结构、关键取舍和已知限制。使用方式见 [README](../README.md)。

## 目标与边界

- 纯客户端：不改变世界、不发送查询包、不加载区块。
- 一条查询独立配置：目标集合、最大数量、范围、颜色、亮度。
- 方块和实体统一计数；最终显示结果按距离合并后截断到最大数量。
- 查询只覆盖客户端当前已经拿到的区块。服务端没有发来的区块，查询不会主动请求。

## 代码入口

| 路径 | 职责 |
| --- | --- |
| `client/highlight/HighlightManager` | 单例：查询列表、扫描调度、快照、实体描边颜色表、配置读写、命令/按键入口 |
| `client/highlight/QueryEngine` | 单条查询的 BFS 扫描、结果缓存、实体匹配、快照生成 |
| `client/highlight/HighlightQuery` | 查询模型与注册表 id 解析缓存 |
| `client/highlight/HighlightCommand` | `/lsty highlight ...` 命令树 |
| `client/gui/*` | Masa 风格配置界面、编辑界面、目标选择器 |
| `client/mixin/*` | 实体描边颜色、客户端方块/区块变更钩子 |

## 查询模型

`HighlightQuery` 持久化的字段：

| 字段 | 含义 |
| --- | --- |
| `name` | 唯一名称，命令和界面按它查找 |
| `enabled` | 是否启用 |
| `blocks` | 方块注册表 id 字符串集合 |
| `entities` | 实体注册表 id 字符串集合 |
| `maxCount` | 最大高亮数量，默认 1024，硬上限 65536 |
| `rangeChunks` | 查询半径（区块），`0` = 自动 |
| `color` | `0xRRGGBB` |
| `brightness` | `0.0-1.0` |

目标保存的是 id 字符串，扫描时才解析成 `Block` / `EntityType` 缓存；注册表里不存在的 id 会被忽略并记录日志，但原 id 仍保留在配置里，等对应模组回来可以恢复。

## 扫描流程

`QueryEngine.tick()` 每 tick 被 `HighlightManager` 调用：

1. 解析有效半径：
   - 配置为 `0` 时取 `Minecraft.options.getEffectiveRenderDistance()`；
   - 否则取 `min(配置值, 有效视距)`；
   - 再限制到 `0..64`。
2. 玩家跨区块或有效半径变化时，从新中心重新建立 BFS 队列。
3. 队列按区块 Chebyshev 距离一圈圈生成（半径 0、1、2……），保证近处优先。
4. 每个区块只用 `ClientChunkCache#getChunk(x, z, ChunkStatus.FULL, false)` 读取；返回 `null` 表示未加载，直接跳过，**不会触发加载或生成**。
5. 区块内按玩家所在 section 从近到远扫描：
   - `LevelChunkSection#hasOnlyAir()` 快速跳过空 section；
   - `maybeHas(predicate)` 用 palette 排除不含目标方块的 section；
   - 对可能命中的 section 逐方块读取 `PalettedContainer#get` 并比较 `Block`。
6. 命中数量达到 `maxCount` 立刻结束整条查询的扫描（饱和）。
7. 扫描完成时交换双缓冲：新结果替换旧结果；旧结果在扫描期间继续显示，避免闪烁。
8. 冷却：有脏区块时 10 tick 后重扫；有缺失区块时 100 tick；否则 400 tick（20 秒）兜底刷新。

触发重扫的事件：

- `ClientChunkEvents.CHUNK_LOAD` / `CHUNK_UNLOAD`；
- `ClientLevel#setBlock` 的 mixin（客户端方块更新）；
- `ClientChunkCache#replaceWithPacketData` 的 mixin（服务端重发整块区块）；
- 玩家的查询配置被修改（目标/范围/开关等）。

> 注意：26.3 的 `ClientLevel#hasChunk` 总是返回 `true`，不能用它判断区块是否存在；必须依赖 `ClientChunkCache#getChunk(..., false)` 的返回值。

## 结果与渲染

每条查询每个 tick 生成一个 `HighlightSnapshot`：

1. 从 `level.entitiesForRendering()` 里过滤目标实体、范围和是否已移除，按距离排序。
2. 把当前方块结果按距离排序。
3. 方块和实体按距离归并，截断到 `maxCount`。

`HighlightManager` 汇总所有快照：

- 实体：写入 `Entity -> RGB` 的 volatile 表。
  - `Minecraft#shouldEntityAppearGlowing` 的 mixin 让命中实体进入原版 Glowing 通道；
  - `Entity#getTeamColor` 的 mixin 把描边颜色替换成查询颜色；
  - 原版描边会强制 alpha，因此亮度通过压暗 RGB 实现。
- 方块：按位置去重（先出现的查询优先），生成 `RenderBlock`。
  - 用每 tick 的 Gizmos 画方块外框，`setAlwaysOnTop()` 实现穿透方块可见；
  - 亮度映射到 alpha；外圈再画一层更宽的半透明描边作为光晕；
  - 原版 gizmo 的“不透明线条”在 always-on-top 通道里不显示，所以线条 alpha 上限是 254，强制走半透明线条渲染路径；
  - 跨查询合计最多渲染 4096 个方块，超过部分丢弃。

Gizmos 是每 tick 重新提交的；实体描边颜色表也是每 tick 重建。界面打开时世界仍然渲染，所以高亮会继续显示。

## 界面

`MasaScreen` 提供深色面板、标题栏和子控件布局；`HighlightConfigScreen` 是查询列表，`QueryEditScreen` 编辑副本（保存才写回），`TargetPickerScreen` 从注册表选择目标。

编辑界面按面板高度自适应：目标列表占据剩余空间，设置行固定在底部；小尺寸 GUI 下目标列表至少保留一行并可滚动。

## 配置

`HighlightConfig` 是 Gson 的根对象，路径 `config/lsty/highlights.json`。保存时先写 `.tmp` 再原子替换；读取失败只记录日志，不覆盖原文件。

## 已知限制与取舍

- 实体描边只在实体被渲染时可见（受实体渲染距离影响）；方块描边是独立的穿透渲染。
- 方块扫描每 tick 共享约 2ms 预算，极端目标（例如石头）会在达到 `maxCount` 后提前停止，因此结果不是“全图所有石头”，而是“从玩家附近开始的最近上限个”。
- 玩家快速跨区块时，BFS 会重启；旧结果继续显示，直到新扫描完成。
- 查询在客户端主线程执行；没有额外线程，避免访问未同步的区块数据。
- 不支持按方块状态/标签查询，只按方块类型；后续可以扩展目标匹配器。
