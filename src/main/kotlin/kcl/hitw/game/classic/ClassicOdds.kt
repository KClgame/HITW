package kcl.hitw.game.classic

import kotlin.random.Random

/**
 * Placeholder odds for classic choreography. Tune against MCC; not claimed exact.
 */
object ClassicOdds {
	const val rush = 0.28
	const val followup = 0.22
	const val returnChance = 0.14
	const val returnFollowup = 0.40
	const val trueFake = 0.22
	const val overlapPerStep = 0.24
	const val followupChainCap = 16
	const val returnFakes = 0.35
	const val returnWindowFakes = 0.24
	const val returnFakeStop = 7
	const val returnFakeVanishSteps = 13
	const val returnWindowVanishAfterReturn = 9
	const val fakeVanishEarliest = 14
	const val fakeVanishLatest = 20

	fun stopAt(random: Random): Int = weighted(random, 6 to 20, 7 to 60, 8 to 20)

	fun fakeVanishAt(random: Random): Int =
		random.nextInt(fakeVanishEarliest, fakeVanishLatest + 1)

	fun followupAt(random: Random, rush: Boolean): Int =
		if (rush) weighted(random, 8 to 50, 9 to 50) else stopAt(random)

	fun returnAtOff(random: Random, withFollowup: Boolean): Int =
		if (withFollowup) {
			if (random.nextBoolean()) 4 else 5
		} else {
			if (random.nextBoolean()) 3 else 4
		}

	fun writtenStepsAfterReturn(off: Int): Int = when (off) {
		3 -> 8
		4 -> 7
		else -> 6
	}

	fun fakeCount(elapsedSeconds: Int, timedSeconds: Int, random: Random): Int {
		val t = (elapsedSeconds.toDouble() / timedSeconds.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0)
		val w0 = ((1.0 - t) * 45.0 + 8.0).toInt().coerceAtLeast(5)
		val w1 = ((1.0 - t) * 40.0 + 18.0).toInt().coerceAtLeast(8)
		val w2 = 32
		val w3 = (t * 75.0 + 8.0).toInt().coerceAtLeast(5)
		return weighted(random, 0 to w0, 1 to w1, 2 to w2, 3 to w3)
	}

	fun returnFakeCount(random: Random): Int = weighted(random, 1 to 40, 2 to 40, 3 to 20)

	fun delayZeroOrOneStep(random: Random): Int = if (random.nextBoolean()) 0 else 1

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
