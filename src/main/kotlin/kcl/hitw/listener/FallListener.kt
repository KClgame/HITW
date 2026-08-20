package kcl.hitw.listener

import kcl.hitw.HITWplugin
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent

class FallListener(private val plugin: HITWplugin) : Listener {
	@EventHandler
	fun onMove(event: PlayerMoveEvent) {
		val session = plugin.session
		if (!session.running || session.paused) return
		val to = event.to
		val bounds = session.floorBounds()
		val x = to.blockX
		val y = to.blockY
		val z = to.blockZ
		val onFloor = x in bounds.minX..bounds.maxX && z in bounds.minZ..bounds.maxZ && y >= bounds.y - 1
		if (!onFloor) {
			session.eliminate(event.player)
		}
	}

	@EventHandler
	fun onQuit(event: PlayerQuitEvent) {
		if (plugin.session.running) {
			plugin.session.eliminate(event.player)
		}
	}
}
