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
    "description": "HITW chat icons v1.3.0"
  }
}
"""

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
	for path in icons:
		write(zip_file, path, (rp / path).read_bytes())

sha1 = hashlib.sha1(out.read_bytes()).hexdigest()
print(out)
print(out.stat().st_size)
print(sha1)
