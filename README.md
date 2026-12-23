# lsty

一个 Minecraft **26.4（Java 版）+ Fabric** 的客户端模组：按查询高亮指定方块和实体。

一条查询由「目标 + 范围 + 数量上限 + 颜色 + 亮度」组成。方块用穿透方块的彩色描边高亮，实体走原版 Glowing 描边。查询只读取客户端已经加载的区块，**不会因为查询而加载任何区块**。

- 仓库：<https://github.com/smalllqiang/mc-mod-lsty>
- 深入设计 / 性能取舍：见 [docs/highlight.md](docs/highlight.md)

## 快速上手

进入世界后：

1. 默认按住 **O**，再按 **C**，打开配置界面。
   - `C` 是普通按键绑定，可以在「选项 → 控制 → 按键绑定 → LSTY」里改；`O` 是固定的组合键。
   - 也可以执行 `/lsty highlight open`。
2. 点「添加查询」。
3. 在「目标」里添加方块或实体（支持搜索注册表 id / 名称）。
4. 设置最大数量、范围、颜色、亮度，保存。
5. 查询会立刻开始工作；世界里的方块变化、区块加载都会自动反映到结果里。

## 界面

配置界面是一个 Masa 风格的深色面板，目前只有一个「查询」Tab：

- 查询列表：启用/停用、编辑、删除，显示目标数量、范围、上限和实时高亮数量。
- 编辑界面：修改名称、增删目标、最大数量、范围、颜色和亮度。
- 目标选择器：按注册表 id 或本地化名称搜索，点击即可加入当前查询。
- 所有修改都会自动写入配置文件，不需要手动保存。

## 命令

所有命令都是客户端命令，前缀为 `/lsty highlight`。

| 命令 | 作用 |
| --- | --- |
| `/lsty highlight open` | 打开配置界面 |
| `/lsty highlight list` | 列出查询和实时数量 |
| `/lsty highlight add <名称> block <方块id>` | 创建一条只含该方块的查询 |
| `/lsty highlight add <名称> entity <实体id>` | 创建一条只含该实体的查询 |
| `/lsty highlight remove <名称>` | 删除查询 |
| `/lsty highlight enable <名称> <true/false>` | 启用/停用查询 |
| `/lsty highlight target add <名称> block <方块id>` | 追加一个方块目标 |
| `/lsty highlight target add <名称> entity <实体id>` | 追加一个实体目标 |
| `/lsty highlight target remove <名称> block <方块id>` | 移除方块目标 |
| `/lsty highlight target remove <名称> entity <实体id>` | 移除实体目标 |
| `/lsty highlight set <名称> max <1-65536>` | 最大高亮数量 |
| `/lsty highlight set <名称> range <0-64>` | 查询半径（区块），`0` 表示自动 |
| `/lsty highlight set <名称> color <#RRGGBB>` | 颜色，支持 `#RGB` |
| `/lsty highlight set <名称> brightness <0-100>` | 亮度百分比 |
| `/lsty highlight info <名称>` | 显示查询详情和实时数量 |
| `/lsty highlight clear` | 删除全部查询 |

名称里含空格时用引号，例如 `/lsty highlight add "钻石矿" block minecraft:diamond_ore`。

## 查询范围与性能

- **默认范围**：客户端当前有效视距（`options.getEffectiveRenderDistance()`），也就是客户端实际能拿到区块数据的范围。
- **可调范围**：每条查询可以单独设置 `0-64` 区块；实际半径会再和客户端有效视距取最小值。客户端不会回传视距外的区块，因此再大的设置也不会让查询去加载它们。
- **不加载区块**：扫描只通过 `ClientChunkCache#getChunk(..., false)` 读取已经存在的区块；读不到就跳过。
- **广度优先**：从玩家所在区块开始一圈圈向外扫描，区块内从玩家所在竖直截面开始。
- **省性能**：先用 section 的 palette 判断有没有目标方块，再逐方块比较；达到最大数量立即停止。
- **时间预算**：所有查询共享每 tick 约 2ms 的扫描预算，未扫完的部分留到后续 tick；查询之间轮转，避免一条查询饿死其他查询。
- **持续更新**：区块加载/卸载、客户端方块更新、整区块重发都会触发重扫；另有 20 秒一次的兜底刷新。

## 配置

配置文件：`config/lsty/highlights.json`，首次保存查询时创建，格式类似：

```json
{
  "version": 1,
  "queries": [
    {
      "name": "钻石矿",
      "enabled": true,
      "blocks": ["minecraft:diamond_ore", "minecraft:deepslate_diamond_ore"],
      "entities": [],
      "maxCount": 1024,
      "rangeChunks": 0,
      "color": 16777215,
      "brightness": 1.0
    }
  ]
}
```

- `rangeChunks: 0` 表示跟随客户端有效视距。
- `color` 是 `0xRRGGBB` 整数；UI 和命令里用 `#RRGGBB`。
- 未知的方块/实体 id 在扫描时会被忽略并写一条日志；原 id 仍保留在配置里，等模组回来可以恢复。

## 构建与运行

需要 JDK 25。版本号统一在 `gradle.properties`。

```bash
./gradlew build        # 编译并打包，产物在 build/libs/
./gradlew runClient    # 启动带 mod 的客户端
./gradlew runServer    # 启动带 mod 的服务端（首次需在 run/ 下同意 EULA）
```

如果本机 Gradle 用户目录不可写，可以指定仓库里的本目录：

```bash
GRADLE_USER_HOME="$PWD/.gradle-user" ./gradlew build
```

## 目录结构

```
├── build.gradle
├── gradle.properties
├── settings.gradle
├── docs/
│   └── highlight.md                 # 查询扫描 / 渲染的设计与限制
└── src/
    ├── main/
    │   ├── java/moe/slq/lsty/LstyMod.java
    │   └── resources/
    │       ├── fabric.mod.json
    │       └── assets/lsty/
    │           ├── icon.png
    │           └── lang/{en_us,zh_cn}.json
    └── client/
        ├── java/moe/slq/lsty/client/
        │   ├── LstyModClient.java
        │   ├── gui/                 # Masa 风格界面、查询编辑、目标选择器
        │   ├── highlight/           # 查询模型、配置、扫描器、命令、渲染
        │   └── mixin/               # 实体描边、客户端方块/区块变更钩子
        └── resources/lsty.client.mixins.json
```

## 已知限制

- 查询只覆盖客户端已加载的区块；服务端没发来的区块不会出现在结果里。
- 实体高亮使用原版 Glowing 渲染通道，因此只在实体本身被渲染时可见（受实体渲染距离影响）；方块描边是独立的穿透渲染，不受此限制。
- 方块查询最多同时渲染 4096 个结果（跨查询合计），这是防止极端配置拖垮客户端的硬上限。
- 纯客户端功能：不发送查询相关数据包，也不会在服务端产生任何东西；在多人服务器上使用前请确认服务器规则允许客户端辅助模组。

## 许可

本项目采用 MIT 协议，版权归 smalllqiang 所有，详见 `LICENSE`。
