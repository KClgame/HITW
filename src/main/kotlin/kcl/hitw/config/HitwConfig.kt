package kcl.hitw.config

import kcl.hitw.HITWplugin
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.configuration.file.FileConfiguration

data class PaceEvent(
	val atSeconds: Int,
	val stepTicks: Int?,
	val shrinkTo: Int?
)

class HitwConfig(private val plugin: HITWplugin) {
	var worldName: String = "world"
	var originX: Int = 0
	var originY: Int = 64
	var originZ: Int = 0
	var platformId: String = "default"

	var sizeX: Int = 14
	var sizeY: Int = 5
	var sizeZ: Int = 2
	var spawnDistance: Int = 7
	var despawnDistance: Int = 22
	var fakeDespawnDistance: Int = 5
	var followupRealGap: Int = 16
	var stepTicks: Int = 8
	var pistonExtendTicks: Int = 2

	var chanceSpawnFakes: Double = 0.7
	var chanceFollowupReal: Double = 0.25
	var chanceFourDirections: Double = 0.5

	var timedMode: Boolean = false
	var timedSeconds: Int = 180
	var deathFallBlocks: Int = 5

	var pace: List<PaceEvent> = emptyList()
	var shrinkSizes: Map<Int, Int> = mapOf(0 to 12, 1 to 10, 2 to 8)

	fun reload() {
		plugin.saveDefaultConfig()
		plugin.reloadConfig()
		from(plugin.config)
	}

	fun from(cfg: FileConfiguration) {
		worldName = cfg.getString("arena.world") ?: "world"
		originX = cfg.getInt("arena.origin.x")
		originY = cfg.getInt("arena.origin.y")
		originZ = cfg.getInt("arena.origin.z")
		platformId = cfg.getString("arena.platform") ?: "default"

		sizeX = cfg.getInt("wall.size-x", 14)
		sizeY = cfg.getInt("wall.size-y", 5)
		sizeZ = cfg.getInt("wall.size-z", 2)
		spawnDistance = cfg.getInt("wall.spawn-distance", 7)
		despawnDistance = cfg.getInt("wall.despawn-distance", 22)
		fakeDespawnDistance = cfg.getInt("wall.fake-despawn-distance", 5)
		followupRealGap = cfg.getInt("wall.followup-real-gap", 16)
		stepTicks = cfg.getInt("wall.step-ticks", 8).coerceIn(2, 20)
		pistonExtendTicks = cfg.getInt("wall.piston-extend-ticks", 2).coerceAtLeast(1)

		chanceSpawnFakes = cfg.getDouble("chance.spawn-fakes", 0.7)
		chanceFollowupReal = cfg.getDouble("chance.followup-real", 0.25)
		chanceFourDirections = cfg.getDouble("chance.four-directions", 0.5)

		timedMode = cfg.getString("mode") == "timed"
		timedSeconds = cfg.getInt("timed-seconds", 180)
		deathFallBlocks = cfg.getInt("death-fall-blocks", 5).coerceAtLeast(1)

		pace = cfg.getMapList("pace").map { raw ->
			val map = raw as Map<*, *>
			PaceEvent(
				atSeconds = (map["at-seconds"] as Number).toInt(),
				stepTicks = (map["step-ticks"] as? Number)?.toInt(),
				shrinkTo = (map["shrink-to"] as? Number)?.toInt()
			)
		}.sortedBy { it.atSeconds }

		val sizes = HashMap<Int, Int>()
		cfg.getConfigurationSection("shrink-sizes")?.getKeys(false)?.forEach { key ->
			sizes[key.toInt()] = cfg.getInt("shrink-sizes.$key")
		}
		if (sizes.isNotEmpty()) {
			shrinkSizes = sizes
		}
	}

	fun world(): World? = Bukkit.getWorld(worldName)

	fun origin(): Location? {
		val world = world() ?: return null
		return Location(world, originX.toDouble(), originY.toDouble(), originZ.toDouble())
	}

	fun saveOrigin(world: World, x: Int, y: Int, z: Int) {
		worldName = world.name
		originX = x
		originY = y
		originZ = z
		val cfg = plugin.config
		cfg.set("arena.world", worldName)
		cfg.set("arena.origin.x", x)
		cfg.set("arena.origin.y", y)
		cfg.set("arena.origin.z", z)
		plugin.saveConfig()
	}

	fun floorSize(shrinkState: Int): Int = shrinkSizes[shrinkState.coerceIn(0, 2)] ?: 12
}
