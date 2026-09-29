# HITW

Paper **26.2** 的 Hole in the Wall 小游戏。作者 **KCl**。

**v1.1.3**：计分板、极限心、One-Punch Glove，classic 出墙按 23 局记录重拟合。

[![Paper](https://img.shields.io/badge/Paper-26.2-blue)](https://papermc.io/)
[![Java](https://img.shields.io/badge/Java-25-orange)](https://adoptium.net/)
[![License](https://img.shields.io/badge/license-CC0-lightgrey)](LICENSE)

**插件仓库：** https://github.com/KClgame/HITW  
从零开一局：[`docs/使用手册.md`](docs/使用手册.md)  
Classic 出墙规则：[`docs/出墙逻辑.md`](docs/出墙逻辑.md)

---

## v1.1.0 demo 能玩什么

- 自带 classic 墙（easy/medium/difficult/extreme）和平台 `0/1/2` + 开场/缩圈过渡 `_t`
- `/hitw start timed`：冒险式开场（标题、倒计时、`classic_0_t` 屏障笼）→ Game Started → 出墙
- 掉下平台淘汰（烟花瞬爆、淘汰音、5 秒后个人结算卡）；时间到立刻 scoring + Winner(s) + Game Over，5 秒后胜利数据卡
- 进服包标记 hardcore，血条是极限心，不改世界难度。对局中玩家为冒险模式，不能敲方块；饥饿效果不掉饱食度；免疫摔落（含摔落音效）、挤压和窒息。玩家之间不能互打，除非背包里有 One-Punch Glove。打中会击退和僵直，但不掉血、打不死
- 跳跃 II（无粒子）；死亡不强制点重生，自己点完送回出生点
- 需要客户端 **MCCI 材质** 才有 Pinch 字体、计分板图标和 `mcc:` 音效。服务器不再下发材质包

---

## 环境

| 项 | 要求 |
| --- | --- |
| 服务端 | Paper **26.2** |
| Java | **25** |
| 客户端 | Minecraft **26.2** + 建议 MCCI 资源包 |
| 墙结构 | 已打包 classic；也可自己做 14×5×2 朝北 `.nbt` |

Kotlin 标准库已打进 jar。

---

## 安装

1. 从 [Releases](https://github.com/KClgame/HITW/releases) 下载 `hitw-1.1.3.jar`，或：

   ```bat
   gradlew.bat build -x test
   ```

2. 把 `build/libs/hitw-1.1.3.jar` 放到 Paper 的 `plugins/`。
3. 启动一次。插件会把自带 classic 墙/平台写到 `plugins/Hitw/walls/` 和 `platforms/`（已有同名文件不覆盖）。
4. 客户端启用 **MCCI** 材质。
5. 进游戏站在 12×12 地板 **最小角**，`/hitw setorigin`。开局会在平台上随机散开，不用记出生点。
6. `/hitw start timed`。

IDEA：Gradle wrapper **9.7**，任务 `runServer`，26.2 客户端连 `127.0.0.1`。

---

## 指令

默认 OP（`hitw.admin`）。

| 指令 | 作用 |
| --- | --- |
| `/hitw maps` | 地图和墙/平台数量 |
| `/hitw map <name>` | 选地图 |
| `/hitw profile [name]` | `default` 正式进程；`test` 每 30s 从 10 加到 2 |
| `/hitw setorigin` | 脚下为 12×12 最小角，并铺 `(map)_0` |
| `/hitw fall [n]` | 掉到平台以下多少格淘汰 |
| `/hitw start timed` / `infinite` | 限时 / 无限 |
| `/hitw pause` / `resume` | 暂停 / 继续 |
| `/hitw stop` | 结束并清墙（留平台） |
| `/hitw clear` | 只清场上 HITW 方块 |
| `/hitw reload` | 重载配置和 nbt |
| `/hitw status` | 运行状态 |
| `/hitw test` | 播报/开场/缩圈等测试 |

`/hitw test` 子项：`intro` `end_tied` `tied` `elim` `endclear` `shrink` `warn`。

---

## 墙和平台

- 墙：`(map)_(easy\|medium\|difficult\|extreme)_(n).nbt`，Size **14×5×2**，活塞朝北
- 平台：`(map)_0/1/2.nbt`；开场/缩圈闪：`(map)_0_t/1_t/2_t.nbt`
- demo 已带 classic 全套，首次启动自动安装

---

## 配置摘要

`plugins/Hitw/config.yml`（`/hitw reload` 或重启）：

| 项 | 默认 | 含义 |
| --- | --- | --- |
| `wall.spawn-distance` | 11 | 刷墙点离台边 |
| `wall.despawn-distance` | 26 | 真墙走多少步清除 |
| `arena.map` | classic | 当前地图 |
| `profile` | default | 进程表 |
| `maps.<id>.death-fall-blocks` | classic 30 | 该地图平台以下多少格淘汰 |
| `timed-seconds` | 210 | 限时秒数 |

Classic 出墙细节见 [`docs/出墙逻辑.md`](docs/出墙逻辑.md)。

接下来：[`docs/TODO.md`](docs/TODO.md)（trapsystem）。

---

## English

Paper **26.2** Hole in the Wall by **KCl**. **v1.1.3** adds the MCCI sidebar and boss-bar clock, hardcore hearts without changing world difficulty, and the One-Punch Glove.

Timed start plays an MCC-style intro, then walls. Drop off the platform to eliminate. Client should use the MCCI resource pack for the Pinch font, icons, and sounds. The login packet marks hardcore so hearts use the hardcore sprites, without changing world difficulty. Players are set to adventure, with the hunger effect held so food does not drop. Next: trapsystem.

Stand on the min corner of a 12×12 floor, `/hitw setorigin`, `/hitw start timed`. Players are scattered on random platform blocks. Before walls start, falling through the death line sends them back to their own block.

---

## 许可证

[CC0 1.0](LICENSE)
