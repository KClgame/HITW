package kcl.hitw.config

import kcl.hitw.HITWplugin
import kcl.hitw.wall.WallDifficulty
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.FileConfiguration

class HitwConfig(private val plugin: HITWplugin) {
	var worldName: String = "world"
	var originX: Int = 0
	var originY: Int = 64
	var originZ: Int = 0
	var mapId: String = "classic"
	var platformId: String = "default"

	var sizeX: Int = 14
	var sizeY: Int = 5
	var sizeZ: Int = 2
	var spawnDistance: Int = 7
	var despawnDistance: Int = 22
	var fakeDespawnDistance: Int = 5
	var followupRealGap: Int = 16
	var pistonExtendTicks: Int = 2

	var chanceSpawnFakes: Double = 0.7
	var chanceFollowupReal: Double = 0.25
	var chanceFourDirections: Double = 0.5
	var chanceMirror: Double = 0.5

	var timedMode: Boolean = true
	var timedSeconds: Int = 210
	var deathFallBlocks: Int = 5

	var profileId: String = "default"
	var speedStart: Int = 8
	var speedTimes: List<Int> = listOf(30, 60, 90, 120, 150, 180)
	var speedValues: List<Int> = listOf(7, 6, 5, 4, 3, 2)

	var difficultyStart: WallDifficulty = WallDifficulty.EASY
	var difficultyOrder: List<WallDifficulty> = WallDifficulty.entries.toList()
	var difficultyTimes: List<Int> = listOf(60, 120, 150)
	var difficultyWeights: Map<WallDifficulty, Map<WallDifficulty, Int>> = defaultWeights()

	var shrinkTimes: List<Int> = listOf(70, 140)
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
		mapId = cfg.getString("arena.map") ?: "classic"
		platformId = cfg.getString("arena.platform") ?: "default"

		sizeX = cfg.getInt("wall.size-x", 14)
		sizeY = cfg.getInt("wall.size-y", 5)
		sizeZ = cfg.getInt("wall.size-z", 2)
		spawnDistance = cfg.getInt("wall.spawn-distance", 7)
		despawnDistance = cfg.getInt("wall.despawn-distance", 22)
		fakeDespawnDistance = cfg.getInt("wall.fake-despawn-distance", 5)
		followupRealGap = cfg.getInt("wall.followup-real-gap", 16)
		pistonExtendTicks = cfg.getInt("wall.piston-extend-ticks", 2).coerceAtLeast(1)

		chanceSpawnFakes = cfg.getDouble("chance.spawn-fakes", 0.7)
		chanceFollowupReal = cfg.getDouble("chance.followup-real", 0.25)
		chanceFourDirections = cfg.getDouble("chance.four-directions", 0.5)
		chanceMirror = cfg.getDouble("chance.mirror", 0.5).coerceIn(0.0, 1.0)
		deathFallBlocks = cfg.getInt("death-fall-blocks", 5).coerceAtLeast(1)

		val requested = cfg.getString("profile") ?: "default"
		val profiles = cfg.getConfigurationSection("profiles")
		profileId = when {
			profiles?.isConfigurationSection(requested) == true -> requested
			profiles?.isConfigurationSection("default") == true -> "default"
			else -> requested
		}
		val active = profiles?.getConfigurationSection(profileId)
		val fallback = profiles?.getConfigurationSection("default")
		loadPace(cfg, active, fallback)

