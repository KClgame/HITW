package kcl.hitw.wall

import org.bukkit.Material
import org.bukkit.Tag

object ShapeBlocks {
	fun isLocked(type: Material): Boolean {
		if (Tag.FENCES.isTagged(type) || Tag.WALLS.isTagged(type) || Tag.FENCE_GATES.isTagged(type)) {
			return true
		}
		if (Tag.STAIRS.isTagged(type) || Tag.TRAPDOORS.isTagged(type)) {
			return true
		}
		return type == Material.IRON_BARS || type.name.endsWith("_PANE")
	}
}
