# HITW

**English** | **中文**

Paper **26.2** Hole in the Wall minigame. Author **KCl**.

Piston-pushed real blocks, vanilla entity collision, fake walls, timed/infinite modes.

**Source:** https://github.com/KClgame/HITW

---

## English

### Requirements

- Paper 26.2
- Java 25
- Wall `.nbt` files you save from singleplayer (14×5×2, pistons facing **north**)

### Install

1. Build: `.\gradlew.bat build -x test`  (or IDEA Gradle `build`)
2. Put `build/libs/hitw-1.0.0.jar` in the Paper 26.2 server `plugins/` folder.
3. Copy wall/platform structures into `plugins/Hitw/walls/` and `plugins/Hitw/platforms/`.

### Structures

Build in singleplayer with a structure block, size **14 × 5 × 2**:

- Pistons `facing=north`, wall on the north side of the pistons
- Allowed blocks: slime, pushable full blocks, oak stairs/slabs, oak fence, nether brick fence, iron trapdoor, cobblestone wall
- Save as `wall_01` etc. Copy the `.nbt` from `saves/<world>/generated/<namespace>/structures/`
- Plugin rotates that north-facing template for east/south/west — do not make four copies

Platforms (three states, two shrinks):

- `default_0.nbt` full 12×12
- `default_1.nbt` first shrink
- `default_2.nbt` second shrink

### Commands

`/hitw setorigin` — min corner of the 12×12 floor (stand on it)

`/hitw start infinite` or `/hitw start timed`

`/hitw pause` / `resume` / `stop` / `reload` / `status`

---

## 中文

Paper **26.2** 的 Hole in the Wall。作者 **KCl**。

墙是活塞推的真方块，碰撞走原版；有假墙、无限/限时。

### 结构

单人档结构方块，尺寸 **14×5×2**，活塞朝北，墙在活塞北侧。只做朝北一张，插件会旋转到另外三个方向。

平台三份：完整 / 第一次缩圈 / 第二次缩圈。

文件放到 `plugins/Hitw/walls/` 和 `plugins/Hitw/platforms/`。

### 指令

站在 12×12 最小角：`/hitw setorigin`  
开局：`/hitw start infinite` 或 `timed`
