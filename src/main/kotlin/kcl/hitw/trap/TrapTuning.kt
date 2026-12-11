package kcl.hitw.trap

/**
 * Live numbers for effects whose exact MCC values were not recorded.
 * Settled defaults, still changeable with `/hitw tune`:
 * potato launch is (±potato.horizontal, potato.vertical, ±potato.horizontal), default (±1, 0.5, ±1).
 * Matrix shoots a ghast fireball and keeps `matrix.speed` every tick (default 0.2).
 * The fireball does not break blocks. A hit on a player is 0.01 damage.
 * `blast.recoil` is added to the shooter's velocity, opposite their look.
 * `blast.knockback` is the speed added to creatures within 5 blocks of the rocket blast, away from it.
 * `potato.particles` is the flame count on a holder each tick. A fraction adds one extra particle with that chance.
 */
object TrapTuning {
	private val values = linkedMapOf(
		"potato.horizontal" to 1.0,
		"potato.vertical" to 0.5,
		"potato.particles" to 0.2,
		"matrix.speed" to 0.20,
		"perimeter.speed" to 0.80,
		"blast.recoil" to 0.5,
		"blast.knockback" to 0.8,
	)

	fun get(key: String): Double = values[key] ?: 0.0

	fun set(key: String, value: Double): Boolean {
		if (key !in values) return false
		values[key] = value
		return true
	}

	fun lines(): List<String> = values.map { (key, value) -> "$key = $value" }

	fun keys(): List<String> = values.keys.toList()
}
