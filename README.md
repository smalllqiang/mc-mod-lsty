# lsty

一个 Minecraft **26.3（Java 版）** + **Fabric** 的模组工程骨架。当前只有最基本的开发环境配置，没有任何实际功能。

仓库：<https://github.com/smalllqiang/mc-mod-lsty>

## 版本一览

| 项目 | 版本 |
| --- | --- |
| Minecraft | 26.3 |
| Fabric Loader | 0.20.1 |
| Fabric API | 0.169.4+26.3 |
| Fabric Loom | 1.19.7 |
| Gradle | 9.8.2（wrapper 自带） |
| Java | 25（toolchain 固定） |
| 映射（Mappings） | 不需要（26.x 起官方直接发布未混淆的 jar） |

> 从 26.x 起 Minecraft 官方发行的 jar 不再混淆，所以**不再需要任何映射**：Yarn 停在 1.21.11，Parchment 也停在 1.21.11。`build.gradle` 里不要写 `mappings`（写 `loom.officialMojangMappings()` 会直接报 `Cannot use Mojang mappings in a non-obfuscated environment`），代码里的类名就是 `net.minecraft.resources.Identifier`、`net.minecraft.server.MinecraftServer` 这类官方名字。网上大量 1.21.x 及更早的 Yarn 教程（`ResourceLocation`、`class_3218` 等）需要自行对应。

版本号统一写在 `gradle.properties`，最新可用版本可以到 <https://fabricmc.net/develop> 查询。

## 环境要求

- **JDK 25**（Minecraft 26.3 的运行要求）。`build.gradle` 用 Java toolchain 固定到 25，Gradle 会自动查找本机已安装的 25，不需要手动设 `JAVA_HOME`
- 运行 Gradle 本身的 JVM 只要 ≥ 25 即可，所以默认的 JDK 27 也能带起构建；IDE 里的 "Gradle JVM" 不要指向 17/21
- 首次构建需要联网下载 Gradle、Loom、Minecraft 和 Fabric API

## 常用命令

```bash
./gradlew build        # 编译并打包，产物在 build/libs/
./gradlew runClient    # 启动带 mod 的客户端
./gradlew runServer    # 启动带 mod 的服务端（首次需在 run/ 下同意 EULA）
./gradlew genSources   # 生成 Minecraft 源码，方便在 IDE 里看实现
./gradlew --refresh-dependencies   # 依赖异常时强制刷新
```

## 目录结构

```
├── build.gradle                 # 构建脚本：Loom 配置、依赖、Java 25
├── gradle.properties            # 所有版本号与 mod 元信息
├── settings.gradle              # 仓库配置与项目名
├── src/
│   ├── main/                    # 通用代码（客户端 + 服务端都会加载）
│   │   ├── java/moe/slq/lsty/
│   │   │   ├── LstyMod.java             # ModInitializer 入口
│   │   │   └── mixin/ExampleMixin.java  # 示例 Mixin（空实现）
│   │   └── resources/
│   │       ├── fabric.mod.json           # mod 元数据、入口点、依赖
│   │       ├── lsty.mixins.json          # 通用 Mixin 配置
│   │       └── assets/lsty/icon.png      # mod 图标
│   └── client/                  # 仅客户端代码（服务端不会加载）
│       ├── java/moe/slq/lsty/client/
│       │   ├── LstyModClient.java
│       │   └── mixin/ExampleClientMixin.java
│       └── resources/lsty.client.mixins.json
└── run/                         # 运行游戏时自动生成（已 gitignore）
```

`build.gradle` 里的 `splitEnvironmentSourceSets()` 把客户端代码拆到 `src/client`，两端共用的放 `src/main`。这是一个常见约定，不习惯的话可以删掉该配置，把客户端代码也放回 `src/main`。

## 骨架里的内容

- `LstyMod`：`ModInitializer` 入口，启动时打印一行日志，并提供 `LstyMod.id("path")` 生成 `lsty:path` 形式的 `Identifier`。
- `LstyModClient`：`ClientModInitializer` 入口，目前为空。
- 两个示例 Mixin 只是证明 Mixin 配置链路可用，注入方法体里什么也没做；不需要可以连同 `lsty.mixins.json` / `lsty.client.mixins.json` 里的条目一起删掉。
- `.github/workflows/build.yml`：推送到 GitHub 时用 JDK 25 自动构建。

## 改成你自己的 mod

1. `gradle.properties`：`group`、`version`。
2. `settings.gradle`：`rootProject.name`。
3. `build.gradle`：`loom { mods { "lsty" { ... } } }` 里的 mod id。
4. `src/main/resources/fabric.mod.json`：`id`、`name`、`description`、`authors`、`license`、`icon`、入口点类名，以及 `depends` 里的 `minecraft` 版本范围（当前 `~26.3`）。
5. 包名现在是 `moe.slq.lsty`（域名 `slq.moe` 反写 + mod id）。要换就在 IDE 里 Rename，并同步 `fabric.mod.json` 入口点与两个 mixin json 的 `package`。
6. 如果改 mod id，`assets/<modid>/` 目录、mixin 配置文件名也要跟着改。

## 许可

本项目采用 MIT 协议，版权归 smalllqiang 所有，详见 `LICENSE`。
