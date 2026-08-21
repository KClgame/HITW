package kcl.hitw.wall

import kcl.hitw.HITWplugin
import org.bukkit.Bukkit
import org.bukkit.structure.Structure
import java.io.File

class StructureLibrary(private val plugin: HITWplugin) {
	private val walls = LinkedHashMap<String, Structure>()
	private val byMap = LinkedHashMap<String, MutableMap<WallDifficulty, MutableList<String>>>()
	private val platforms = HashMap<String, Array<Structure?>>()

	fun load() {
		walls.clear()
		byMap.clear()
		platforms.clear()
		val root = plugin.dataFolder
		root.mkdirs()
		val wallDir = File(root, "walls")
		val platformDir = File(root, "platforms")
		wallDir.mkdirs()
		platformDir.mkdirs()

		val manager = Bukkit.getStructureManager()
		wallDir.listFiles { f -> f.isFile && f.extension.equals("nbt", true) }?.sortedBy { it.name }?.forEach { file ->
			val id = file.nameWithoutExtension
			file.inputStream().use { stream ->
				walls[id] = manager.loadStructure(stream)
			}
			val parsed = parseWallName(id)
			if (parsed == null) {
				plugin.logger.warning("Ignored wall '$id.nbt' (need map_difficulty_number, e.g. classic_easy_01)")
			} else {
				val (mapId, difficulty) = parsed
				byMap.getOrPut(mapId) { LinkedHashMap() }
					.getOrPut(difficulty) { ArrayList() }
					.add(id)
				plugin.logger.info("Loaded wall $id ($mapId / ${difficulty.id})")
			}
		}

		platformDir.listFiles { f -> f.isFile && f.extension.equals("nbt", true) }?.forEach { file ->
			val parsed = parsePlatformName(file.nameWithoutExtension) ?: run {
				plugin.logger.warning("Ignored platform '${file.name}' (need map_0 / map_1 / map_2)")
				return@forEach
			}
			val (mapId, state) = parsed
			val arr = platforms.getOrPut(mapId) { arrayOfNulls(3) }
			file.inputStream().use { stream ->
				arr[state] = manager.loadStructure(stream)
			}
			plugin.logger.info("Loaded platform $mapId state $state")
		}
	}

	fun wall(id: String): Structure? = walls[id]

	fun wallsOf(mapId: String, difficulty: WallDifficulty): List<String> =
		byMap[mapId]?.get(difficulty).orEmpty()

	fun anyWallId(mapId: String): String? =
		byMap[mapId]?.values?.flatten()?.firstOrNull()

	fun wallCount(mapId: String): Int =
		byMap[mapId]?.values?.sumOf { it.size } ?: 0

	fun mapIds(): Set<String> = (byMap.keys + platforms.keys).toSortedSet()

	fun hasMap(mapId: String): Boolean = mapId in byMap || mapId in platforms

	fun platform(mapId: String, state: Int): Structure? =
		platforms[mapId]?.getOrNull(state.coerceIn(0, 2))

	fun hasPlatform(mapId: String, state: Int): Boolean = platform(mapId, state) != null

	fun mapLine(mapId: String): String {
		val counts = WallDifficulty.entries.joinToString(" ") { d ->
			"${d.id}=${wallsOf(mapId, d).size}"
		}
		val plat = (0..2).joinToString("/") { state -> if (hasPlatform(mapId, state)) "y" else "-" }
		return "$mapId walls[$counts] platforms[$plat]"
	}

	companion object {
		fun parseWallName(name: String): Pair<String, WallDifficulty>? {
			val parts = name.split('_')
			if (parts.size < 3) return null
			if (parts.last().toIntOrNull() == null) return null
			val difficulty = WallDifficulty.parse(parts[parts.size - 2]) ?: return null
			val mapId = parts.dropLast(2).joinToString("_")
			if (mapId.isEmpty()) return null
			return mapId to difficulty
		}

		fun parsePlatformName(name: String): Pair<String, Int>? {
			val parts = name.split('_')
			if (parts.size < 2) return null
			val state = parts.last().toIntOrNull() ?: return null
			if (state !in 0..2) return null
			val mapId = parts.dropLast(1).joinToString("_")
			if (mapId.isEmpty()) return null
			return mapId to state
		}
	}
}
