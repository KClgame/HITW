package kcl.hitw.trap

import kcl.hitw.wall.SilentBlocks
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import java.util.UUID

data class BlockPos(val x: Int, val y: Int, val z: Int)

class TrapField {
	val sand = HashSet<BlockPos>()
	val webs = HashSet<BlockPos>()
	val fires = HashSet<BlockPos>()
	val snow = HashSet<BlockPos>()
	val entities = HashSet<UUID>()

	fun clear(world: World?) {
		if (world != null) {
			for (id in entities.toList()) {
				world.getEntity(id)?.remove()
			}
			for (pos in sand + webs + fires + snow) {
				val block = world.getBlockAt(pos.x, pos.y, pos.z)
				if (block.type == Material.SAND || block.type == Material.COBWEB || block.type == Material.FIRE || block.type == Material.SNOW) {
					SilentBlocks.air(block)
				}
			}
		}
		sand.clear()
		webs.clear()
		fires.clear()
		snow.clear()
		entities.clear()
	}
}

fun Block.pos(): BlockPos = BlockPos(x, y, z)
