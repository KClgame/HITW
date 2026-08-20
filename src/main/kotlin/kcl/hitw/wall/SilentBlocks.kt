package kcl.hitw.wall

import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Directional

object SilentBlocks {
	fun air(block: Block) {
		when (block.type) {
			Material.AIR -> return
			Material.STICKY_PISTON, Material.PISTON -> {
				val data = block.blockData
				if (data is Directional) {
					val head = block.getRelative(data.facing)
					if (head.type == Material.PISTON_HEAD || head.type == Material.MOVING_PISTON) {
						head.setType(Material.AIR, false)
					}
				}
				block.setType(Material.AIR, false)
			}
			else -> block.setType(Material.AIR, false)
		}
	}

	fun setSilent(block: Block, data: BlockData) {
		block.setBlockData(data, false)
	}

	fun setUpdating(block: Block, data: BlockData) {
		block.setBlockData(data, true)
	}
}
