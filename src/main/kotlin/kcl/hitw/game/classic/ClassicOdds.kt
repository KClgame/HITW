package kcl.hitw.game.classic

import kcl.hitw.arena.WallDirection
import kotlin.random.Random

/**
 * Round odds from 23 annotated MCC Island matches (二–七 and 九–二十五;
 * 一 and 八 are the same games recorded twice).
 * hunger = elapsed / timed. Early is before 70/210, mid before 150/210, then late.
 * Weights are the correlations a single hunger lerp does not express:
 * early rush sticks to return, fake count depends on the branch,
 * and a return-followup is only rolled when the return step is 5.
 * Companions are counted on the birth wave. The pre-return and flip batches stay
 * wired, with probability 0.
 */
object ClassicOdds {
	const val followupChainCap = 16
	const val returnFakes = 0.0
	const val returnWindowFakes = 0.0
	const val returnFakeStop = 7
	const val returnFakeVanishSteps = 13
	const val returnWindowVanishAfterReturn = 9
	const val fakeVanishEarliest = 13
	const val fakeVanishLatest = 15

	private const val earlyEnd = 70.0 / 210.0
	private const val midEnd = 150.0 / 210.0

	enum class Branch { FOLLOWUP, RETURN, NEITHER }

	private enum class Band { EARLY, MID, LATE }

	fun hunger(elapsedSeconds: Int, timedSeconds: Int): Double =
		(elapsedSeconds.toDouble() / timedSeconds.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0)

	fun rushChance(hunger: Double): Double = if (band(hunger) == Band.EARLY) 0.30 else 0.20

	fun branch(
		random: Random,
		hunger: Double,
		child: Boolean,
		rush: Boolean,
		allowFollowup: Boolean
	): Branch {
		val weights = if (child) childWeights(hunger) else rootWeights(hunger, rush)
		val followup = if (allowFollowup) weights[0] else 0
		return when (weighted(random, 0 to followup, 1 to weights[1], 2 to weights[2])) {
			0 -> Branch.FOLLOWUP
			1 -> Branch.RETURN
			else -> Branch.NEITHER
		}
	}

	/** Off-platform step. Early is always 5. Mid rush is always 4. Late is always 3. */
	fun returnAtOff(random: Random, hunger: Double, rush: Boolean): Int = when (band(hunger)) {
		Band.EARLY -> 5
		Band.MID -> if (rush) 4 else weighted(random, 3 to 60, 4 to 40)
		Band.LATE -> 3
	}

	/** About one early return in five. Step 5 is the only step that still returns then. */
	fun wantsReturnFollowup(random: Random, returnAt: Int): Boolean =
		returnAt == 5 && random.nextDouble() < 0.20

	fun followupAt(random: Random): Int = weighted(random, 6 to 1, 7 to 1, 8 to 1)

	/** On-platform step. Two peaks: 9, then 11–12. Step 10 and 13–15 do not open a wave. */
	fun overlapPerStep(onPlatform: Int): Double = when (onPlatform) {
		9 -> 0.35
		11 -> 0.35
		12 -> 0.45
		else -> 0.0
	}

	fun stopAt(random: Random): Int = weighted(random, 7 to 1, 8 to 1)

	fun trueFakeStopAt(random: Random): Int = weighted(random, 8 to 1, 9 to 1)

	/** Conditional on a side fake already being in the wave. At most one true-fake. */
	fun trueFakeChance(hunger: Double): Double = if (band(hunger) == Band.EARLY) 0.40 else 0.50

	fun fakeVanishAt(random: Random): Int = weighted(random, 13 to 1, 14 to 1, 15 to 1)

	fun writtenStepsAfterReturn(off: Int): Int = when (off) {
		3 -> 8
		4 -> 7
		else -> 6
	}

	/**
	 * Companions are rolled once, at birth.
	 * A followup wave is alone. Return waves are cleaner than neither waves until late.
	 */
	fun fakeCount(random: Random, hunger: Double, willReturn: Boolean, followup: Boolean): Int {
		if (followup) return 0
		return when (band(hunger)) {
			Band.EARLY -> if (willReturn) weighted(random, 0 to 70, 1 to 30) else weighted(random, 0 to 40, 1 to 60)
			Band.MID -> if (willReturn) {
				weighted(random, 0 to 50, 1 to 30, 2 to 20)
			} else {
				weighted(random, 0 to 40, 1 to 40, 2 to 20)
			}
			Band.LATE -> weighted(random, 1 to 50, 2 to 25, 3 to 25)
		}
	}

	fun returnFakeCount(random: Random): Int = weighted(random, 1 to 55, 2 to 32, 3 to 13)

	/** True-fake resume only. Followup and the fallback wave do not wait a step. */
	fun trueFakeResumeDelay(random: Random): Int = if (random.nextBoolean()) 0 else 1

	/**
	 * After a wall that did not return, the next root is 2/5 same, 1/5 opposite, 1/5 each side.
	 * Opening wave and anything after a return (including overlap on the way back) stay uniform.
	 */
	fun nextDirection(random: Random, previous: WallDirection?, sameBias: Boolean): WallDirection {
		if (previous == null || !sameBias) {
			return WallDirection.entries[random.nextInt(4)]
		}
		val sides = previous.sides()
		return when (random.nextInt(5)) {
			0, 1 -> previous
			2 -> previous.opposite()
			3 -> sides[0]
			else -> sides[1]
		}
	}

	private fun band(hunger: Double): Band = when {
		hunger < earlyEnd -> Band.EARLY
		hunger < midEnd -> Band.MID
		else -> Band.LATE
	}

	/** followup, return, neither. Early rush almost never follows up. */
	private fun rootWeights(hunger: Double, rush: Boolean): IntArray = when (band(hunger)) {
		Band.EARLY -> if (rush) intArrayOf(0, 70, 30) else intArrayOf(30, 30, 40)
		Band.MID -> intArrayOf(15, 50, 35)
		Band.LATE -> intArrayOf(0, 85, 15)
	}

	private fun childWeights(hunger: Double): IntArray = when (band(hunger)) {
		Band.EARLY -> intArrayOf(20, 20, 60)
		Band.MID -> intArrayOf(10, 50, 40)
		Band.LATE -> intArrayOf(0, 85, 15)
	}

	private fun weighted(random: Random, vararg pairs: Pair<Int, Int>): Int {
		val total = pairs.sumOf { it.second }
		var roll = random.nextInt(total)
		for ((value, weight) in pairs) {
			roll -= weight
			if (roll < 0) return value
		}
		return pairs.last().first
	}
}
