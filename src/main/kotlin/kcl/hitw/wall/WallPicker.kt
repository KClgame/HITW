package kcl.hitw.wall

import kotlin.random.Random

object WallPicker {
	fun pick(
		library: StructureLibrary,
		mapId: String,
		current: WallDifficulty,
		weights: Map<WallDifficulty, Map<WallDifficulty, Int>>,
		random: Random = Random.Default
	): String? {
		val available = WallDifficulty.entries.filter { library.wallsOf(mapId, it).isNotEmpty() }
		if (available.isEmpty()) {
			return library.anyWallId(mapId)
		}
		val table = weights[current] ?: mapOf(current to 100)
		val weighted = available.map { it to (table[it] ?: 0) }.filter { it.second > 0 }
		val pool = if (weighted.isEmpty()) available.map { it to 1 } else weighted
		val total = pool.sumOf { it.second }
		var roll = random.nextInt(total)
		var chosen = pool.last().first
		for ((difficulty, weight) in pool) {
			roll -= weight
			if (roll < 0) {
				chosen = difficulty
				break
			}
		}
		return library.wallsOf(mapId, chosen).random(random)
	}
}
