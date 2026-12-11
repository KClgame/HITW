package kcl.hitw.config

import kcl.hitw.HITWplugin
import kcl.hitw.game.PlayerPlus
import kcl.hitw.game.PlayerRank
import kcl.hitw.wall.WallDifficulty
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.FileConfiguration
import java.util.UUID

class HitwConfig(private val plugin: HITWplugin) {
	var worldName: String = "world"
	var originX: Int = 0
	var originY: Int = 64
	var originZ: Int = 0
	var joinSpawnX: Double? = null
	var joinSpawnY: Double? = null
	var joinSpawnZ: Double? = null
	var mapId: String = "classic"
	var platformId: String = "default"

	var sizeX: Int = 14
	var sizeY: Int = 5
	var sizeZ: Int = 2
	var spawnDistance: Int = 11
	var despawnDistance: Int = 26
	var fakeDespawnDistance: Int = 8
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
	var speedStart: Int = 10
	var speedTimes: List<Int> = listOf(30, 60, 90, 120, 150, 180)
	var speedValues: List<Int> = listOf(9, 8, 7, 6, 5, 4)

	var difficultyStart: WallDifficulty = WallDifficulty.EASY
	var difficultyOrder: List<WallDifficulty> = WallDifficulty.entries.toList()
	var difficultyTimes: List<Int> = listOf(60, 105, 150)
	var difficultyWeights: Map<WallDifficulty, Map<WallDifficulty, Int>> = defaultWeights()

	var shrinkTimes: List<Int> = listOf(70, 140)
	var shrinkSizes: Map<Int, Int> = mapOf(0 to 12, 1 to 10, 2 to 8)

	data class MapSpawn(val x: Int, val y: Int, val z: Int) {
		fun toLocation(world: World, originX: Int, originY: Int, originZ: Int): Location =
			Location(world, originX + x + 0.5, originY + y.toDouble(), originZ + z + 0.5)
	}

	fun platformCenterX(): Double = originX + 6.0

	fun platformCenterZ(): Double = originZ + 6.0

	/** Yaw is one of 0/90/180/-90 (south/west/north/east) looking at the 12x12 center. */
	fun facingCenter(loc: Location): Location {
		val dx = platformCenterX() - loc.x
		val dz = platformCenterZ() - loc.z
		loc.yaw = when {
			kotlin.math.abs(dx) >= kotlin.math.abs(dz) -> if (dx >= 0) -90f else 90f
			else -> if (dz >= 0) 0f else 180f
		}
		loc.pitch = 0f
		return loc
	}

	fun applyWorldSpawn() {
		val world = world() ?: return
		val x = joinSpawnX ?: return
		val y = joinSpawnY ?: return
		val z = joinSpawnZ ?: return
		world.setSpawnLocation(Location(world, x, y, z).also { facingCenter(it) })
	}

	/** Per-map post-death teleports. 3D offsets from origin; used in add order. */
	var mapDeathSpawns: MutableMap<String, MutableList<MapSpawn>> = HashMap()

	/** Privilege badges. Missing players use [PlayerRank.CONTESTANT]. */
	private val playerRanks: MutableMap<UUID, PlayerRank> = HashMap()
	private val playerPluses: MutableMap<UUID, PlayerPlus> = HashMap()

	fun playerRank(id: UUID): PlayerRank = playerRanks[id] ?: PlayerRank.CONTESTANT

	fun playerPlus(id: UUID): PlayerPlus? = playerPluses[id]

	fun savePlayerPlus(id: UUID, plus: PlayerPlus?) {
		if (plus == null) {
			playerPluses.remove(id)
			plugin.config.set("player-pluses.$id", null)
		} else {
			playerPluses[id] = plus
			plugin.config.set("player-pluses.$id", plus.id)
		}
		plugin.saveConfig()
	}

	fun savePlayerRank(id: UUID, rank: PlayerRank) {
		if (rank == PlayerRank.CONTESTANT) {
			playerRanks.remove(id)
			plugin.config.set("player-ranks.$id", null)
		} else {
			playerRanks[id] = rank
			plugin.config.set("player-ranks.$id", rank.id)
		}
		plugin.saveConfig()
	}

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
		val join = cfg.getConfigurationSection("arena.join-spawn")
		if (join != null && join.contains("x") && join.contains("y") && join.contains("z")) {
			joinSpawnX = join.getDouble("x")
			joinSpawnY = join.getDouble("y")
			joinSpawnZ = join.getDouble("z")
		} else {
			joinSpawnX = null
			joinSpawnY = null
			joinSpawnZ = null
		}
		mapId = cfg.getString("arena.map") ?: "classic"
		platformId = cfg.getString("arena.platform") ?: "default"

		sizeX = cfg.getInt("wall.size-x", 14)
		sizeY = cfg.getInt("wall.size-y", 5)
		sizeZ = cfg.getInt("wall.size-z", 2)
		spawnDistance = cfg.getInt("wall.spawn-distance", 11)
		despawnDistance = cfg.getInt("wall.despawn-distance", 26)
		fakeDespawnDistance = cfg.getInt("wall.fake-despawn-distance", 8)
		followupRealGap = cfg.getInt("wall.followup-real-gap", 16)
		pistonExtendTicks = cfg.getInt("wall.piston-extend-ticks", 2).coerceAtLeast(1)

