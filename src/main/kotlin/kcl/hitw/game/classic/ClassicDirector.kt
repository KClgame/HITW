package kcl.hitw.game.classic

import kcl.hitw.arena.WallDirection
import kcl.hitw.config.HitwConfig
import kcl.hitw.wall.StructureLibrary
import kcl.hitw.wall.WallDifficulty
import kcl.hitw.wall.WallInstance
import kcl.hitw.wall.WallPicker
import kcl.hitw.wall.WallSpawner
import kotlin.random.Random

class ClassicDirector(
	private val config: HitwConfig,
	private val library: StructureLibrary,
	private val spawner: WallSpawner,
	private val difficulty: () -> WallDifficulty,
	private val speed: () -> Int,
	private val elapsed: () -> Int,
	private val timedSeconds: () -> Int,
	private val onRealFinished: () -> Unit,
	private val log: (String) -> Unit
) {
	private val random = Random.Default
	private val tracked = ArrayList<Tracked>()
	private val pending = ArrayList<Pending>()
	private var nextWaveId = 1
	private var nextLineId = 1
	private var currentLineId = 0
	private var reservedTrueFake: Tracked? = null
	private val handoffDone = HashSet<Int>()
	private var stopSpawning: Boolean = false
	private var promoteQueued: Boolean = false
	private var fallbackQueued: Boolean = false
	private var closedDir: WallDirection? = null
	private var closedAfterReturn: Boolean = false

	val wallCount: Int get() = tracked.size
	val waveIndex: Int get() = (nextWaveId - 1).coerceAtLeast(0)

	fun reset() {
		clear()
		nextWaveId = 1
		nextLineId = 1
		currentLineId = 0
		reservedTrueFake = null
		handoffDone.clear()
		stopSpawning = false
		promoteQueued = false
		fallbackQueued = false
		closedDir = null
		closedAfterReturn = false
	}

	fun haltNewSpawns() {
		stopSpawning = true
	}

	fun clear() {
		tracked.forEach { it.instance.clearVolume() }
		tracked.clear()
		pending.clear()
		reservedTrueFake = null
	}

	fun spawnOpening() {
		spawnFullWave()
	}

	fun tick(stopNew: Boolean) {
		if (stopNew) stopSpawning = true
		val due = ArrayList<Pending>()
		val waiting = pending.iterator()
		while (waiting.hasNext()) {
			val item = waiting.next()
			item.ticks--
			if (item.ticks <= 0) {
				waiting.remove()
				due.add(item)
			}
		}
		due.forEach { it.run() }
		// Follow-ups and the next wave are added to tracked while a wall steps.
		for (wall in tracked.toList()) {
			if (wall.dead) continue
			when (wall.instance.tick()) {
				WallInstance.Result.ALIVE -> {}
				WallInstance.Result.STEPPED -> onStepped(wall)
				WallInstance.Result.DESTROYED -> {
					if (wall.kind == Kind.REAL) {
						noteClosed(wall)
						onRealFinished()
					}
					wall.dead = true
					if (wall === reservedTrueFake) reservedTrueFake = null
				}
			}
		}
		tracked.removeAll { finished ->
			if (finished.dead) {
				if (finished === reservedTrueFake) reservedTrueFake = null
				true
			} else {
				false
			}
		}
		maybePromoteTrueFake()
		maybeFallbackWave()
	}

	fun empty(): Boolean = tracked.isEmpty() && pending.isEmpty()

	private fun onStepped(wall: Tracked) {
		if (wall.kind != Kind.REAL) {
			if (wall.instance.stepsWalked >= wall.stopAt) {
				wall.instance.park()
			}
			return
		}
		if (wall.hasReturned) {
			wall.stepsSinceReturn++
			vanishReturnLinkedFakes(wall)
			if (wall.plan.returnFollowup && !wall.returnFollowupSpawned && wall.stepsSinceReturn >= 1) {
				wall.returnFollowupSpawned = true
				spawnFollowup(wall, wall.instance.direction)
			}
		}
		maybeFollowup(wall)
		maybeVanishFakes(wall)
		maybeReturnWindowFakes(wall)
		if (tryReturn(wall)) {
			return
		}
		if (shouldDespawn(wall)) {
			finishReal(wall)
			return
		}
		maybeOverlap(wall)
	}

	private fun maybeFollowup(wall: Tracked) {
		val at = wall.plan.followupAt ?: return
		if (wall.followupSpawned) return
		if (wall.followupDepth >= ClassicOdds.followupChainCap) return
		if (wall.instance.stepsWalked < at) return
		wall.followupSpawned = true
		spawnFollowup(wall, wall.instance.direction)
	}

	private fun maybeVanishFakes(real: Tracked) {
		if (real.followupDepth != 0 || real.waveFakesCleared) return
		val steps = real.instance.stepsWalked
		if (steps < real.fakeVanishAt && steps < ClassicOdds.fakeVanishLatest) return
		real.waveFakesCleared = true
		val doomed = tracked.filter {
			it.waveId == real.waveId &&
				it.kind == Kind.FAKE &&
				it.vanishAfterReturnSteps == null
		}
		for (fake in doomed) {
			fake.instance.clearVolume()
			fake.dead = true
		}
	}

	private fun vanishReturnLinkedFakes(owner: Tracked) {
		for (fake in tracked) {
			if (fake.dead || fake.kind != Kind.FAKE) continue
			if (fake.returnOwner !== owner) continue
			val at = fake.vanishAfterReturnSteps ?: continue
			if (owner.stepsSinceReturn >= at) {
				fake.instance.clearVolume()
				fake.dead = true
			}
		}
	}

	private fun tryReturn(wall: Tracked): Boolean {
		val offAt = wall.plan.returnAtOff ?: return false
		if (wall.hasReturned) return false
		val off = wall.instance.stepsWalked - 23
		if (off != offAt) return false
		if (sameDirBehind(wall)) {
			finishReal(wall)
			return true
		}
		val written = ClassicOdds.writtenStepsAfterReturn(offAt)
		wall.instance.reverseToOpposite(written)
		wall.hasReturned = true
		wall.stepsSinceReturn = 0
		maybeSpawnReturnFakes(wall)
		return true
	}

	private fun sameDirBehind(wall: Tracked): Boolean {
		val dir = wall.instance.direction
		val steps = wall.instance.stepsWalked
		return tracked.any {
			it !== wall &&
				!it.dead &&
				it.kind == Kind.REAL &&
				it.instance.direction == dir &&
				it.instance.stepsWalked < steps
		}
	}

	private fun shouldDespawn(wall: Tracked): Boolean {
		if (wall.plan.willReturn && !wall.hasReturned) return false
		return wall.instance.stepsWalked >= 26
	}

	private fun finishReal(wall: Tracked) {
		noteClosed(wall)
		wall.instance.clearVolume()
		wall.dead = true
		onRealFinished()
	}

	private fun noteClosed(wall: Tracked) {
		if (wall.kind != Kind.REAL || wall.lineId != currentLineId) return
		closedDir = wall.instance.direction
		closedAfterReturn = wall.hasReturned
	}

	private fun maybeOverlap(wall: Tracked) {
		if (stopSpawning) return
		if (reservedTrueFake != null) return
		if (wall.lineId != currentLineId) return
		if (wall.lineId in handoffDone) return
		if (wall.plan.willReturn && !wall.hasReturned) return
		if (!isLastReal(wall)) return
		val on = wall.instance.stepsWalked - 11
		if (on !in 9..12) return
		if (random.nextDouble() >= ClassicOdds.overlapPerStep(on)) return
		spawnFullWave(
			closingLine = wall.lineId,
			allowRush = on >= 12,
			previousDir = wall.instance.direction,
			repeatDirection = !wall.hasReturned
		)
	}

	private fun maybeReturnWindowFakes(wall: Tracked) {
		if (stopSpawning || wall.preReturnSpawned || wall.hasReturned) return
		if (!wall.plan.willReturn) return
		if (reservedTrueFake != null) return
		val on = wall.instance.stepsWalked - 11
		if (on !in 9..13) return
		if (random.nextDouble() >= ClassicOdds.returnWindowFakes) return
		wall.preReturnSpawned = true
		spawnReturnCompanions(
			owner = wall,
			outbound = wall.instance.direction,
			stopAt = ClassicOdds.stopAt(random),
			vanishAfterReturn = ClassicOdds.returnWindowVanishAfterReturn,
			allowTrueFake = true
		)
	}

	private fun maybeSpawnReturnFakes(wall: Tracked) {
		if (stopSpawning || wall.returnFakesSpawned) return
		if (reservedTrueFake != null) return
		wall.returnFakesSpawned = true
		if (random.nextDouble() >= ClassicOdds.returnFakes) return
		spawnReturnCompanions(
			owner = wall,
			outbound = wall.instance.direction.opposite(),
			stopAt = ClassicOdds.returnFakeStop,
			vanishAfterReturn = ClassicOdds.returnFakeVanishSteps,
			allowTrueFake = true
		)
	}

	/**
	 * Return companions never occupy the followup slot (the direction after reverse).
	 * Outbound/original dir = fake only. Sides = fake or 真假墙.
	 */
	private fun spawnReturnCompanions(
		owner: Tracked,
		outbound: WallDirection,
		stopAt: Int,
		vanishAfterReturn: Int,
		allowTrueFake: Boolean
	) {
		val followupDir = outbound.opposite()
		val occupied = tracked.filter { !it.dead && it !== owner }.map { it.instance.direction }.toSet()
		val pool = (listOf(outbound) + outbound.sides()).filter { it !in occupied && it != followupDir }
		if (pool.isEmpty()) return
		val chosen = pool.shuffled(random).take(ClassicOdds.returnFakeCount(random).coerceAtMost(pool.size))
		val sideSlots = chosen.filter { it != outbound }
		val hunger = ClassicOdds.hunger(elapsed(), timedSeconds())
		val trueFakeDir =
			if (allowTrueFake && reservedTrueFake == null && sideSlots.isNotEmpty() &&
				random.nextDouble() < ClassicOdds.trueFakeChance(hunger)
			) {
				sideSlots[random.nextInt(sideSlots.size)]
			} else {
				null
			}
		for (dir in chosen) {
			val trueFake = dir == trueFakeDir
			val placed = place(
				direction = dir,
				fake = true,
				kind = if (trueFake) Kind.TRUE_FAKE else Kind.FAKE,
				plan = WallPlan(rush = false, followupAt = null, returnAtOff = null, returnFollowup = false),
				waveId = owner.waveId,
				lineId = owner.lineId,
				stopAt = if (trueFake) ClassicOdds.trueFakeStopAt(random) else stopAt,
				fakeVanishAt = owner.fakeVanishAt,
				followupDepth = 0
			) ?: continue
			placed.returnOwner = owner
			placed.vanishAfterReturnSteps = vanishAfterReturn
			if (trueFake) {
				reservedTrueFake = placed
			}
		}
	}

	private fun isLastReal(wall: Tracked): Boolean {
		val others = tracked.filter { it.kind == Kind.REAL && it.lineId == wall.lineId && !it.dead }
		val maxDepth = others.maxOfOrNull { it.followupDepth } ?: return true
		return wall.followupDepth == maxDepth
	}

	private fun maybePromoteTrueFake() {
		val parked = reservedTrueFake ?: return
		if (stopSpawning || promoteQueued) return
		if (tracked.any { it.kind == Kind.REAL && it.lineId == parked.lineId && !it.dead }) return
		promoteQueued = true
		val delay = ClassicOdds.trueFakeResumeDelay(random)
		schedule(delay, speed()) {
			promoteQueued = false
			reservedTrueFake = null
			promote(parked)
		}
	}

	private fun maybeFallbackWave() {
		if (stopSpawning || reservedTrueFake != null || promoteQueued || fallbackQueued) return
		if (currentLineId == 0 || currentLineId in handoffDone) return
		if (tracked.any { it.kind == Kind.REAL && it.lineId == currentLineId && !it.dead }) return
		val line = currentLineId
		val previous = closedDir
		val sameBias = previous != null && !closedAfterReturn
		spawnFullWave(closingLine = line, previousDir = previous, repeatDirection = sameBias)
	}

	private fun promote(wall: Tracked) {
		if (wall.dead) return
		val plan = WallPlan.roll(
			random,
			allowRush = false,
			hunger = ClassicOdds.hunger(elapsed(), timedSeconds())
		)
		wall.kind = Kind.REAL
		wall.plan = plan
		wall.instance.isFake = false
		wall.instance.cruiseTicks = speed()
		wall.instance.rush = plan.rush
		wall.followupSpawned = false
		wall.hasReturned = false
		wall.returnFollowupSpawned = false
		wall.stepsSinceReturn = 0
		val newLine = nextLineId++
		wall.lineId = newLine
		wall.followupDepth = 0
		currentLineId = newLine
		wall.instance.unpark()
		if (plan.followupAt != null && wall.instance.stepsWalked >= plan.followupAt) {
			wall.followupSpawned = true
			spawnFollowup(wall, wall.instance.direction)
		}
	}

	private fun spawnFullWave(
		closingLine: Int? = null,
		allowRush: Boolean = true,
		previousDir: WallDirection? = null,
		repeatDirection: Boolean = false
	) {
		if (stopSpawning) return
		if (reservedTrueFake != null) return
		fallbackQueued = false
		if (closingLine != null) {
			if (closingLine in handoffDone) return
			handoffDone.add(closingLine)
		}
		val waveId = nextWaveId++
		val lineId = nextLineId++
		currentLineId = lineId
		val hunger = ClassicOdds.hunger(elapsed(), timedSeconds())
		val realPlan = WallPlan.roll(random, allowRush = allowRush, hunger = hunger)
		val realDir = ClassicOdds.nextDirection(random, previousDir, repeatDirection)
		val count = ClassicOdds.fakeCount(
			random,
			hunger,
			willReturn = realPlan.willReturn,
			followup = realPlan.followupAt != null
		)
		val fakeDirs = fakeDirections(realDir, count, preferOpposite = realPlan.willReturn)
		val vanishAt = ClassicOdds.fakeVanishAt(random)
		val sideFakes = fakeDirs.withIndex().filter { it.value != realDir.opposite() }
		val trueFakeIndex =
			if (sideFakes.isNotEmpty() && random.nextDouble() < ClassicOdds.trueFakeChance(hunger)) {
				sideFakes[random.nextInt(sideFakes.size)].index
			} else {
				-1
			}
		reservedTrueFake = null
		val fakeStopAt = ClassicOdds.stopAt(random)
		val real = place(
			direction = realDir,
			fake = false,
			kind = Kind.REAL,
			plan = realPlan,
			waveId = waveId,
			lineId = lineId,
			stopAt = 0,
			fakeVanishAt = vanishAt,
			followupDepth = 0
		)
		if (real == null) {
			log("Failed to spawn classic real wall (no structure?)")
			return
		}
		fakeDirs.forEachIndexed { index, dir ->
			val trueFake = index == trueFakeIndex
			val placed = place(
				direction = dir,
				fake = true,
				kind = if (trueFake) Kind.TRUE_FAKE else Kind.FAKE,
				plan = WallPlan(rush = false, followupAt = null, returnAtOff = null, returnFollowup = false),
				waveId = waveId,
				lineId = lineId,
				stopAt = if (trueFake) ClassicOdds.trueFakeStopAt(random) else fakeStopAt,
				fakeVanishAt = vanishAt,
				followupDepth = 0
			)
			if (trueFake && placed != null) {
				reservedTrueFake = placed
			}
		}
	}

	private fun fakeDirections(real: WallDirection, count: Int, preferOpposite: Boolean): List<WallDirection> {
		if (count <= 0) return emptyList()
		val n = count.coerceIn(1, 3)
		val others = WallDirection.entries.filter { it != real }
		if (preferOpposite && random.nextBoolean()) {
			val rest = others.filter { it != real.opposite() }.shuffled(random)
			return (listOf(real.opposite()) + rest).take(n)
		}
		return others.shuffled(random).take(n)
	}

	private fun spawnFollowup(parent: Tracked, direction: WallDirection) {
		if (stopSpawning) return
		if (parent.followupDepth >= ClassicOdds.followupChainCap) return
		place(
			direction = direction,
			fake = false,
			kind = Kind.REAL,
			plan = WallPlan.roll(
				random,
				allowRush = false,
				hunger = ClassicOdds.hunger(elapsed(), timedSeconds()),
				followupChild = true
			),
			waveId = parent.waveId,
			lineId = parent.lineId,
			stopAt = 0,
			fakeVanishAt = parent.fakeVanishAt,
			followupDepth = parent.followupDepth + 1,
			cruiseTicks = parent.instance.cruiseTicks
		)
	}

	private fun place(
		direction: WallDirection,
		fake: Boolean,
		kind: Kind,
		plan: WallPlan,
		waveId: Int,
		lineId: Int,
		stopAt: Int,
		fakeVanishAt: Int,
		followupDepth: Int,
		cruiseTicks: Int? = null
	): Tracked? {
		val structure = WallPicker.pick(library, config.mapId, difficulty(), config.difficultyWeights) ?: return null
		val instance = spawner.spawn(
			direction = direction,
			structureId = structure,
			isFake = fake,
			groupId = waveId,
			cruiseTicks = cruiseTicks ?: speed(),
			rush = plan.rush && !fake
		) ?: return null
		val wall = Tracked(
			instance = instance,
			kind = kind,
			plan = plan,
			waveId = waveId,
			lineId = lineId,
			stopAt = stopAt,
			fakeVanishAt = fakeVanishAt,
			followupDepth = followupDepth
		)
		tracked.add(wall)
		return wall
	}

	private fun schedule(steps: Int, stepTicks: Int, action: () -> Unit) {
		val ticks = steps * stepTicks.coerceAtLeast(1)
		if (ticks <= 0) {
			action()
		} else {
			pending.add(Pending(ticks, action))
		}
	}

	private class Tracked(
		val instance: WallInstance,
		var kind: Kind,
		var plan: WallPlan,
		val waveId: Int,
		var lineId: Int,
		val stopAt: Int,
		val fakeVanishAt: Int,
		var followupDepth: Int
	) {
		var followupSpawned: Boolean = false
		var hasReturned: Boolean = false
		var stepsSinceReturn: Int = 0
		var returnFollowupSpawned: Boolean = false
		var dead: Boolean = false
		var waveFakesCleared: Boolean = false
		var preReturnSpawned: Boolean = false
		var returnFakesSpawned: Boolean = false
		var returnOwner: Tracked? = null
		var vanishAfterReturnSteps: Int? = null
	}

	private enum class Kind { REAL, FAKE, TRUE_FAKE }

	private class Pending(var ticks: Int, val run: () -> Unit)
}
