import hashlib
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
out = root / "hitw-hud-hide.zip"
rp = root / "src" / "main" / "resources" / "resourcepack"

pack_meta = """{
  "pack": {
    "pack_format": 61,
    "min_format": 61,
    "max_format": 99999,
    "supported_formats": { "min_inclusive": 61, "max_inclusive": 99999 },
    "description": "HITW HUD hide + chat icons v1.1.0"
  }
}
"""

empty_png = bytes([
	0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
	0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
	0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
	0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4, 0x89,
	0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41, 0x54,
	0x78, 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00, 0x05, 0x00, 0x01,
	0x0D, 0x0A, 0x2D, 0xB4,
	0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
	0xAE, 0x42, 0x60, 0x82,
])

hearts = [
	"container", "container_blinking", "container_hardcore", "container_hardcore_blinking",
	"full", "full_blinking", "half", "half_blinking",
	"hardcore_full", "hardcore_full_blinking", "hardcore_half", "hardcore_half_blinking",
	"poisoned_full", "poisoned_full_blinking", "poisoned_half", "poisoned_half_blinking",
	"poisoned_hardcore_full", "poisoned_hardcore_full_blinking",
	"poisoned_hardcore_half", "poisoned_hardcore_half_blinking",
	"withered_full", "withered_full_blinking", "withered_half", "withered_half_blinking",
	"withered_hardcore_full", "withered_hardcore_full_blinking",
	"withered_hardcore_half", "withered_hardcore_half_blinking",
	"frozen_full", "frozen_full_blinking", "frozen_half", "frozen_half_blinking",
	"frozen_hardcore_full", "frozen_hardcore_full_blinking",
	"frozen_hardcore_half", "frozen_hardcore_half_blinking",
	"absorbing_full", "absorbing_full_blinking", "absorbing_half", "absorbing_half_blinking",
	"absorbing_hardcore_full", "absorbing_hardcore_full_blinking",
	"absorbing_hardcore_half", "absorbing_hardcore_half_blinking",
	"vehicle_container", "vehicle_full", "vehicle_half",
]
food = ["food_empty", "food_full", "food_half", "food_empty_hunger", "food_full_hunger", "food_half_hunger"]
hud = [f"assets/minecraft/textures/gui/sprites/hud/heart/{name}.png" for name in hearts]
hud += [f"assets/minecraft/textures/gui/sprites/hud/{name}.png" for name in food]
icons = [
	"assets/hitw/font/icon.json",
	"assets/hitw/textures/font/icon_hitw.png",
	"assets/hitw/textures/font/icon_tick.png",
	"assets/hitw/textures/font/icon_warning.png",
	"assets/hitw/textures/font/icon_skull.png",
	"assets/hitw/textures/font/icon_points.png",
]


def write(zip_file: zipfile.ZipFile, name: str, data: bytes) -> None:
	info = zipfile.ZipInfo(name)
	info.date_time = (2026, 1, 1, 0, 0, 0)
	info.compress_type = zipfile.ZIP_DEFLATED
	zip_file.writestr(info, data)


if out.exists():
	out.unlink()
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as zip_file:
	write(zip_file, "pack.mcmeta", pack_meta.encode("utf-8"))
	for path in hud:
		write(zip_file, path, empty_png)
	for path in icons:
		write(zip_file, path, (rp / path).read_bytes())

sha1 = hashlib.sha1(out.read_bytes()).hexdigest()
print(out)
print(out.stat().st_size)
print(sha1)
