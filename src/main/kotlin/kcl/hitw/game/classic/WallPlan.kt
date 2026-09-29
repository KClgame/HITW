package kcl.hitw.game.classic

import kotlin.random.Random

data class WallPlan(
	val rush: Boolean,
	val followupAt: Int?,
	val returnAtOff: Int?,
	val returnFollowup: Boolean
) {
	val willReturn: Boolean get() = returnAtOff != null

	fun withForcedReturn(random: Random, hunger: Double = 0.5): WallPlan {
		val at = ClassicOdds.returnAtOff(random, hunger, rush)
		return copy(
			followupAt = null,
			returnAtOff = at,
			returnFollowup = ClassicOdds.wantsReturnFollowup(random, at)
		)
	}

	companion object {
		fun roll(
			random: Random,
			allowFollowup: Boolean = true,
			allowRush: Boolean = true,
			hunger: Double = 0.5,
			followupChild: Boolean = false
		): WallPlan {
			val rushRoll = allowRush && random.nextDouble() < ClassicOdds.rushChance(hunger)
			return when (ClassicOdds.branch(random, hunger, followupChild, rushRoll, allowFollowup)) {
				ClassicOdds.Branch.FOLLOWUP ->
					WallPlan(rush = false, ClassicOdds.followupAt(random), null, false)
				ClassicOdds.Branch.RETURN -> {
					val at = ClassicOdds.returnAtOff(random, hunger, rushRoll)
					WallPlan(rushRoll, null, at, ClassicOdds.wantsReturnFollowup(random, at))
				}
				ClassicOdds.Branch.NEITHER -> WallPlan(rushRoll, null, null, false)
			}
		}
	}
}