		val sizes = HashMap<Int, Int>()
		cfg.getConfigurationSection("shrink-sizes")?.getKeys(false)?.forEach { key ->
			sizes[key.toInt()] = cfg.getInt("shrink-sizes.$key")
		}
		if (sizes.isNotEmpty()) {
			shrinkSizes = sizes
		}
	}

	fun profileIds(): Set<String> {
		val keys = plugin.config.getConfigurationSection("profiles")?.getKeys(false)
		return if (keys.isNullOrEmpty()) setOf("default") else keys
	}

	fun saveProfile(id: String): Boolean {
		if (id !in profileIds()) {
			return false
		}
		profileId = id
		plugin.config.set("profile", id)
		plugin.saveConfig()
		from(plugin.config)
		return true
	}

	fun speedAt(elapsedSeconds: Int): Int {
		var value = speedStart
		speedTimes.forEachIndexed { index, at ->
			if (elapsedSeconds >= at && index < speedValues.size) {
				value = speedValues[index]
			}
		}
		return value.coerceIn(2, 20)
	}

	fun difficultyAt(elapsedSeconds: Int): WallDifficulty {
		var index = difficultyOrder.indexOf(difficultyStart).coerceAtLeast(0)
		difficultyTimes.forEach { at ->
			if (elapsedSeconds >= at) {
				index++
			}
		}
		return difficultyOrder[index.coerceIn(0, difficultyOrder.lastIndex)]
	}

	fun shrinkStateAt(elapsedSeconds: Int): Int =
		shrinkTimes.count { elapsedSeconds >= it }.coerceIn(0, 2)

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

	fun saveMap(id: String) {
		mapId = id
		plugin.config.set("arena.map", id)
		plugin.saveConfig()
	}

	fun floorSize(shrinkState: Int): Int = shrinkSizes[shrinkState.coerceIn(0, 2)] ?: 12

	private fun loadPace(root: FileConfiguration, active: ConfigurationSection?, fallback: ConfigurationSection?) {
		fun text(path: String, default: String): String =
			active?.getString(path) ?: fallback?.getString(path) ?: root.getString(path) ?: default

		fun number(path: String, default: Int): Int = when {
			active?.contains(path) == true -> active.getInt(path)
			fallback?.contains(path) == true -> fallback.getInt(path)
			else -> root.getInt(path, default)
		}

		fun ints(path: String): List<Int> {
			val fromActive = active?.getIntegerList(path).orEmpty()
			if (fromActive.isNotEmpty()) return fromActive
			val fromFallback = fallback?.getIntegerList(path).orEmpty()
			if (fromFallback.isNotEmpty()) return fromFallback
			return root.getIntegerList(path)
		}

		fun child(path: String): ConfigurationSection? =
			active?.getConfigurationSection(path)
				?: fallback?.getConfigurationSection(path)
				?: root.getConfigurationSection(path)

		timedMode = text("mode", "timed") != "infinite"
		timedSeconds = number("timed-seconds", 210)

		val speed = child("speed")
		speedStart = (speed?.getInt("start") ?: root.getInt("speed.start", 8)).coerceIn(2, 20)
		speedTimes = speed?.getIntegerList("times")?.ifEmpty { null }
			?: ints("speed.times").ifEmpty { listOf(30, 60, 90, 120, 150, 180) }
		speedValues = speed?.getIntegerList("values")?.ifEmpty { null }
			?: ints("speed.values").ifEmpty { listOf(7, 6, 5, 4, 3, 2) }

		val difficulty = child("difficulty")
		difficultyStart = WallDifficulty.parse(difficulty?.getString("start") ?: "easy") ?: WallDifficulty.EASY
		val orderRaw = difficulty?.getStringList("order").orEmpty()
		difficultyOrder = if (orderRaw.isEmpty()) {
			WallDifficulty.entries.toList()
		} else {
			orderRaw.mapNotNull { WallDifficulty.parse(it) }.ifEmpty { WallDifficulty.entries.toList() }
		}
		difficultyTimes = difficulty?.getIntegerList("times")?.ifEmpty { null }
			?: listOf(60, 120, 150)
		difficultyWeights = loadWeights(difficulty)

		val shrink = child("shrink")
		val explicitShrink = shrink?.getIntegerList("times").orEmpty()
		shrinkTimes = if (explicitShrink.isNotEmpty()) {
			explicitShrink.take(2)
		} else {
			val interval = (shrink?.getInt("interval-seconds") ?: 70).coerceAtLeast(1)
			listOf(interval, interval * 2)
		}
	}

	private fun loadWeights(section: ConfigurationSection?): Map<WallDifficulty, Map<WallDifficulty, Int>> {
		val weights = section?.getConfigurationSection("weights") ?: return defaultWeights()
		val result = LinkedHashMap<WallDifficulty, Map<WallDifficulty, Int>>()
		for (fromKey in weights.getKeys(false)) {
			val from = WallDifficulty.parse(fromKey) ?: continue
			val inner = LinkedHashMap<WallDifficulty, Int>()
			val child = weights.getConfigurationSection(fromKey) ?: continue
			for (toKey in child.getKeys(false)) {
				val to = WallDifficulty.parse(toKey) ?: continue
				inner[to] = child.getInt(toKey)
			}
			if (inner.isNotEmpty()) {
				result[from] = inner
			}
		}
		return result.ifEmpty { defaultWeights() }
	}

	companion object {
		fun defaultWeights(): Map<WallDifficulty, Map<WallDifficulty, Int>> = mapOf(
			WallDifficulty.EASY to mapOf(WallDifficulty.EASY to 100),
			WallDifficulty.MEDIUM to mapOf(
				WallDifficulty.MEDIUM to 70,
				WallDifficulty.EASY to 30
			),
			WallDifficulty.DIFFICULT to mapOf(
				WallDifficulty.DIFFICULT to 60,
				WallDifficulty.MEDIUM to 25,
				WallDifficulty.EASY to 15
			),
			WallDifficulty.EXTREME to mapOf(
				WallDifficulty.EXTREME to 55,
				WallDifficulty.DIFFICULT to 25,
				WallDifficulty.MEDIUM to 15,
				WallDifficulty.EASY to 5
			)
		)
	}
}
