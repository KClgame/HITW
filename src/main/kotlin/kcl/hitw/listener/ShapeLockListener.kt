package kcl.hitw.listener

import kcl.hitw.HITWplugin
import kcl.hitw.wall.ShapeBlocks
import kcl.hitw.wall.SilentBlocks
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockPhysicsEvent
import org.bukkit.event.block.BlockPistonExtendEvent

/**
 * Piston pushes copy fence/wall blockstates, then vanilla neighbor updates
 * recalculate connections (two debug-stick-disconnected bamboo fences snap together).
 *
 * While a match is running, shape updates for fences/walls/panes are cancelled,
 * and after each push the original MultipleFacing data is written back silently.
 */
class ShapeLockListener(private val plugin: HITWplugin) : Listener {

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onPhysics(event: BlockPhysicsEvent) {
		if (!plugin.session.running || plugin.session.opening) return
		if (!ShapeBlocks.isLocked(event.block.type)) return
		if (!inPlayVolume(event.block)) return
		event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	fun onPistonExtend(event: BlockPistonExtendEvent) {
		if (!plugin.session.running || plugin.session.opening) return
		if (!inPlayVolume(event.block)) return
		val face = event.direction
		val saved = ArrayList<Pair<Location, BlockData>>()
		for (block in event.blocks) {
			if (!ShapeBlocks.isLocked(block.type)) continue
			saved.add(block.location.clone() to block.blockData.clone())
		}
		if (saved.isEmpty()) return
		restoreAfterMove(saved, face, 4)
	}

	private fun restoreAfterMove(
		saved: List<Pair<Location, BlockData>>,
		face: BlockFace,
		attemptsLeft: Int
	) {
		if (attemptsLeft <= 0) return
		plugin.server.scheduler.runTaskLater(plugin, Runnable {
			if (!plugin.session.running) return@Runnable
			var retry = false
			for ((from, data) in saved) {
				val dest = from.block.getRelative(face)
				if (dest.type == Material.MOVING_PISTON) {
					retry = true
					continue
				}
				if (dest.type != data.material && !ShapeBlocks.isLocked(dest.type)) {
					continue
				}
				SilentBlocks.setSilent(dest, data)
			}
			if (retry) {
				restoreAfterMove(saved, face, attemptsLeft - 1)
			}
		}, 1L)
	}

	private fun inPlayVolume(block: Block): Boolean {
		val config = plugin.hitwConfig
		if (block.world.name != config.worldName) return false
		if (block.y <= config.originY) return false
		if (block.y > config.originY + config.sizeY + 8) return false
		val margin = config.spawnDistance + config.despawnDistance + config.followupRealGap + 16
		return block.x in (config.originX - margin)..(config.originX + 11 + margin) &&
			block.z in (config.originZ - margin)..(config.originZ + 11 + margin)
	}
}
