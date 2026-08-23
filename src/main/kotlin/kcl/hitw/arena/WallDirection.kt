package kcl.hitw.arena

import org.bukkit.block.BlockFace
import org.bukkit.block.structure.StructureRotation
import org.bukkit.util.Vector

enum class WallDirection(
	val travel: Vector,
	val pistonFace: BlockFace,
	val buttonOffset: Vector,
	val buttonFace: BlockFace,
	val rotation: StructureRotation
) {
	NORTH(Vector(0, 0, -1), BlockFace.NORTH, Vector(0, 0, 1), BlockFace.SOUTH, StructureRotation.NONE),
	EAST(Vector(1, 0, 0), BlockFace.EAST, Vector(-1, 0, 0), BlockFace.WEST, StructureRotation.CLOCKWISE_90),
	SOUTH(Vector(0, 0, 1), BlockFace.SOUTH, Vector(0, 0, -1), BlockFace.NORTH, StructureRotation.CLOCKWISE_180),
	WEST(Vector(-1, 0, 0), BlockFace.WEST, Vector(1, 0, 0), BlockFace.EAST, StructureRotation.COUNTERCLOCKWISE_90);

	fun opposite(): WallDirection = when (this) {
		NORTH -> SOUTH
		SOUTH -> NORTH
		EAST -> WEST
		WEST -> EAST
	}

	/** The two adjacent sides (north → east/west). Never the opposite. */
	fun sides(): List<WallDirection> = when (this) {
		NORTH, SOUTH -> listOf(EAST, WEST)
		EAST, WEST -> listOf(NORTH, SOUTH)
	}

	companion object {
		fun random(random: java.util.Random = java.util.Random()): WallDirection =
			entries[random.nextInt(entries.size)]
	}
}