		chanceSpawnFakes = cfg.getDouble("chance.spawn-fakes", 0.7)
		chanceFollowupReal = cfg.getDouble("chance.followup-real", 0.25)
		chanceFourDirections = cfg.getDouble("chance.four-directions", 0.5)
		chanceMirror = cfg.getDouble("chance.mirror", 0.5).coerceIn(0.0, 1.0)
		deathFallBlocks = deathFallFrom(cfg, mapId)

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
		loadMapDeathSpawns(cfg)
		loadPlayerRanks(cfg)
	}

	private fun loadPlayerRanks(cfg: FileConfiguration) {
		playerRanks.clear()
		playerPluses.clear()
		var movedPlus = false
		val section = cfg.getConfigurationSection("player-ranks")
		if (section != null) {
			for (key in section.getKeys(false)) {
				val id = runCatching { UUID.fromString(key) }.getOrNull() ?: continue
				val raw = section.getString(key) ?: continue
				val plus = PlayerPlus.parse(raw)
				if (plus != null) {
					playerPluses[id] = plus
					cfg.set("player-ranks.$key", null)
					cfg.set("player-pluses.$key", plus.id)
					movedPlus = true
					continue
				}
				val rank = PlayerRank.parse(raw) ?: continue
				playerRanks[id] = rank
			}
		}
		if (movedPlus) plugin.saveConfig()
		val pluses = cfg.getConfigurationSection("player-pluses") ?: return
		for (key in pluses.getKeys(false)) {
			val id = runCatching { UUID.fromString(key) }.getOrNull() ?: continue
			val plus = PlayerPlus.parse(pluses.getString(key) ?: continue) ?: continue
			playerPluses[id] = plus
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
		return value.coerceIn(4, 20)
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
		deathFallBlocks = deathFallFrom(plugin.config, mapId)
	}

	fun saveDeathFallBlocks(blocks: Int) {
		deathFallBlocks = blocks.coerceAtLeast(1)
		plugin.config.set("maps.$mapId.death-fall-blocks", deathFallBlocks)
		plugin.saveConfig()
	}

	private fun deathFallFrom(cfg: FileConfiguration, map: String): Int {
		val mapped = cfg.getInt("maps.$map.death-fall-blocks", 0)
		if (mapped > 0) return mapped
		return cfg.getInt("death-fall-blocks", 5).coerceAtLeast(1)
	}

	fun deathSpawnsFor(map: String = mapId): List<MapSpawn> = mapDeathSpawns[map].orEmpty()

	fun addDeathSpawn(x: Int, y: Int, z: Int, map: String = mapId) {
		val list = mapDeathSpawns.getOrPut(map) { ArrayList() }
		list.add(MapSpawn(x, y, z))
		writeDeathSpawns(map)
	}

	fun removeDeathSpawn(index: Int, map: String = mapId): Boolean {
		val list = mapDeathSpawns[map] ?: return false
		if (index !in list.indices) return false
		list.removeAt(index)
		writeDeathSpawns(map)
		return true
	}

	fun clearDeathSpawns(map: String = mapId) {
		mapDeathSpawns[map] = ArrayList()
		writeDeathSpawns(map)
	}

	private fun loadMapDeathSpawns(cfg: FileConfiguration) {
		val loaded = HashMap<String, MutableList<MapSpawn>>()
		val maps = cfg.getConfigurationSection("maps") ?: return run { mapDeathSpawns = loaded }
		for (id in maps.getKeys(false)) {
			val rows = maps.getMapList("$id.death-spawns")
			val list = ArrayList<MapSpawn>()
			for (row in rows) {
				val x = (row["x"] as? Number)?.toInt() ?: continue
				val y = (row["y"] as? Number)?.toInt() ?: continue
				val z = (row["z"] as? Number)?.toInt() ?: continue
				list.add(MapSpawn(x, y, z))
			}
			loaded[id] = list
		}
		mapDeathSpawns = loaded
	}

	private fun writeDeathSpawns(map: String) {
		val list = mapDeathSpawns[map].orEmpty().map { spawn ->
			linkedMapOf("x" to spawn.x, "y" to spawn.y, "z" to spawn.z)
		}
		plugin.config.set("maps.$map.death-spawns", list)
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
		speedStart = (speed?.getInt("start") ?: root.getInt("speed.start", 10)).coerceIn(4, 20)
		speedTimes = speed?.getIntegerList("times")?.ifEmpty { null }
			?: ints("speed.times").ifEmpty { listOf(30, 60, 90, 120, 150, 180) }
		speedValues = (speed?.getIntegerList("values")?.ifEmpty { null }
			?: ints("speed.values").ifEmpty { listOf(9, 8, 7, 6, 5, 4) })
			.map { it.coerceIn(4, 20) }

		val difficulty = child("difficulty")
		difficultyStart = WallDifficulty.parse(difficulty?.getString("start") ?: "easy") ?: WallDifficulty.EASY
		val orderRaw = difficulty?.getStringList("order").orEmpty()
		difficultyOrder = if (orderRaw.isEmpty()) {
			WallDifficulty.entries.toList()
		} else {
			orderRaw.mapNotNull { WallDifficulty.parse(it) }.ifEmpty { WallDifficulty.entries.toList() }
		}
		difficultyTimes = difficulty?.getIntegerList("times")?.ifEmpty { null }
			?: listOf(60, 105, 150)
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
