# HITW

Paper **26.2** 的 Hole in the Wall 小游戏插件。作者 **KCl**。

墙是 **粘性活塞推动的真方块**，碰撞走原版挤人。支持多地图、难度加权、假墙、跟刷、镜像、无限 / 限时。

[![Paper](https://img.shields.io/badge/Paper-26.2-blue)](https://papermc.io/)
[![Java](https://img.shields.io/badge/Java-25-orange)](https://adoptium.net/)
[![License](https://img.shields.io/badge/license-CC0-lightgrey)](LICENSE)

**仓库：** https://github.com/KClgame/HITW

完整从零测试步骤见 [`docs/使用手册.md`](docs/使用手册.md)。

---

## 功能（v1.0.2）

- **12×12 平台**，可配置原点；死亡 / 清场 **不会拆地板**
- 墙结构固定 **14×5×2**，只做朝北一张，插件旋转到东南西
- 活塞循环：检测活塞 → 背后放按下的墙面石头按钮（带方块更新）→ 等 `step-ticks` → 强制清除活塞本体、活塞臂、按钮（无掉落、无破坏音）→ 朝前一格放同向活塞
- **假墙**：可从另外 2～3 个方向同时刷出，走完配置距离后整面消失
- **跟刷**：真墙前进 7 格后再判定；成功则在正常刷墙点再出一面同向真墙；每面墙单独计步，都走满 `7+12+3` 才清除
- **无限模式**掉下平台结束；**限时模式**默认 210 秒
- **多地图 / 难度**：墙按 `(map)_(easy|medium|difficult|extreme)_(n).nbt`；先抽难度再抽墙
- **进程**：`/hitw profile default` 正式局（速度 8→2）；`test` 每 30s 从 10 加到 2
- **左右镜像**（可配概率）；台阶、铁活板门、栅栏连接按墙的左右轴翻转
- **栅栏形状锁定**：结构里拆开的竹子栅栏推动后仍不相连
- 缩圈默认 70s / 140s；加速只影响之后新刷的墙
- 推墙音：每个活塞 `mcc:block.piston.slime.extend`（需客户端 MCCI 资源包）
- 掉到平台以下若干格判定淘汰（默认 5）

---

## 环境

| 项 | 要求 |
| --- | --- |
| 服务端 | Paper **26.2** |
| Java | **25** |
| 客户端 | Minecraft **26.2** |
| 墙结构 | 单人档结构方块保存的 `.nbt`（14×5×2，活塞朝北） |

Kotlin 标准库已打进插件 jar，服务器 **不用** 另装 Kotlin。

---

## 安装

1. 从 [Releases](https://github.com/KClgame/HITW/releases) 下载 `hitw-1.0.2.jar`，或本地构建：

   ```bat
   gradlew.bat build -x test
   ```

2. 把 `build/libs/hitw-1.0.2.jar` 放到 Paper 服的 `plugins/`。
3. 启动一次服务器，会生成 `plugins/Hitw/`。
4. 把墙 `.nbt` 放到 `plugins/Hitw/walls/`，平台结构（可选）放到 `plugins/Hitw/platforms/`。
5. 进游戏站在 12×12 地板 **最小角**（x、z 最小），执行 `/hitw setorigin`。
6. `/hitw start infinite` 或 `/hitw start timed`。

IDEA 开发：Gradle **wrapper 9.7**，任务 `runServer`，再用 26.2 客户端连 `127.0.0.1`。

---

## 指令

默认需要 OP（权限 `hitw.admin`）。

| 指令 | 作用 |
| --- | --- |
| `/hitw maps` | 列出地图和墙/平台数量 |
| `/hitw map <name>` | 选择当前地图 |
| `/hitw profile [name]` | `default` 正式进程；`test` 每 30s 从 10 加到 2 |
| `/hitw setorigin` | 把脚下这一格定为 12×12 地板最小角，并铺 `(map)_0` |
| `/hitw start infinite` | 无限模式 |
| `/hitw start timed` | 限时模式（默认 210 秒） |
| `/hitw pause` / `resume` | 暂停 / 继续（墙停推，不清掉） |
| `/hitw stop` | 结束并清墙（保留平台） |
| `/hitw clear` | 只清场上的墙 |
| `/hitw reload` | 重载配置和 `walls/`、`platforms/` |
| `/hitw status` | 运行状态、波次、躲墙数、速度、缩圈 |

---

## 墙结构

单人档用结构方块，Size **`14 5 2`**：

- 活塞 `facing=north`，墙在活塞 **北侧**（-Z）
- 洞后面 **不要** 放活塞
- 允许：史莱姆块、涂蜡风化切制铜块、橡木楼梯 / 半砖、橡木栅栏、下界砖栅栏、铁活板门、圆石墙、空气（洞）
- 只做朝北一张，插件负责转到另外三个方向
- 文件名：`(地图)_(easy|medium|difficult|extreme)_(编号).nbt`，如 `classic_easy_01.nbt`

平台：`(地图)_0` / `_1` / `_2`（初始、第一次缩圈、第二次缩圈）。`/hitw setorigin` 会铺 `_0`。没有 `_0` 时需自己先铺 12×12。

---

## 配置摘要

`plugins/Hitw/config.yml`（改完 `/hitw reload` 或重启）：

| 项 | 默认 | 含义 |
| --- | --- | --- |
| `wall.spawn-distance` | 7 | 刷墙点离台边格数 |
| `wall.despawn-distance` | 22 | 真墙走多少步后清除（7+12+3） |
| `wall.fake-despawn-distance` | 5 | 假墙走多少步后清除 |
| `arena.map` | classic | 当前地图 |
| `profile` | default | 当前游戏进程。`test` 为 10→9→…→2 每 30s |
| `speed` | 见 profile | `times`/`values`，只作用于新刷出的墙 |
| `difficulty` | easy | `times` 升档；`weights` 先抽难度再抽墙 |
| `shrink.times` | 70, 140 | 缩圈时刻，最多两次 |
| `chance.spawn-fakes` | 0.7 | 本波是否出假墙 |
| `chance.followup-real` | 0.25 | 真墙走 7 格后是否跟刷 |
| `chance.four-directions` | 0.5 | 假墙是 4 向还是 3 向 |
| `chance.mirror` | 0.5 | 每面墙左右镜像（洞左右对换） |
| `death-fall-blocks` | 5 | 掉到平台以下多少格淘汰 |
| `timed-seconds` | 210 | 限时秒数 |

计分：每刷一波编号 +1，挂在真墙上；真墙走完全程后写入躲墙数。假墙不计。掉台不结算当前这波。

---

## English

Paper **26.2** Hole in the Wall minigame by **KCl**.

Sticky-piston walls with vanilla collision, maps, difficulty-weighted picks, fake walls, follow-up reals, left-right mirror, infinite or timed matches.

Name walls `(map)_(easy|medium|difficult|extreme)_(n).nbt`. `/hitw map <id>` selects the set. Stand on the min corner of a 12×12 floor, `/hitw setorigin` (places `(map)_0`), then `/hitw start timed`.

Kotlin stdlib is shaded into the jar. See [`docs/使用手册.md`](docs/使用手册.md) for a full first-run walkthrough.

---

## 许可证

[CC0 1.0](LICENSE)
