package kcl.hitw.game

import kcl.hitw.HITWplugin
import kcl.hitw.arena.WallDirection
import kcl.hitw.config.HitwConfig
import kcl.hitw.wall.WallDifficulty
import kcl.hitw.wall.WallInstance
import kcl.hitw.wall.WallPicker
import kcl.hitw.wall.WallSpawner
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask
import kotlin.random.Random

class GameSession(
	private val plugin: HITWplugin,
	private val config: HitwConfig,
	private val spawner: WallSpawner
) {
	var running: Boolean = false
		private set
	var paused: Boolean = false
		private set

	var waveIndex: Int = 0
		private set
	var survivedWalls: Int = 0
		private set
	var shrinkState: Int = 0
		private set
	var currentStepTicks: Int = 8
		private set
	var currentDifficulty: WallDifficulty = WallDifficulty.EASY
		private set

	private val walls = ArrayList<WallInstance>()
	private var tickTask: BukkitTask? = null
	private var secondTask: BukkitTask? = null
	private var elapsedSeconds: Int = 0
	private var stopSpawning: Boolean = false
	private var lastReal: WallInstance? = null
	private var followupChecked: Boolean = false

	fun start(timed: Boolean): Boolean {
		if (plugin.structures.wallCount(config.mapId) == 0) {
			broadcast("No walls for map '${config.mapId}'. Files must be (map)_(easy|medium|difficult|extreme)_(number).nbt")
			return false
		}
		stop(announce = false)
		running = true
		paused = false
		waveIndex = 0
		survivedWalls = 0
		shrinkState = 0
		currentStepTicks = config.speedStart
		currentDifficulty = config.difficultyStart
		elapsedSeconds = 0
		stopSpawning = false
		walls.clear()
		lastReal = null
		followupChecked = false
		config.timedMode = timed
		spawner.placePlatform(0)
		spawnWave()
		tickTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable { tickWalls() }, 1L, 1L)
		secondTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable { tickSecond() }, 20L, 20L)
		broadcast("HITW started map=${config.mapId} profile=${config.profileId} (${if (timed) "timed ${config.timedSeconds}s" else "infinite"}) speed=${currentStepTicks} diff=${currentDifficulty.id}.")
		return true
	}

	fun pause() {
		if (!running || paused) return
		paused = true
		broadcast("HITW paused.")
	}

	fun resume() {
		if (!running || !paused) return
		paused = false
		broadcast("HITW resumed.")
	}

	fun stop(announce: Boolean = true) {
		tickTask?.cancel()
		secondTask?.cancel()
		tickTask = null
		secondTask = null
		walls.forEach { it.clearVolume() }
		walls.clear()
		spawner.clearArena()
		running = false
		paused = false
		if (announce) {
			broadcast("HITW ended. Walls dodged: $survivedWalls")
		}
	}

	fun eliminate(player: Player) {
		if (!running) return
		player.sendMessage("You fell! Walls dodged: $survivedWalls")
		broadcast("${player.name} is out. Score: $survivedWalls")
		stop(announce = false)
	}

	fun clearField() {
		walls.forEach { it.clearVolume() }
		walls.clear()
		spawner.clearArena()
	}

	fun placePreviewPlatform(): Boolean = spawner.placePlatform(0)

	fun statusLine(): String =
		"running=$running paused=$paused map=${config.mapId} profile=${config.profileId} diff=${currentDifficulty.id} wave=$waveIndex dodged=$survivedWalls walls=${walls.size} speed=$currentStepTicks shrink=$shrinkState t=${elapsedSeconds}s"

	private fun tickWalls() {
		if (!running || paused) return
		val iterator = walls.iterator()
		while (iterator.hasNext()) {
			val wall = iterator.next()
			when (wall.tick()) {
				WallInstance.Result.ALIVE -> {}
				WallInstance.Result.FAKE_DESPAWN -> iterator.remove()
				WallInstance.Result.FINISHED -> {
					wall.groupId?.let { survivedWalls = it }
					if (lastReal === wall) lastReal = null
					iterator.remove()
				}
			}
		}
		if (!stopSpawning) {
			tryFollowup()
			if (shouldSpawnNextWave()) {
				spawnWave()
			}
		}
		if (stopSpawning && walls.isEmpty()) {
			broadcast("Time up. Walls dodged: $survivedWalls")
			stop(announce = false)
		}
	}

	private fun tickSecond() {
		if (!running || paused) return
		elapsedSeconds++
		if (config.timedMode && elapsedSeconds >= config.timedSeconds) {
			stopSpawning = true
		}
		val newSpeed = config.speedAt(elapsedSeconds)
		if (newSpeed != currentStepTicks) {
			currentStepTicks = newSpeed
			broadcast("Walls now spawn at speed $currentStepTicks")
		}
		val newDiff = config.difficultyAt(elapsedSeconds)
		if (newDiff != currentDifficulty) {
			currentDifficulty = newDiff
			broadcast("Wall difficulty: ${currentDifficulty.id}")
		}
		val newShrink = config.shrinkStateAt(elapsedSeconds)
		if (newShrink > shrinkState) {
			shrinkState = newShrink
			if (spawner.placePlatform(shrinkState)) {
				broadcast("Platform shrink $shrinkState")
			} else {
				broadcast("Platform shrink $shrinkState skipped (no ${config.mapId}_$shrinkState.nbt)")
			}
		}
	}

	private fun shouldSpawnNextWave(): Boolean = walls.isEmpty()

	private fun pickWallId(): String? =
		WallPicker.pick(plugin.structures, config.mapId, currentDifficulty, config.difficultyWeights)

	private fun spawnWave() {
		val wallId = pickWallId()
		if (wallId == null) {
			broadcast("No wall structures for map '${config.mapId}'.")
			stopSpawning = true
			return
		}
		val realDir = WallDirection.random()
		waveIndex++
		val real = spawner.spawn(realDir, wallId, false, waveIndex, currentStepTicks, 0)
		if (real == null) {
			broadcast("Failed to spawn wall '$wallId' (need sticky pistons in the 14x5x2 structure).")
			waveIndex--
			return
		}
		walls.add(real)
		lastReal = real
		followupChecked = false

		if (Random.nextDouble() < config.chanceSpawnFakes) {
			val extra = if (Random.nextDouble() < config.chanceFourDirections) 3 else 2
			WallDirection.entries.filter { it != realDir }.shuffled().take(extra).forEach { dir ->
				val fakeId = pickWallId() ?: return@forEach
				spawner.spawn(dir, fakeId, true, null, currentStepTicks, 0)?.let { walls.add(it) }
			}
		}
	}

	private fun tryFollowup() {
		if (followupChecked) return
		val real = lastReal ?: return
		if (real.stepsWalked < config.spawnDistance) return
		followupChecked = true
		if (Random.nextDouble() >= config.chanceFollowupReal) return
		val followId = pickWallId() ?: return
		val follow = spawner.spawn(real.direction, followId, false, waveIndex + 1, currentStepTicks, 0)
		if (follow == null) return
		waveIndex++
		walls.add(follow)
		lastReal = follow
		followupChecked = false
	}

	private fun broadcast(message: String) {
		Bukkit.getOnlinePlayers().forEach { it.sendMessage("[HITW] $message") }
		plugin.logger.info(message)
	}

	fun floorBounds(): FloorBounds {
		val size = config.floorSize(shrinkState)
		val inset = (12 - size) / 2
		return FloorBounds(
			minX = config.originX + inset,
			maxX = config.originX + 11 - inset,
			minZ = config.originZ + inset,
			maxZ = config.originZ + 11 - inset,
			y = config.originY
		)
	}

	data class FloorBounds(val minX: Int, val maxX: Int, val minZ: Int, val maxZ: Int, val y: Int)
}
