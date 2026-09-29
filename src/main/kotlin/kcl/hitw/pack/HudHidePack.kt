package kcl.hitw.pack

import kcl.hitw.HITWplugin
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Client pack: HITW `hitw:icon` glyphs. Hearts and hunger stay vanilla. */
object HudHidePack {
	fun export(plugin: HITWplugin): Pair<File, String> {
		val out = File(plugin.dataFolder, "hitw-hud-hide.zip")
		plugin.dataFolder.mkdirs()
		ZipOutputStream(out.outputStream().buffered()).use { zip ->
			zip.putNextEntry(ZipEntry("pack.mcmeta"))
			zip.write(PACK_META.toByteArray())
			zip.closeEntry()
			ICON_RESOURCES.forEach { path ->
				val stream = plugin.getResource("resourcepack/$path") ?: return@forEach
				zip.putNextEntry(ZipEntry(path))
				stream.use { it.copyTo(zip) }
				zip.closeEntry()
			}
		}
		val sha1 = MessageDigest.getInstance("SHA-1").digest(out.readBytes())
			.joinToString("") { b -> "%02x".format(b) }
		return out to sha1
	}

	private const val PACK_META = """
{
  "pack": {
    "pack_format": 61,
    "min_format": 61,
    "max_format": 99999,
    "supported_formats": { "min_inclusive": 61, "max_inclusive": 99999 },
    "description": "HITW chat icons v1.3.0"
  }
}
"""

	private val ICON_RESOURCES: List<String> = listOf(
		"assets/hitw/font/icon.json",
		"assets/hitw/textures/font/icon_hitw.png",
		"assets/hitw/textures/font/icon_tick.png",
		"assets/hitw/textures/font/icon_warning.png",
		"assets/hitw/textures/font/icon_skull.png",
		"assets/hitw/textures/font/icon_points.png"
	)
}
