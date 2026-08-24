package kcl.hitw.pack

import kcl.hitw.HITWplugin
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ChatPack {
	fun export(plugin: HITWplugin): File {
		val out = File(plugin.dataFolder, "HITW-icons.zip")
		plugin.dataFolder.mkdirs()
		ZipOutputStream(out.outputStream().buffered()).use { zip ->
			listOf(
				"pack.mcmeta",
				"assets/hitw/font/chat.json",
				"assets/hitw/font/icon.json",
				"assets/hitw/textures/font/hitw.png",
				"assets/hitw/textures/font/chip.png",
				"assets/hitw/textures/font/score.png",
				"assets/hitw/textures/font/icon_hitw.png",
				"assets/hitw/textures/font/icon_tick.png",
				"assets/hitw/textures/font/icon_warning.png",
				"assets/hitw/textures/font/icon_skull.png",
				"assets/hitw/textures/font/icon_points.png"
			).forEach { path ->
				val stream = plugin.getResource("resourcepack/$path") ?: return@forEach
				zip.putNextEntry(ZipEntry(path))
				stream.use { it.copyTo(zip) }
				zip.closeEntry()
			}
		}
		return out
	}
}
