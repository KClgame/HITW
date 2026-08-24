package kcl.hitw.pack

import kcl.hitw.HITWplugin
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Server pack: blank hearts/hunger plus HITW `hitw:icon` glyphs. */
object HudHidePack {
	fun export(plugin: HITWplugin): Pair<File, String> {
		val out = File(plugin.dataFolder, "hitw-hud-hide.zip")
		plugin.dataFolder.mkdirs()
		ZipOutputStream(out.outputStream().buffered()).use { zip ->
			zip.putNextEntry(ZipEntry("pack.mcmeta"))
			zip.write(PACK_META.toByteArray())
			zip.closeEntry()
			HUD_PATHS.forEach { path ->
				zip.putNextEntry(ZipEntry(path))
				zip.write(EMPTY_PNG)
				zip.closeEntry()
			}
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
    "description": "HITW HUD hide + chat icons v1.1.0"
  }
}
"""

	private val EMPTY_PNG = byteArrayOf(
		0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
		0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
		0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
		0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4.toByte(), 0x89.toByte(),
		0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41, 0x54,
		0x78, 0x9C.toByte(), 0x63, 0x00, 0x01, 0x00, 0x00, 0x05, 0x00, 0x01,
		0x0D, 0x0A, 0x2D, 0xB4.toByte(),
		0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
		0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
	)

	private val ICON_RESOURCES: List<String> = listOf(
		"assets/hitw/font/icon.json",
		"assets/hitw/textures/font/icon_hitw.png",
		"assets/hitw/textures/font/icon_tick.png",
		"assets/hitw/textures/font/icon_warning.png",
		"assets/hitw/textures/font/icon_skull.png",
		"assets/hitw/textures/font/icon_points.png"
	)

	private val HUD_PATHS: List<String> = buildList {
		val hearts = listOf(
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
			"vehicle_container", "vehicle_full", "vehicle_half"
		)
		hearts.forEach { add("assets/minecraft/textures/gui/sprites/hud/heart/$it.png") }
		listOf(
			"food_empty", "food_full", "food_half",
			"food_empty_hunger", "food_full_hunger", "food_half_hunger"
		).forEach { add("assets/minecraft/textures/gui/sprites/hud/$it.png") }
	}
}
