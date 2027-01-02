# HypixelTowerWars_Reborn

[English](README.md) | 简体中文

> 原作与灵感来源：[PAKO25 / TowerWarsReborn](https://github.com/PAKO25/TowerWarsReborn)（本仓库为独立复刻项目，**并非**该仓库的 fork）

基于 Hypixel 已下线的 TowerWars 玩法重新实现的 Paper/Purpur 插件，包含完整对战流程、可扩展配置、队伍/派对系统、中英双语与统计持久化。

---

## 支持版本

| 项目 | 值 |
|---|---|
| 服务端 | Paper / Purpur **1.21.4 ～ 1.21.11**、**26.1.1 ～ 26.4.1** |
| 运行 Java | 1.21.x 需 Java 21；26.x 需 Java 25 |
| 插件字节码 | Java 21（major 65） |
| `api-version` | `1.21.4` |

最低支持版本为 **1.21.4**，不兼容 1.21.1 及更旧版本。

---

## 安装

1. 从 [Releases](https://github.com/TieGao/HypixelTowerWars_Reborn/releases) 下载 `TowerWarsReborn-1.0.0.jar` 与 `TowerWars_Maps.zip`。
2. 放入服务端 `plugins/` 目录并重启。
3. 首次启动会生成 `settings.yml`、`effects.yml`、`skills.yml`、`sounds.yml`、`mobConfig.yml`、`towerConfig.yml`、`config.yml`、`managedSigns.yml` 及 `lang/` 语言文件。
4. 按世界/竞技场配置准备地图后即可使用 `/towerwars` 命令；控制台可执行 `/towerwars boundscheck <arena>` 检查竞技场边界。

### 地图与竞技场部署

[Releases](https://github.com/TieGao/HypixelTowerWars_Reborn/releases) 中的 `TowerWars_Maps.zip` 收录了原版 `Battlehold`、`Imperial`、`Pretorium`、`Twister` 四张地图的世界文件夹，并为前三张提供了现成的竞技场配置。

1. 关闭服务端。
2. 在服务端根目录按地图名建文件夹（如 `Battlehold/`），将 `maps/Battlehold.zip` **解压到该文件夹内**，使 `Battlehold/level.dat` 存在。
3. 把对应的 `arenas/arena_<name>.yml` 复制到 `plugins/TowerWarsReborn/`（可按需改名为竞技场名，如 `arena1.yml`）。
4. 在 `plugins/TowerWarsReborn/config.yml` 的 `arenas:` 下加入该竞技场名，例如：

   ```yaml
   arenas:
     - "arena_battlehold"
   ```

   确保竞技场 yml 里的 `worldName` 与第 2 步的文件夹名一致。
5. 启动服务端；插件会自动加载所有 `worldName` 指向的世界（控制台出现 `Loaded arena world ...`）。也可以把 `server.properties` 的 `level-name` 设为地图文件夹名，由服务端直接加载。
6. 使用 `/towerwars join <arena>` 加入；控制台 `/towerwars boundscheck <arena>` 可校验边界。Twister 暂无现成竞技场配置，可用 `/towerwars arena configure <arena>` 在游戏内创建。

---

## 主要玩法

- **塔防对抗**：8 种可升级/专精的防御塔，按路线布防，附快捷放置物品与自动售卖/退款策略。
- **怪物进攻**：29 种可被击杀、进化、带特殊技能的怪物，沿路径推进并消耗对方生命；支持按收入或召唤次数进化。
- **玩家技能**：Fireball、Freeze、Nuke、Cosmic Anomaly、OverCharge，通过 `/towerwars skill` 或技能书选择，带冷却与独立配置。
- **对局模式**：单人分路与 2 人组队（6 队 × 2 人）；开局 30 秒准备大厅，选边与技能，计时器在正式开始前冻结。
- **派对与掉线保护**：`/towerwars party` 支持邀请/加入/踢出/解散，满员派对保证同路；对局中意外掉线可保留席位、经济与背包 `game.reconnect_grace_seconds`（默认 300 秒）。
- **观战**：多人对局中被淘汰的队伍成员进入旁观模式，可提前 `/towerwars leave`，对局结束或断线时释放回大厅。
- **内嵌陪玩**：对局可自动填充最多 5 个无实体陪玩赛道（`settings.yml -> companion`，默认 5 个、normal 难度）。陪玩不动、不战斗，只按自身经济放塔、升级和放怪；单人即可开满 6 路，`/towerwars companion list` 可查看其塔数/金币/收入。
- **便利功能**：自动连续召唤、快捷塔物品、互动报名牌子、GUI 竞技场编辑器、可选地图事件 `fall`（默认关闭）。
- **数据与本地化**：SQLite 战绩统计；英文与简体中文（576 条键/语言），按客户端语言自动切换；36 组可配置音效 / 41 个原版音层。

---

## 命令与权限

| 命令 | 说明 | 权限 |
|---|---|---|
| `/towerwars join <arena> [solo\|team]` | 加入竞技场 | `towerwars.play` |
| `/towerwars leave` | 离开当前对局/大厅 | `towerwars.play` |
| `/towerwars arena list` | 列出竞技场 | `towerwars.list` |
| `/towerwars skill` | 选择/查看技能 | `towerwars.skill` |
| `/towerwars party invite\|accept\|leave\|kick\|list\|disband\|join` | 派对管理 | `towerwars.play` |
| `/towerwars config list\|get\|set\|reload` | 查看/修改/重载可调参数 | `towerwars.config` |
| `/towerwars mapevent <arena> [fall]` | 手动触发地图事件（控制台可用） | `towerwars.config` |
| `/towerwars boundscheck <arena>` | 控制台专用，检查竞技场边界 | 控制台 |
| `/towerwars forcestart` | 跳过准备倒计时 | `towerwars.forcestart` |
| `/towerwars arena configure <arena>` | 打开竞技场配置界面 | `towerwars.configure` |
| `/towerwars debug` / `increaseincome` | 调试用物品 / 增加收入 | `towerwars.debug` |

快捷命令别名：`/tw`。

---

## 构建与测试

要求 **JDK 21**，Gradle Wrapper 8.14.1；`paperweight.userdev` 使用 Paper 1.21.4 dev bundle，首次构建需下载依赖（约数百 MB）。

```bash
./gradlew build -x test     # 生成 build/libs/TowerWarsReborn-1.0.0.jar
```

单元测试为纯 JUnit 5（不依赖 Bukkit 运行时），CI（[build.yml](.github/workflows/build.yml)）会用 JUnit Platform Console Standalone 扫描 `build/classes/java/main` 与 `build/classes/java/test` 执行。

---

## 协议

本项目沿用原作 [PAKO25/TowerWarsReborn](https://github.com/PAKO25/TowerWarsReborn) 的 **GPL-3.0** 协议，详见 [LICENSE](LICENSE)。
