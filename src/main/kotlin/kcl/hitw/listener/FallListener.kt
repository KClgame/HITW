package kcl.hitw.listener

import kcl.hitw.HITWplugin
import org.bukkit.Material
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.ItemSpawnEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent

class FallListener(private val plugin: HITWplugin) : Listener {
	private val suppressDrops = setOf(
		Material.STICKY_PISTON,
		Material.PISTON,
		Material.PISTON_HEAD,
		Material.STONE_BUTTON,
		Material.SLIME_BLOCK,
		Material.WAXED_WEATHERED_CUT_COPPER,
		Material.WAXED_WEATHERED_CUT_COPPER_SLAB,
		Material.WAXED_WEATHERED_CUT_COPPER_STAIRS,
	)

	@EventHandler
	fun onMove(event: PlayerMoveEvent) {
		val session = plugin.session
		if (!session.running || session.paused) return
		val floorY = plugin.hitwConfig.originY
		val fall = plugin.hitwConfig.deathFallBlocks
		if (event.to.y < floorY - fall) {
			session.eliminate(event.player)
		}
	}

	@EventHandler
	fun onQuit(event: PlayerQuitEvent) {
		if (plugin.session.running) {
			plugin.session.eliminate(event.player)
		}
	}

	@EventHandler
	fun onDeath(event: PlayerDeathEvent) {
		if (plugin.session.running) {
			plugin.session.eliminate(event.entity)
		}
	}

	@EventHandler
	fun onItemSpawn(event: ItemSpawnEvent) {
		if (!plugin.session.running) return
		if (event.entity.itemStack.type in suppressDrops) {
			event.isCancelled = true
		}
	}
}
