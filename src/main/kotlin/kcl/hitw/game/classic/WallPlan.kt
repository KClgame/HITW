package kcl.hitw.game.classic

import kotlin.random.Random

data class WallPlan(
	val rush: Boolean,
	val followupAt: Int?,
	val returnAtOff: Int?,
	val returnFollowup: Boolean
) {
	val willReturn: Boolean get() = returnAtOff != null

	fun withForcedReturn(random: Random): WallPlan {
		val returnFollowup = random.nextDouble() < ClassicOdds.returnFollowup
		return copy(
			rush = false,
			returnAtOff = ClassicOdds.returnAtOff(random, returnFollowup),
			returnFollowup = returnFollowup
		)
	}

	companion object {
		fun roll(
			random: Random,
			allowFollowup: Boolean = true,
			allowRush: Boolean = true
		): WallPlan {
			val branch = random.nextDouble()
			val followup = allowFollowup && branch < ClassicOdds.followup
			val ret = !followup && branch < ClassicOdds.followup + ClassicOdds.returnChance
			val rush = allowRush && !ret && random.nextDouble() < ClassicOdds.rush
			if (followup) {
				return WallPlan(rush, ClassicOdds.followupAt(random, rush), null, false)
			}
			if (ret) {
				val returnFollowup = random.nextDouble() < ClassicOdds.returnFollowup
				return WallPlan(
					rush = false,
					followupAt = null,
					returnAtOff = ClassicOdds.returnAtOff(random, returnFollowup),
					returnFollowup = returnFollowup
				)
			}
			return WallPlan(rush, null, null, false)
		}
	}
}
