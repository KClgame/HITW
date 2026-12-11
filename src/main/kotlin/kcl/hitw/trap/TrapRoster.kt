package kcl.hitw.trap

import kotlin.math.ceil
import kotlin.random.Random

/** Seats rolled at the start of a round. A repeated id is just a heavier seat. */
class TrapRoster(private val mapId: String) {
	val seats: MutableList<TrapId> = ArrayList()
	private val items = TrapId.pool(TrapCategory.ITEM, mapId)

	init {
		take(TrapCategory.EFFECT, mapId, 2)
		take(TrapCategory.ITEM, mapId, 2)
		take(TrapCategory.AGGRESSIVE, mapId, 2)
		take(TrapCategory.ENVIRONMENT, mapId, 3)
		take(TrapCategory.FRIENDLY, mapId, 1)
	}

	/**
	 * Pick a trap that is not still running.
	 * Hot potato is never a candidate at 2 or fewer alive players, and it also
	 * leaves the item pool once fewer than a third of the starters are left.
	 */
	fun draw(active: Set<TrapId>, alive: Int, started: Int): TrapId? {
		if (hotPotatoBlocked(alive, started)) replaceHotPotato()
		val open = seats.filter { it !in active && selectable(it, alive, started) }
		if (open.isEmpty()) return null
		return open[Random.nextInt(open.size)]
	}

	/**
	 * One entry from a filled trap list. A trap that is still running, or that
	 * this map cannot use, is skipped. Hot potato is replaced, not fired, when
	 * it is not allowed for the current player count.
	 */
	fun resolveScripted(id: TrapId, active: Set<TrapId>, alive: Int, started: Int): TrapId? {
		if (!id.allowedOn(mapId)) return null
		var chosen = id
		if (chosen == TrapId.HOT_POTATO && hotPotatoBlocked(alive, started)) {
			val replacement = items.filter { it != TrapId.HOT_POTATO && it !in active }
			if (replacement.isEmpty()) return null
			chosen = replacement.random()
		}
		if (chosen in active || !selectable(chosen, alive, started)) return null
		return chosen
	}

	/** Drop hot-potato seats before the first draw when the match is already too small. */
	fun applyPopulation(alive: Int, started: Int) {
		if (hotPotatoBlocked(alive, started)) replaceHotPotato()
	}

	private fun hotPotatoBlocked(alive: Int, started: Int): Boolean {
		if (alive <= 2) return true
		return started > 0 && alive < ceil(started / 3.0)
	}

	private fun selectable(id: TrapId, alive: Int, started: Int): Boolean =
		id != TrapId.HOT_POTATO || !hotPotatoBlocked(alive, started)

	private fun replaceHotPotato() {
		val replacement = items.filter { it != TrapId.HOT_POTATO }
		if (replacement.isEmpty()) return
		for (index in seats.indices) {
			if (seats[index] == TrapId.HOT_POTATO) seats[index] = replacement.random()
		}
	}

	private fun take(category: TrapCategory, mapId: String, count: Int) {
		val pool = TrapId.pool(category, mapId)
		if (pool.isEmpty()) return
		repeat(count) { seats.add(pool[Random.nextInt(pool.size)]) }
	}
}
