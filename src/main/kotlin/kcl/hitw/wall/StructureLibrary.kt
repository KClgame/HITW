package kcl.hitw.wall

import kcl.hitw.HITWplugin
import org.bukkit.Bukkit
import org.bukkit.structure.Structure
import java.io.File

class StructureLibrary(private val plugin: HITWplugin) {
	private val walls = LinkedHashMap<String, Structure>()
	private val platforms = HashMap<String, Array<Structure?>>()

	fun load() {
		walls.clear()
		platforms.clear()
		val root = plugin.dataFolder
		root.mkdirs()
		val wallDir = File(root, "walls")
		val platformDir = File(root, "platforms")
		wallDir.mkdirs()
		platformDir.mkdirs()

		val manager = Bukkit.getStructureManager()
		wallDir.listFiles { f -> f.isFile && f.extension.equals("nbt", true) }?.sortedBy { it.name }?.forEach { file ->
			file.inputStream().use { stream ->
				walls[file.nameWithoutExtension] = manager.loadStructure(stream)
			}
			plugin.logger.info("Loaded wall ${file.name}")
		}

		platformDir.listFiles { f -> f.isFile && f.extension.equals("nbt", true) }?.forEach { file ->
			val name = file.nameWithoutExtension
			val state = name.substringAfterLast('_').toIntOrNull()
			val id = if (state != null) name.substringBeforeLast('_') else name
			val index = state ?: 0
			val arr = platforms.getOrPut(id) { arrayOfNulls(3) }
			if (index in 0..2) {
				file.inputStream().use { stream ->
					arr[index] = manager.loadStructure(stream)
				}
				plugin.logger.info("Loaded platform $id state $index")
			}
		}
	}

	fun randomWallId(): String? = if (walls.isEmpty()) null else walls.keys.random()

	fun wall(id: String): Structure? = walls[id]

	fun wallIds(): Collection<String> = walls.keys

	fun platform(id: String, state: Int): Structure? =
		platforms[id]?.getOrNull(state.coerceIn(0, 2))
			?: platforms[id]?.firstOrNull { it != null }
}
