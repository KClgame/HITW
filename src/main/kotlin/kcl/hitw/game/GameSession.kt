package kcl.hitw.game

import kcl.hitw.HITWplugin
import kcl.hitw.config.HitwConfig
import kcl.hitw.game.classic.ClassicDirector
import kcl.hitw.trap.TrapController
import kcl.hitw.wall.WallDifficulty
import kcl.hitw.wall.WallSpawner
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.Bukkit
import org.bukkit.attribute.Attribute
import org.bukkit.Color
import org.bukkit.FireworkEffect
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.World
import org.bukkit.entity.Firework
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.util.Vector
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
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
	var opening: Boolean = false
		private set
	var standby: Boolean = false
		private set

	val traps = TrapController(plugin, config, this)

	fun inMatchRules(): Boolean = running || standby

	var survivedWalls: Int = 0
		private set
	var shrinkState: Int = 0
		private set
	var currentStepTicks: Int = 10
		private set
	var currentDifficulty: WallDifficulty = WallDifficulty.EASY
		private set

	val waveIndex: Int get() = director.waveIndex

	private var elapsedSeconds: Int = 0
	private var startPlayerCount: Int = 0
	private var nextDeathSeat: Int = 0
	private var survivedTraps: Int = 0
	private var stopSpawning: Boolean = false
	private val alive = HashSet<UUID>()

	private val director = ClassicDirector(
		config = config,
		library = plugin.structures,
		spawner = spawner,
		difficulty = { currentDifficulty },
		speed = { currentStepTicks },
		elapsed = { elapsedSeconds },
		timedSeconds = { config.timedSeconds },
		onRealFinished = { survivedWalls++ },
		log = { broadcast(it) }
	)
	private var tickTask: BukkitTask? = null
	private var secondTask: BukkitTask? = null
	private var shrinkAnimTask: BukkitTask? = null
	private var shrinkBusy: Boolean = false
	private var queuedShrink: Int = 0
	private var intro: Opening? = null
	private val recapTasks = ArrayList<BukkitTask>()
	private val recapDelayTicks = 5L * 20L
	private val sounds = MatchSounds(plugin)
	private val pendingDeathSeat = HashMap<UUID, Location>()
	private val pendingElimPlace = HashMap<UUID, Int>()
	/** Platform block each player was given. Kept until the next round places everyone again. */
	private val platformSeats = HashMap<UUID, Location>()
	private val pendingRescue = HashMap<UUID, Location>()
	private val rescueQueued = HashSet<UUID>()
	private var clock: BossBar? = null
	private val finishPlaces = HashMap<UUID, Int>()
	private val coinScores = HashMap<UUID, Int>()
	private var trapFrequencySeconds: Int = 20
	private var shownAlive: Int = 0
	private val sidebar = MatchSidebar(plugin, ::sidebarState)
	private val savedGameModes = HashMap<UUID, GameMode>()
	private val savedSafeFall = HashMap<UUID, Double>()
	private var hudTask: BukkitTask? = null

	fun start(timed: Boolean): Boolean {
		stop(announce = false)
		pendingDeathSeat.clear()
		pendingElimPlace.clear()
		pendingRescue.clear()
		finishPlaces.clear()
		coinScores.clear()
		trapFrequencySeconds = 20
		sounds.cancel()
		cancelRecaps()
		try {
			running = true
			paused = false
			opening = true
			survivedWalls = 0
			shrinkState = 0
			currentStepTicks = config.speedStart
			currentDifficulty = config.difficultyStart
			elapsedSeconds = 0
			stopSpawning = false
			cancelShrinkAnim()
			alive.clear()
			Bukkit.getOnlinePlayers().forEach { alive.add(it.uniqueId) }
			startPlayerCount = alive.size
			shownAlive = startPlayerCount
			nextDeathSeat = 0
			survivedTraps = 0
			director.reset()
			config.timedMode = timed
			if (!spawner.placeTransition(0)) {
				spawner.placePlatform(0)
			}
			teleportAllOntoPlatform()
			applyMatchMode()
			beginIntro { beginPlay() }
			if (timed) showClock(config.timedSeconds)
			sidebar.show()
			return true
		} catch (thrown: Throwable) {
			plugin.logger.severe("HITW start failed: ${thrown.message}")
			thrown.printStackTrace()
			stop(announce = false)
			return false
		}
	}

	/** Titles, sounds, 0_t barriers, Game Started. Does not start walls unless a match is already running. */
	fun playIntroTest() {
		if (running && !opening) {
			beginIntro { broadcast(RoundEnd.gameStartedLine()) }
			return
		}
		if (!spawner.placeTransition(0)) {
			spawner.placePlatform(0)
		}
		teleportAllOntoPlatform()
		beginIntro {
			spawner.clearOpeningCage()
			spawner.placePlatform(0)
			broadcast(RoundEnd.gameStartedLine())
		}
	}

	private fun beginIntro(onGo: () -> Unit) {
		intro?.cancel()
		intro = Opening(plugin, onGo, onTitle = { giveJumpBoost() }).also { it.start() }
	}

	private fun beginPlay() {
		opening = false
		spawner.clearOpeningCage()
		spawner.placePlatform(0)
		traps.beginMatch()
		director.spawnOpening()
		tickTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable { tickWalls() }, 1L, 1L)
		secondTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable { tickSecond() }, 20L, 20L)
		broadcast(RoundEnd.gameStartedLine())
	}

	fun alivePlayers(): List<Player> =
		alive.mapNotNull { Bukkit.getPlayer(it) }.filter { it.isOnline && !it.isDead && it.gameMode != GameMode.SPECTATOR }

	fun startedPlayerCount(): Int = startPlayerCount

	fun noteTrapActivated() {
		survivedTraps++
	}

	fun trapStandSpots(): List<Location> {
		val world = config.world() ?: return emptyList()
		return openSpots(world)
	}

	fun refreshMatchJump() {
		if (!inMatchRules()) return
		val jump = PotionEffect(
			PotionEffectType.JUMP_BOOST,
			PotionEffect.INFINITE_DURATION,
			1,
			true,
			false,
			false,
		)
		alivePlayers().forEach { player -> player.addPotionEffect(jump) }
	}

	fun enterStandby(): String {
		stop(announce = false)
		standby = true
		elapsedSeconds = 0
		survivedWalls = 0
		survivedTraps = 0
		shrinkState = 0
		trapFrequencySeconds = 20
		currentStepTicks = config.speedStart
		currentDifficulty = config.difficultyStart
		stopSpawning = false
		alive.clear()
		Bukkit.getOnlinePlayers().forEach { alive.add(it.uniqueId) }
		startPlayerCount = alive.size
		shownAlive = startPlayerCount
		nextDeathSeat = 0
		if (!spawner.placeTransition(0)) {
			spawner.placePlatform(0)
		}
		teleportAllOntoPlatform()
		applyMatchMode()
		giveJumpBoost()
		traps.arm()
		return "Standby. Adventure, jump II, on the platform. /hitw trap continue starts the match."
	}

	fun continueMatch(): String {
		if (!standby) return "Not in standby. /hitw trap standby"
		standby = false
		running = true
		paused = false
		opening = false
		elapsedSeconds = 0
		trapFrequencySeconds = 20
		currentStepTicks = config.speedStart
		currentDifficulty = config.difficultyStart
		director.reset()
		spawner.clearOpeningCage()
		spawner.placePlatform(0)
		traps.beginMatch()
		director.spawnOpening()
		tickTask?.cancel()
		secondTask?.cancel()
		tickTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable { tickWalls() }, 1L, 1L)
		secondTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable { tickSecond() }, 20L, 20L)
		if (config.timedMode) showClock(config.timedSeconds)
		sidebar.show()
		broadcast(RoundEnd.gameStartedLine())
		return "Match continued."
	}

	private fun teleportAllOntoPlatform() {
		val world = config.world() ?: return
		val players = Bukkit.getOnlinePlayers().toList()
		platformSeats.clear()
		val spots = spreadSpots(world, players.size)
		players.forEachIndexed { index, player ->
			val dest = spots.getOrElse(index) { platformCenter(world) }
			val seat = config.facingCenter(dest)
			platformSeats[player.uniqueId] = seat
			player.fallDistance = 0f
			player.teleport(seat)
		}
	}

	/**
	 * Before walls start, a player who drops through the death line goes back to the
	 * platform block assigned to them. The first time they need one, it is a floor block
	 * kept away from everyone else's.
	 */
	fun rescueToSeat(player: Player) {
		val id = player.uniqueId
		seatFor(player)
		player.fallDistance = 0f
		if (!rescueQueued.add(id)) return
		plugin.server.scheduler.runTask(plugin, Runnable {
			rescueQueued.remove(id)
			val online = Bukkit.getPlayer(id) ?: return@Runnable
			val seat = platformSeats[id] ?: return@Runnable
			online.fallDistance = 0f
			online.velocity = Vector(0.0, 0.0, 0.0)
			if (online.isDead) {
				pendingRescue[id] = seat
				return@Runnable
			}
			online.teleport(seat)
		})
	}

	/** Idle world: same death line as a match, only near the platform. */
	fun inPreStartPit(loc: Location): Boolean {
		val world = config.world() ?: return false
		if (loc.world != world) return false
		if (loc.y >= config.originY - config.deathFallBlocks) return false
		val margin = 32
		val x = loc.blockX
		val z = loc.blockZ
		return x in (config.originX - margin)..(config.originX + 11 + margin) &&
			z in (config.originZ - margin)..(config.originZ + 11 + margin)
	}

	private fun seatFor(player: Player): Location {
		platformSeats[player.uniqueId]?.let { return it }
		val world = config.world() ?: player.world
		val seat = config.facingCenter(pickSpreadSeat(world, platformSeats.values))
		platformSeats[player.uniqueId] = seat
		return seat
	}

	/** Stand on a non-barrier platform block, at that block's center. Full 12×12, not the shrunk floor. */
	private fun openSpots(world: World): MutableList<Location> {
		val spots = ArrayList<Location>()
		val floorY = config.originY
		for (x in config.originX..(config.originX + 11)) {
			for (z in config.originZ..(config.originZ + 11)) {
				val floor = world.getBlockAt(x, floorY, z)
				val head = world.getBlockAt(x, floorY + 1, z)
				if (floor.type == Material.AIR || floor.type == Material.BARRIER) continue
				if (head.type == Material.BARRIER) continue
				spots.add(Location(world, x + 0.5, floorY + 1.0, z + 0.5))
			}
		}
		return spots
	}

	private fun platformCenter(world: World): Location =
		Location(world, config.originX + 5.5, config.originY + 1.0, config.originZ + 5.5)

	/** Farthest-point picks so the group does not clump on one corner. */
	private fun spreadSpots(world: World, count: Int): List<Location> {
		val remaining = openSpots(world)
		if (remaining.isEmpty() || count <= 0) return emptyList()
		val picked = ArrayList<Location>()
		picked.add(remaining.removeAt(Random.nextInt(remaining.size)))
		while (picked.size < count && remaining.isNotEmpty()) {
			var best = 0
			var bestDist = -1.0
			for (index in remaining.indices) {
				val nearest = nearestSeatDistance(remaining[index], picked)
				if (nearest > bestDist) {
					bestDist = nearest
					best = index
				}
			}
			picked.add(remaining.removeAt(best))
		}
		return picked
	}

	private fun pickSpreadSeat(world: World, taken: Collection<Location>): Location {
		val spots = openSpots(world)
		if (spots.isEmpty()) return platformCenter(world)
		if (taken.isEmpty()) return spots[Random.nextInt(spots.size)]
		var best = spots[0]
		var bestDist = -1.0
		for (spot in spots) {
			val nearest = nearestSeatDistance(spot, taken)
			if (nearest > bestDist) {
				bestDist = nearest
				best = spot
			}
		}
		return best
	}

	private fun nearestSeatDistance(spot: Location, taken: Collection<Location>): Double {
		var nearest = Double.MAX_VALUE
		for (seat in taken) {
			val dx = spot.x - seat.x
			val dz = spot.z - seat.z
			val distance = dx * dx + dz * dz
			if (distance < nearest) nearest = distance
		}
		return nearest
	}

	fun pause() {
		if (paused || !inMatchRules()) return
		paused = true
		broadcast("HITW paused.")
	}

	fun resume() {
		if (!paused || !inMatchRules()) return
		paused = false
		broadcast("HITW resumed.")
	}

	fun stop(announce: Boolean = true) {
		val ended = running
		tickTask?.cancel()
		secondTask?.cancel()
		tickTask = null
		secondTask = null
		cancelShrinkAnim()
		intro?.cancel()
		intro = null
		if (announce && ended) {
			sounds.gameEnded()
		} else {
			sounds.stopOvertime()
		}
		opening = false
		standby = false
		traps.shutdown()
		director.clear()
		spawner.clearArena()
		running = false
		paused = false
		alive.clear()
		hideClock()
		sidebar.hide()
		clearMatchEffects()
		restoreMatchMode()
		if (announce) {
			broadcast("HITW ended. Walls dodged: $survivedWalls")
		}
	}

	fun eliminate(player: Player, fromQuit: Boolean = false) {
		if (!running || opening) return
		if (!alive.remove(player.uniqueId)) return
		val place = alive.size + 1
		val outlived = (startPlayerCount - alive.size - 1).coerceAtLeast(0)
		val id = player.uniqueId
		val name = player.name
		val seconds = elapsedSeconds
		val dodged = survivedWalls
		val traps = survivedTraps
		if (!fromQuit) {
			pendingElimPlace[id] = place
			finishPlaces[id] = place
		}
		shownAlive = alive.size
		announceDeath(id, name)
		sidebar.refresh()
		scheduleRecap {
			val target = Bukkit.getPlayer(id) ?: return@scheduleRecap
			RoundEnd.eliminatedCard(name, place, seconds, dodged, traps, outlived)
				.forEach { target.sendMessage(it) }
		}
		clearMatchEffects(player)
		val seat = takeDeathSeat(player)
		pendingDeathSeat[id] = seat
		if (!fromQuit) {
			playEliminationBurst(player, seat)
		}
		if (!config.timedMode || alive.isEmpty()) {
			if (config.timedMode) {
				finishRound(timeExpired = false)
			} else {
				sounds.gameEnded()
				broadcastGameOver(emptyList())
				showGameOverTitles()
				stop(announce = false)
			}
		}
	}

	fun handleRespawn(event: PlayerRespawnEvent) {
		val rescue = pendingRescue.remove(event.player.uniqueId)
		if (rescue != null) {
			event.respawnLocation = rescue
			plugin.server.scheduler.runTask(plugin, Runnable {
				if (!event.player.isOnline) return@Runnable
				event.player.fallDistance = 0f
				event.player.teleport(rescue)
			})
			return
		}
		val seat = pendingDeathSeat.remove(event.player.uniqueId) ?: return
		event.respawnLocation = seat
		plugin.server.scheduler.runTask(plugin, Runnable {
			if (!event.player.isOnline) return@Runnable
			event.player.teleport(seat)
			showEliminatedTitle(event.player)
		})
	}

	/** Others see the score chip and gain the points. The dead player sees neither. */
	private fun announceDeath(victim: UUID, name: String) {
		val rank = plugin.hitwConfig.playerRank(victim)
		val plus = plugin.hitwConfig.playerPlus(victim)
		val self = RoundEnd.deathLine(name, rank, plus, showScore = false)
		val scored = RoundEnd.deathLine(name, rank, plus, showScore = true)
		for (viewer in Bukkit.getOnlinePlayers()) {
			if (viewer.uniqueId == victim) {
				viewer.sendMessage(self)
				continue
			}
			coinScores[viewer.uniqueId] = (coinScores[viewer.uniqueId] ?: 0) + RoundEnd.DEATH_SCORE
			viewer.sendMessage(scored)
		}
	}

	private fun showEliminatedTitle(player: Player) {
		val place = pendingElimPlace.remove(player.uniqueId) ?: return
		val kind = if (running) RoundEnd.EndTitle.ELIMINATED else RoundEnd.EndTitle.GAME_OVER
		player.showTitle(RoundEnd.resultTitle(kind, place))
		sounds.smallSuccess(player)
	}

	/** Players already back from the death screen. Anyone still on that screen gets the title on respawn. */
	private fun showGameOverTitles() {
		for (player in Bukkit.getOnlinePlayers()) {
			val id = player.uniqueId
			if (id in pendingElimPlace) continue
			val place = finishPlaces[id] ?: continue
			player.showTitle(RoundEnd.resultTitle(RoundEnd.EndTitle.GAME_OVER, place))
		}
	}

	private fun playEliminationBurst(player: Player, seat: Location) {
		spawnElimFirework(player.location.clone())
		sounds.objectiveEliminated(player)
		if (player.gameMode == GameMode.SPECTATOR) {
			pendingDeathSeat.remove(player.uniqueId)
			player.teleport(seat)
			showEliminatedTitle(player)
			return
		}
		if (player.gameMode == GameMode.CREATIVE) {
			player.gameMode = GameMode.ADVENTURE
		}
		if (!player.isDead && player.health > 0.0) {
			player.health = 0.0
		}
	}

	private fun spawnElimFirework(at: Location) {
		val world = at.world ?: return
		world.spawn(at, Firework::class.java) { fw ->
			fw.isSilent = true
			fw.ticksToDetonate = 0
			val meta = fw.fireworkMeta
			meta.power = 0
			meta.addEffect(
				FireworkEffect.builder()
					.with(FireworkEffect.Type.BALL)
					.withColor(Color.LIME, Color.fromRGB(0x55FFFF), Color.WHITE)
					.withFade(Color.WHITE)
					.flicker(true)
					.build()
			)
			fw.fireworkMeta = meta
		}.detonate()
		world.playSound(at, "minecraft:entity.firework_rocket.blast", SoundCategory.AMBIENT, 20.0f, 0.98f)
	}

	private fun respawnSeat(player: Player): Location {
		val world = config.world() ?: player.world
		return config.facingCenter(pickSpreadSeat(world, emptyList()))
	}

	/** Next post-death seat in add order. Falls back to a platform block. */
	private fun takeDeathSeat(player: Player): Location {
		val world = config.world() ?: player.world
		val seats = config.deathSpawnsFor()
		if (seats.isEmpty()) {
			return respawnSeat(player)
		}
		val index = nextDeathSeat
		nextDeathSeat++
		return config.facingCenter(
			seats[index % seats.size].toLocation(world, config.originX, config.originY, config.originZ)
		)
	}

	/** Drop a hardcore flag this plugin used to write. Difficulty stays as the world already is. */
	fun releaseWorldHardcore() {
		val world = config.world() ?: return
		if (world.isHardcore) world.isHardcore = false
	}

	private fun applyMatchMode() {
		Bukkit.getOnlinePlayers().forEach { player ->
			savedGameModes.putIfAbsent(player.uniqueId, player.gameMode)
			player.health = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
			holdPlayerHud(player)
		}
		hudTask?.cancel()
		hudTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable { holdMatchHud() }, 20L, 20L)
	}

	private fun holdMatchHud() {
		if (!inMatchRules()) return
		Bukkit.getOnlinePlayers().forEach { player ->
			if (player.isDead || player.gameMode == GameMode.SPECTATOR) return@forEach
			holdPlayerHud(player)
		}
	}

	private fun holdPlayerHud(player: Player) {
		if (player.gameMode != GameMode.ADVENTURE) {
			player.gameMode = GameMode.ADVENTURE
		}
		if (player.foodLevel != 20) player.foodLevel = 20
		if (player.saturation < 20f) player.saturation = 20f
		player.exhaustion = 0f
		if (!player.hasPotionEffect(PotionEffectType.HUNGER)) {
			player.addPotionEffect(hungerEffect())
		}
		val fall = player.getAttribute(Attribute.SAFE_FALL_DISTANCE) ?: return
		savedSafeFall.putIfAbsent(player.uniqueId, fall.baseValue)
		if (fall.baseValue < SAFE_FALL_BLOCKS) fall.baseValue = SAFE_FALL_BLOCKS
	}

	fun releaseSafeFall(player: Player) {
		val saved = savedSafeFall.remove(player.uniqueId) ?: return
		player.getAttribute(Attribute.SAFE_FALL_DISTANCE)?.baseValue = saved
	}

	private fun restoreMatchMode() {
		hudTask?.cancel()
		hudTask = null
		Bukkit.getOnlinePlayers().forEach { releaseSafeFall(it) }
		savedGameModes.forEach { (id, mode) ->
			Bukkit.getPlayer(id)?.gameMode = mode
		}
		savedGameModes.clear()
	}

	private fun hungerEffect() = PotionEffect(
		PotionEffectType.HUNGER,
		PotionEffect.INFINITE_DURATION,
		0,
		true,
		false,
		false
	)

	private fun giveJumpBoost() {
		if (!inMatchRules()) return
		val jump = PotionEffect(
			PotionEffectType.JUMP_BOOST,
			PotionEffect.INFINITE_DURATION,
			1,
			true,
			false,
			false
		)
		val hunger = hungerEffect()
		Bukkit.getOnlinePlayers().forEach { player ->
			player.addPotionEffect(jump)
			player.addPotionEffect(hunger)
		}
	}

	private fun clearMatchEffects(player: Player? = null) {
		if (player != null) {
			player.removePotionEffect(PotionEffectType.JUMP_BOOST)
			player.removePotionEffect(PotionEffectType.HUNGER)
			return
		}
		Bukkit.getOnlinePlayers().forEach {
			it.removePotionEffect(PotionEffectType.JUMP_BOOST)
			it.removePotionEffect(PotionEffectType.HUNGER)
		}
	}

	fun clearField() {
		director.clear()
		spawner.clearArena()
	}

	fun placePreviewPlatform(): Boolean = spawner.placePlatform(0)

	/** Each call shortens the sidebar trap interval by 5 seconds, floored at 5. */
	fun increaseTrapFrequency() {
		trapFrequencySeconds = (trapFrequencySeconds - 5).coerceAtLeast(5)
		sidebar.refresh()
	}

	internal fun sidebarState(): SidebarState = SidebarState(
		mapId = config.mapId.uppercase(),
		alive = shownAlive,
		cap = startPlayerCount,
		trapSeconds = trapFrequencySeconds,
		difficulty = currentDifficulty.id,
		speed = speedPercent(),
		places = HashMap(finishPlaces),
		scores = HashMap(coinScores),
	)

	private fun speedPercent(): String {
		val steps = ArrayList<Int>(1 + config.speedValues.size)
		steps.add(config.speedStart)
		steps.addAll(config.speedValues)
		val index = steps.indexOf(currentStepTicks).let { if (it < 0) 0 else it }
		return SPEED_PERCENTS[index.coerceIn(0, SPEED_PERCENTS.lastIndex)]
	}

	fun statusLine(): String =
		"running=$running paused=$paused map=${config.mapId} profile=${config.profileId} diff=${currentDifficulty.id} wave=$waveIndex dodged=$survivedWalls walls=${director.wallCount} speed=$currentStepTicks shrink=$shrinkState fall=${config.deathFallBlocks} t=${elapsedSeconds}s"

	private fun tickWalls() {
		if (!running || paused || opening) return
		director.tick(stopSpawning)
	}

	private fun tickSecond() {
		if (!running || paused || opening) return
		elapsedSeconds++
		if (elapsedSeconds > 0 && elapsedSeconds % 60 == 0) {
			Bukkit.getOnlinePlayers().forEach { player ->
				player.playSound(player.location, "mcc:games.global.timer.tick.normal", org.bukkit.SoundCategory.PLAYERS, 1.0f, 1.0f)
			}
		}
		if (config.timedMode && elapsedSeconds >= config.timedSeconds) {
			finishRound(timeExpired = true)
			return
		}
		if (config.timedMode) {
			showClock(config.timedSeconds - elapsedSeconds)
			sounds.onTimedSecond(elapsedSeconds, config.timedSeconds)
		}
		traps.onSecond(elapsedSeconds)
		val newSpeed = config.speedAt(elapsedSeconds)
		if (newSpeed != currentStepTicks) {
			currentStepTicks = newSpeed
			broadcast(Warnings.speedIncreased())
			sounds.speedIncrease()
		}
		val newDiff = config.difficultyAt(elapsedSeconds)
		if (newDiff != currentDifficulty) {
			currentDifficulty = newDiff
			broadcast(Warnings.difficultyIncreased())
			sounds.difficultyIncrease()
		}
		sidebar.refresh()
		val newShrink = config.shrinkStateAt(elapsedSeconds)
		if (newShrink > shrinkState) {
			beginShrink(newShrink)
		}
	}

	/** Play 0→1 shrink flash without waiting for the 70s clock. */
	fun playShrinkFlash(to: Int = 1) {
		beginShrink(to.coerceIn(1, 2), fromOverride = if (running) null else (to - 1).coerceAtLeast(0))
	}

	private fun beginShrink(to: Int, fromOverride: Int? = null) {
		if (to !in 1..2) return
		if (shrinkBusy) {
			queuedShrink = maxOf(queuedShrink, to)
			return
		}
		val from = fromOverride ?: shrinkState
		if (!spawner.hasTransition(to)) {
			broadcast(Warnings.platformShrinking())
			sounds.shrinkWarn()
			finishShrink(to)
			return
		}
		shrinkBusy = true
		val frames = listOf(
			ShrinkFrame.Flash(to),
			ShrinkFrame.Settled(from),
			ShrinkFrame.Flash(to),
			ShrinkFrame.Settled(from),
			ShrinkFrame.Flash(to),
			ShrinkFrame.Settled(from),
			ShrinkFrame.Settled(to),
		)
		broadcast(Warnings.platformShrinking())
		sounds.shrinkWarn()
		runShrinkFrame(frames, 0, to)
	}

	private fun runShrinkFrame(frames: List<ShrinkFrame>, index: Int, to: Int) {
		if (index >= frames.size) {
			finishShrink(to)
			return
		}
		if (paused) {
			shrinkAnimTask = plugin.server.scheduler.runTaskLater(plugin, Runnable {
				runShrinkFrame(frames, index, to)
			}, 1L)
			return
		}
		when (val frame = frames[index]) {
			is ShrinkFrame.Flash -> {
				if (!spawner.placeTransition(frame.dest)) {
					plugin.logger.warning("Missing ${config.mapId}_${frame.dest}_t.nbt")
				}
			}
			is ShrinkFrame.Settled -> {
				if (!spawner.placePlatform(frame.state)) {
					plugin.logger.warning("Missing ${config.mapId}_${frame.state}.nbt")
				}
			}
		}
		if (index == frames.lastIndex) {
			finishShrink(to)
			return
		}
		shrinkAnimTask = plugin.server.scheduler.runTaskLater(plugin, Runnable {
			runShrinkFrame(frames, index + 1, to)
		}, 10L)
	}

	private fun finishShrink(to: Int) {
		shrinkBusy = false
		shrinkAnimTask = null
		if (to > shrinkState) {
			shrinkState = to
			if (!spawner.placePlatform(to)) {
				broadcast("Platform shrink $to skipped (no ${config.mapId}_$to.nbt)")
			}
		}
		val queued = queuedShrink
		queuedShrink = 0
		if (queued > shrinkState) {
			beginShrink(queued)
		}
	}

	private fun cancelShrinkAnim() {
		shrinkAnimTask?.cancel()
		shrinkAnimTask = null
		shrinkBusy = false
		queuedShrink = 0
	}

	private companion object {
		val SPEED_PERCENTS = arrayOf("50%", "91%", "133%", "175%", "216%", "258%", "300%")
		const val SAFE_FALL_BLOCKS = 1024.0
	}

	private sealed class ShrinkFrame {
		data class Flash(val dest: Int) : ShrinkFrame()
		data class Settled(val state: Int) : ShrinkFrame()
	}

	private fun finishRound(timeExpired: Boolean) {
		val winners = alive.mapNotNull { Bukkit.getPlayer(it) }.filter { it.isOnline }
		tickTask?.cancel()
		secondTask?.cancel()
		tickTask = null
		secondTask = null
		cancelShrinkAnim()
		intro?.cancel()
		intro = null
		opening = false
		standby = false
		traps.shutdown()
		director.clear()
		spawner.clearArena()
		running = false
		paused = false
		stopSpawning = true
		hideClock()
		sounds.gameEnded(if (timeExpired) winners else emptyList())
		if (timeExpired && winners.isNotEmpty()) {
			winners.forEach { it.showTitle(RoundEnd.resultTitle(RoundEnd.EndTitle.VICTORY, 1)) }
			broadcastScoring(winners)
		}
		broadcastGameOver(winners)
		showGameOverTitles()
		if (timeExpired && winners.isNotEmpty()) {
			val winnerIds = winners.map { it.uniqueId }
			val seconds = elapsedSeconds
			val dodged = survivedWalls
			val traps = survivedTraps
			val started = startPlayerCount
			scheduleRecap {
				val live = winnerIds.mapNotNull { Bukkit.getPlayer(it) }.filter { it.isOnline }
				broadcastVictory(live, seconds, dodged, traps, started)
			}
		}
		if (timeExpired) {
			winners.forEach { coinScores[it.uniqueId] = 70 }
			shownAlive = winners.size
		} else {
			shownAlive = 0
		}
		sidebar.refresh()
		plugin.logger.info("Round over. Winners: ${winners.joinToString { it.name }}")
		alive.clear()
		clearMatchEffects()
		restoreMatchMode()
	}

	private fun scheduleRecap(action: () -> Unit) {
		recapTasks += plugin.server.scheduler.runTaskLater(plugin, Runnable(action), recapDelayTicks)
	}

	private fun cancelRecaps() {
		recapTasks.forEach { it.cancel() }
		recapTasks.clear()
	}

	/** Personal win/tie recap (5s after the clock). Not the Game Over lines. */
	fun broadcastVictory(
		survivors: List<Player>,
		finishedSeconds: Int,
		dodged: Int,
		traps: Int,
		started: Int
	) {
		val names = survivors.filter { it.isOnline }
		val outlived = (started - names.size).coerceAtLeast(0)
		names.forEach { player ->
			RoundEnd.tiedCard(player.name, finishedSeconds, dodged, traps, outlived)
				.forEach { line -> player.sendMessage(line) }
		}
	}

	fun playTiedTest(player: Player) {
		val seconds = if (running) elapsedSeconds else 11
		val live = if (running) alive.size else 1
		val started = if (running) startPlayerCount else 3
		val outlived = (started - live).coerceAtLeast(0)
		player.showTitle(RoundEnd.resultTitle(RoundEnd.EndTitle.VICTORY, 1))
		sounds.playWin(listOf(player))
		RoundEnd.tiedCard(player.name, seconds, survivedWalls, survivedTraps, outlived)
			.forEach { player.sendMessage(it) }
	}

	fun playWarnTest() {
		broadcast(Warnings.speedIncreased())
		sounds.speedIncrease()
		broadcast(Warnings.difficultyIncreased())
		sounds.difficultyIncrease()
		broadcast(Warnings.platformShrinking())
		sounds.shrinkWarn()
	}

	fun playEliminatedTest(player: Player) {
		val seconds = if (running) elapsedSeconds else 11
		val outlived = if (running) (startPlayerCount - alive.size - 1).coerceAtLeast(0) else 0
		player.showTitle(RoundEnd.resultTitle(RoundEnd.EndTitle.ELIMINATED, 2))
		RoundEnd.eliminatedCard(
			player.name,
			place = 2,
			finishedSeconds = seconds,
			dodged = survivedWalls,
			traps = survivedTraps,
			outlived = outlived
		).forEach { player.sendMessage(it) }
	}

	/** Scoring line for survivors: You survived the round [+70]. */
	fun broadcastScoring(winners: List<Player>) {
		winners.filter { it.isOnline }.forEach { it.sendMessage(RoundEnd.survivedLine()) }
	}

	/** Match-over chat only: Game Winner(s) + Game Over. */
	fun broadcastGameOver(winners: List<Player>) {
		sounds.roundEnd()
		val names = winners.filter { it.isOnline }
		Bukkit.getOnlinePlayers().forEach { player ->
			player.sendMessage(RoundEnd.winnersLine(names))
			player.sendMessage(RoundEnd.gameOverLine())
		}
	}

	private fun showClock(remainingSeconds: Int) {
		val title = MatchClock.title(remainingSeconds)
		val bar = clock ?: BossBar.bossBar(
			title,
			0f,
			BossBar.Color.WHITE,
			BossBar.Overlay.PROGRESS
		).also { clock = it }
		bar.name(title)
		Bukkit.getOnlinePlayers().forEach { it.showBossBar(bar) }
	}

	private fun hideClock() {
		val bar = clock ?: return
		Bukkit.getOnlinePlayers().forEach { it.hideBossBar(bar) }
		clock = null
	}

	fun broadcast(message: net.kyori.adventure.text.Component) {
		Bukkit.getOnlinePlayers().forEach { it.sendMessage(message) }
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
