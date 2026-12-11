package kcl.hitw.trap

import kcl.hitw.HITWplugin
import kcl.hitw.config.HitwConfig
import kcl.hitw.game.GameSession

class TrapContext(
	val plugin: HITWplugin,
	val config: HitwConfig,
	val session: GameSession,
	val field: TrapField,
)

abstract class TrapCast(val id: TrapId) {
	var age: Int = 0
	private var closed = false
	private var ending = false

	fun start() {
		onStart()
	}

	fun tick() {
		if (closed) return
		onTick()
		age++
	}

	fun finish() {
		ending = true
	}

	fun wantsFinish(): Boolean = ending || closed

	fun cleanup() {
		if (closed) return
		closed = true
		onCleanup()
	}

	protected abstract fun onStart()
	protected abstract fun onTick()
	protected abstract fun onCleanup()

}
