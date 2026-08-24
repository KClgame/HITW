"""Build a vanilla-layout Paper world from the Fabric MCC classic save."""
from __future__ import annotations

import shutil
from pathlib import Path

from nbtlib import Byte, File, Float, Int, IntArray, List, String, load

HMCL = Path(r"E:\HMCL\versions\26.2-Fabric\saves\classic")
OUT = Path(r"E:\Plugin\hitw\maps\classic")
LAUNCHER = Path(r"E:\HMCL\versions\26.2-Fabric\saves\classic-server")


def copy_tree(src: Path, dst: Path) -> None:
	if dst.exists():
		shutil.rmtree(dst)
	shutil.copytree(src, dst, ignore=shutil.ignore_patterns("session.lock", "players"))


def flatten_game2(world: Path) -> None:
	game2 = world / "dimensions" / "mcc" / "game-2"
	overworld = world / "dimensions" / "minecraft" / "overworld"
	overworld.mkdir(parents=True, exist_ok=True)
	for part in ("region", "entities", "poi", "data"):
		src = game2 / part
		if not src.exists():
			continue
		dst = overworld / part
		if dst.exists():
			shutil.rmtree(dst)
		shutil.copytree(src, dst)
	mcc = world / "dimensions" / "mcc"
	if mcc.exists():
		shutil.rmtree(mcc)
	players = world / "players"
	if players.exists():
		shutil.rmtree(players)
	lock = world / "session.lock"
	if lock.exists():
		lock.unlink()


def clean_level_dat(world: Path) -> None:
	path = world / "level.dat"
	nbt: File = load(path)
	data = nbt["Data"]
	data["LevelName"] = String("classic")
	data["WasModded"] = Byte(0)
	data["GameType"] = Int(0)
	data["ServerBrands"] = List[String]([String("vanilla")])
	spawn = data["spawn"]
	spawn["dimension"] = String("minecraft:overworld")
	spawn["pos"] = IntArray([Int(255), Int(75), Int(285)])
	spawn["yaw"] = Float(180.0)
	spawn["pitch"] = Float(0.0)
	packs = data["DataPacks"]
	packs["Enabled"] = List[String]([String("vanilla")])
	nbt.save(path)


def main() -> None:
	if not HMCL.exists():
		raise SystemExit(f"missing source {HMCL}")
	print("copy", HMCL, "->", OUT)
	copy_tree(HMCL, OUT)
	flatten_game2(OUT)
	clean_level_dat(OUT)
	print("copy", OUT, "->", LAUNCHER)
	if LAUNCHER.exists():
		shutil.rmtree(LAUNCHER)
	shutil.copytree(OUT, LAUNCHER)
	ow = OUT / "dimensions" / "minecraft" / "overworld" / "region"
	print("overworld regions", len(list(ow.glob("*.mca"))) if ow.exists() else 0)
	print("done", OUT)


if __name__ == "__main__":
	main()
