# Changelog

## v1.2.0

小版本。主题是 **trap remake**：陷阱重做，并接进对局时钟。

- 开墙后按时间表抽陷阱。一局名册是效果 2、物品 2、攻击 2、环境 3、友善 1
- 热土豆不能吃，持有时冒火焰粒子。钓竿出场 6 耐久，钓实体走原版拉拽和扣耐久，钓鱼不扣耐久
- 烟花弩一次性。原版速度射出，飞行途中不到时爆炸，撞方块立刻炸。后坐和爆炸击退可调
- 烈焰弹是恶魂火球，速度 0.2，不炸方块，打中玩家伤害 0.01
- 鸡、箭、蛋从平台四周射入。蛋不强制清除，对局中不孵鸡
- 掠夺者、僵尸、蜘蛛、史莱姆、尸壳、疣猪兽、守卫、村民 30 秒后强制清掉。雪傀儡仍是 10 秒，烈焰人仍是 12 秒
- 火和蜘蛛网铺在第三平台最内圈基岩上
- 调试指令：`/hitw trap`、`/hitw kit`、`/hitw tune`、`/hitw matrix`、`/hitw blast`
- 死亡聊天里，玩家名和加分的加号、数字是白色，其余是 `#A8B0B0`

## v1.1.3

- 计分板用 MCCI 字体。玩家行从左到右是段位图标、半个空格、皇冠、半个空格、玩家名，名字后面用灰色点填到名次和分数。Boss bar 倒计时叠在灰底上
- 进服登录包把 hardcore 写成 true，血条是极限心，不改世界难度。对局中冒险模式，饥饿效果不掉饱食度
- 摔落没有伤害，也没有摔落音。窒息取消。打中会击退和僵直，不掉血。玩家互打要背包里有 One-Punch Glove（`/hitw glove`）
- 开局在平台上散开落点。开墙前掉下去会回到自己的点。死亡自己点复活，不会进旁观
- 死亡并复活后大标题 Eliminated；时间到是 Victory!。小标题是名次和 survivor!
- 跟刷墙的步速跟前一面墙。Classic 出墙概率按 23 局记录重拟合，见 [`docs/出墙逻辑.md`](docs/出墙逻辑.md)
- 聊天图标改用客户端 MCCI 的 `mcc:icon`

接下来：`trapsystem`。见 [`docs/TODO.md`](docs/TODO.md)。

## v1.1.2

- 出墙第一下：贴墙时红石真充能并保持到第一次前移，不掉电，拆活塞+臂后在前方放新粘性活塞；之后用按下的按钮
- `/hitw death add|list|remove|clear`：死后按顺序传送到相对原点的三维点
- 开局与死后朝向平台中心（只东南西北）
- classic 掉落淘汰 30 格；`join-spawn` 进存档出生点
- 去掉开局 status、出局 Score、first-push debug 聊天
- `maps/classic` 标准主世界存档脚本（从 Fabric MCC 维度铺进 overworld）

## v1.1.1

- 聊天图标改用服务器包字体 `hitw:icon` 专属编码（不再跟 MCCI `mcc:icon` 码点）
  - U+E000 HITW · U+E001 tick · U+E002 warning · U+E003 skull · U+E004 points
- 开局极限模式 + 饥饿效果
- 速度档为整步 tick（含活塞伸出）：开局 10（2 blocks/s）→ 9 → 8 → 7 → 6 → 5 → 4（5 blocks/s）
- 石质按钮一次放下即为按下，给活塞供电
- default 进程：0s 开局，30/60/90/120/150/180s 加速，60/105/150s 加难度，70/140s 缩圈，210s tied
- Game Over 额外播 `mcc:games.global.timer.round_end`
- 服务器资源包 v1.1.0（HUD 隐藏 + `hitw:icon`）：https://github.com/KClgame/resource/releases/tag/v1.1.0

接下来：`trapsystem`，出墙规律拟合。见 [`docs/TODO.md`](docs/TODO.md)。

## v1.1.0

第一个可玩的 **classic demo**。

- 自带 classic 墙（22 张）和平台 `0/1/2` + `_t` 过渡，首次启动写入 `plugins/Hitw/`
- MCC 式开场：标题、倒计时、屏障笼、Game Started
- 限时结算：scoring（You survived the round）、Winner(s)、Game Over；5 秒后个人胜利/死亡数据卡
- 开场音效、缩圈/加速/加难度提示音、加班音乐、胜负曲
- 淘汰烟花瞬爆、`objective.eliminated` / `team_eliminated`、重生后 `early_elimination`
- 对局生存、禁破坏；免疫摔落与挤压（无落地咚）；PVP 无伤害无击退（有空挥音）；血量打中回满
- 出生点 `/hitw spawn`；跳跃 II；死亡不强制重生
- 服务器资源包藏 HUD：https://github.com/KClgame/resource/releases/tag/v1.0.0

## v1.0.2

地图、难度、镜像和音效对得上 MCC HITW 的一版。

- **多地图**：墙 `(map)_(easy|medium|difficult|extreme)_(n).nbt`，平台 `(map)_0/1/2`；`/hitw map` 选择
- **`/hitw setorigin` 后立刻铺当前地图 `_0`**
- **难度加权抽墙**：先抽档再抽墙；default 60/120/150 升到 medium / difficult / extreme
- **进程 profile**：`default`（开局速度 8，之后 7→2）与 `test`（每 30s 10→2）；`/hitw profile`
- **左右镜像**：按墙的左右轴翻转洞、台阶、铁活板门、栅栏；活塞朝向保持推墙方向
- **栅栏/石墙形状锁定**：debug stick 拆开的连接在放置和活塞推动后保持
- 清场包含涂蜡风化切制铜块 / 半砖 / 楼梯，不拆平台
- 推墙音效：每个活塞播放 `mcc:block.piston.slime.extend`（音量 0.4，音调 0.6～0.85，需 MCCI 资源包）

## v1.0.0

基础功能可用的第一版。

- 粘性活塞推动真方块墙，原版碰撞
- 14×5×2 朝北结构，插件旋转东南西
- 假墙、跟刷真墙（走 7 格后在正常刷墙点判定）
- 每面墙独立计步，真墙走满 7+12+3 再清除
- 无限 / 限时、加速、最多两次缩圈
- 掉下平台淘汰；清场不拆 12×12 地板
- 活塞 / 按钮强制清除，无掉落、无破坏音
