package kcl.hitw.wall

import kcl.hitw.arena.WallDirection
import kcl.hitw.config.HitwConfig
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Directional
import org.bukkit.block.data.MultipleFacing
import org.bukkit.block.data.type.Piston
import org.bukkit.block.data.type.Stairs
import org.bukkit.block.structure.Mirror
import org.bukkit.block.structure.StructureRotation
import org.bukkit.structure.Structure
import org.bukkit.util.Vector
import java.util.Random
import java.util.UUID

class WallSpawner(
	private val config: HitwConfig,
	private val library: StructureLibrary
) {
	fun spawn(
		direction: WallDirection,
		structureId: String,
		isFake: Boolean,
		groupId: Int?,
		cruiseTicks: Int,
		rush: Boolean,
		behindSteps: Int = 0
	): WallInstance? {
		val structure = library.wall(structureId) ?: return null
		val origin = spawnOrigin(direction, config.spawnDistance + behindSteps) ?: return null
		place(structure, origin, direction)
		if (Random().nextDouble() < config.chanceMirror) {
			applyLeftRightMirror(origin, direction)
		}
		val pistons = scanPistons(origin, direction)
		if (pistons.isEmpty()) {
			wipePlaced(origin, direction)
			return null
		}
		val wall = WallInstance(
			id = UUID.randomUUID(),
			direction = direction,
			structureName = structureId,
			isFake = isFake,
			groupId = groupId,
			cruiseTicks = cruiseTicks,
			rush = rush,
			pistonExtendTicks = config.pistonExtendTicks,
			origin = origin,
			sizeX = config.sizeX,
			sizeY = config.sizeY,
			sizeZ = config.sizeZ,
			pistonOffsets = pistons
		)
		wall.beginFirstPush()
		return wall
	}

	fun placePlatform(state: Int): Boolean {
		val origin = config.origin() ?: return false
		val structure = library.platform(config.mapId, state)
			?: library.platform(config.platformId, state)
			?: return false
		structure.place(origin, false, StructureRotation.NONE, Mirror.NONE, 0, 1f, Random())
		return true
	}

	fun hasTransition(dest: Int): Boolean =
		library.hasPlatformTransition(config.mapId, dest) ||
			library.hasPlatformTransition(config.platformId, dest)

	fun placeTransition(dest: Int): Boolean {
		val origin = config.origin() ?: return false
		val structure = library.platformTransition(config.mapId, dest)
			?: library.platformTransition(config.platformId, dest)
			?: return false
		val at = if (dest == 0) {
			origin.clone().add(-1.0, 0.0, -1.0)
		} else {
			origin
		}
		structure.place(at, false, StructureRotation.NONE, Mirror.NONE, 0, 1f, Random())
		return true
	}

	/** Remove the 14x4x14 opening barrier cage around the 12x12 floor. */
	fun clearOpeningCage() {
		val world = config.world() ?: return
		val minX = config.originX - 1
		val maxX = config.originX + 12
		val minY = config.originY
		val maxY = config.originY + 3
		val minZ = config.originZ - 1
		val maxZ = config.originZ + 12
		for (y in minY..maxY) {
			for (x in minX..maxX) {
				for (z in minZ..maxZ) {
					val block = world.getBlockAt(x, y, z)
					if (block.type == Material.BARRIER) {
						SilentBlocks.air(block)
					}
				}
			}
		}
	}

	/**
	 * North-facing template is 14x5x2: local Z=0 wall (north), Z=1 pistons.
	 * Placement origin is the template's (0,0,0); rotation is around that point
	 * using vanilla (x,z) -> 90: (-z,x), 180: (-x,-z), 270: (z,-x).
	 *
	 * [distanceFromFloorEdge] is air gap between the floor edge and the leading wall face.
	 */
	private fun spawnOrigin(direction: WallDirection, distanceFromFloorEdge: Int): Location? {
		val world = config.world() ?: return null
		val ox = config.originX
		val oy = config.originY + 1
		val oz = config.originZ
		val floor = 12
		val overhang = 1
		val gap = distanceFromFloorEdge
		return when (direction) {
			WallDirection.NORTH -> Location(
				world,
				(ox - overhang).toDouble(),
				oy.toDouble(),
				(oz + floor + gap).toDouble()
			)
			WallDirection.SOUTH -> Location(
				world,
				(ox + floor + overhang - 1).toDouble(),
				oy.toDouble(),
				(oz - gap - 1).toDouble()
			)
			WallDirection.EAST -> Location(
				world,
				(ox - gap - 1).toDouble(),
				oy.toDouble(),
				(oz - overhang).toDouble()
			)
			WallDirection.WEST -> Location(
				world,
				(ox + floor + gap).toDouble(),
				oy.toDouble(),
				(oz + floor + overhang - 1).toDouble()
			)
		}
	}

	private fun place(structure: Structure, origin: Location, direction: WallDirection) {
		structure.place(origin, false, direction.rotation, Mirror.NONE, 0, 1f, Random())
		restampShapesFromPalette(structure, origin, direction)
	}

	/**
	 * Structure.place runs neighbor updates, so debug-stick fence connections
	 * (two adjacent bamboo fences with no bar between them) get recalculated.
	 * Write the palette's stored BlockData back with no physics.
	 */
	private fun restampShapesFromPalette(structure: Structure, origin: Location, direction: WallDirection) {
		val world = origin.world ?: return
		val palette = structure.palettes.firstOrNull() ?: return
		for (state in palette.blocks) {
			if (!ShapeBlocks.isLocked(state.type)) continue
			val data = state.blockData.clone()
			data.rotate(direction.rotation)
			val rotated = rotateLocal(state.x, state.y, state.z, direction.rotation)
			SilentBlocks.setSilent(
				world.getBlockAt(
					origin.blockX + rotated.blockX,
					origin.blockY + rotated.blockY,
					origin.blockZ + rotated.blockZ
				),
				data
			)
		}
	}

	/**
	 * Flip the wall across its width (local X of the north template) so holes
	 * swap left/right. Pistons are written retracted first; the wall face
	 * (slime) is written last so placing a piston does not eat the slime in front.
	 */
	private fun applyLeftRightMirror(origin: Location, direction: WallDirection) {
		val world = origin.world ?: return
		val snapshot = Array(config.sizeX) { Array(config.sizeY) { Array(config.sizeZ) { null as BlockData? } } }
		for (y in 0 until config.sizeY) {
			for (x in 0 until config.sizeX) {
				for (z in 0 until config.sizeZ) {
					val rotated = rotateLocal(x, y, z, direction.rotation)
					snapshot[x][y][z] = world.getBlockAt(
						origin.blockX + rotated.blockX,
						origin.blockY + rotated.blockY,
						origin.blockZ + rotated.blockZ
					).blockData.clone()
				}
			}
		}
		fun writeLayer(z: Int) {
			for (y in 0 until config.sizeY) {
				for (x in 0 until config.sizeX) {
					val rotated = rotateLocal(x, y, z, direction.rotation)
					val source = snapshot[config.sizeX - 1 - x][y][z] ?: continue
					SilentBlocks.setSilent(
						world.getBlockAt(
							origin.blockX + rotated.blockX,
							origin.blockY + rotated.blockY,
							origin.blockZ + rotated.blockZ
						),
						mirrorLeftRight(source, direction)
					)
				}
			}
		}
		for (z in config.sizeZ - 1 downTo 1) {
			writeLayer(z)
		}
		correctPistonFacing(origin, direction)
		if (config.sizeZ > 0) {
			writeLayer(0)
		}
	}

	private fun correctPistonFacing(origin: Location, direction: WallDirection) {
		val world = origin.world ?: return
		val face = direction.pistonFace
		for (y in 0 until config.sizeY) {
			for (x in 0 until config.sizeX) {
				for (z in 0 until config.sizeZ) {
					val rotated = rotateLocal(x, y, z, direction.rotation)
					val block = world.getBlockAt(
						origin.blockX + rotated.blockX,
						origin.blockY + rotated.blockY,
						origin.blockZ + rotated.blockZ
					)
					if (block.type != Material.STICKY_PISTON && block.type != Material.PISTON) {
						continue
					}
					val data = block.blockData
					if (data is Piston && data.facing == face && !data.isExtended) {
						continue
					}
					val fixed = block.type.createBlockData() as Piston
					fixed.facing = face
					fixed.isExtended = false
					SilentBlocks.setSilent(block, fixed)
				}
			}
		}
	}

	/**
	 * Left-right of the north template is local X. After rotation that is world
	 * east-west (north/south walls) or north-south (east/west walls).
	 * Iron trapdoors and stairs use [Directional.facing]; only that width axis
	 * is flipped so travel-facing (pistons, trapdoors on the wall face) stays.
	 */
	private fun mirrorLeftRight(data: BlockData, direction: WallDirection): BlockData {
		val copy = data.clone()
		if (copy is Piston) {
			copy.isExtended = false
		}
		if (copy is Directional) {
			copy.facing = mirrorWidthAxis(copy.facing, direction)
		}
		if (copy is Stairs) {
			copy.shape = when (copy.shape) {
				Stairs.Shape.INNER_LEFT -> Stairs.Shape.INNER_RIGHT
				Stairs.Shape.INNER_RIGHT -> Stairs.Shape.INNER_LEFT
				Stairs.Shape.OUTER_LEFT -> Stairs.Shape.OUTER_RIGHT
				Stairs.Shape.OUTER_RIGHT -> Stairs.Shape.OUTER_LEFT
				else -> copy.shape
			}
		}
		if (copy is MultipleFacing) {
			val a: BlockFace
			val b: BlockFace
			when (direction) {
				WallDirection.NORTH, WallDirection.SOUTH -> {
					a = BlockFace.EAST
					b = BlockFace.WEST
				}
				WallDirection.EAST, WallDirection.WEST -> {
					a = BlockFace.NORTH
					b = BlockFace.SOUTH
				}
			}
			val av = copy.hasFace(a)
			val bv = copy.hasFace(b)
			copy.setFace(a, bv)
			copy.setFace(b, av)
		}
		if (copy is Piston) {
			copy.isExtended = false
			copy.facing = direction.pistonFace
		}
		return copy
	}

	private fun mirrorWidthAxis(face: BlockFace, direction: WallDirection): BlockFace =
		when (direction) {
			WallDirection.NORTH, WallDirection.SOUTH -> when (face) {
				BlockFace.EAST -> BlockFace.WEST
				BlockFace.WEST -> BlockFace.EAST
				else -> face
			}
			WallDirection.EAST, WallDirection.WEST -> when (face) {
				BlockFace.NORTH -> BlockFace.SOUTH
				BlockFace.SOUTH -> BlockFace.NORTH
				else -> face
			}
		}

	private fun scanPistons(origin: Location, direction: WallDirection): MutableList<Vector> {
		val world = origin.world ?: return mutableListOf()
		val found = ArrayList<Vector>()
		for (y in 0 until config.sizeY) {
			for (x in 0 until config.sizeX) {
				for (z in 0 until config.sizeZ) {
					val rotated = rotateLocal(x, y, z, direction.rotation)
					val block = world.getBlockAt(
						origin.blockX + rotated.blockX,
						origin.blockY + rotated.blockY,
						origin.blockZ + rotated.blockZ
					)
					if (block.type == Material.STICKY_PISTON) {
						found.add(rotated)
					}
				}
			}
		}
		return found
	}

	private fun rotateLocal(x: Int, y: Int, z: Int, rotation: StructureRotation): Vector {
		return when (rotation) {
			StructureRotation.NONE -> Vector(x, y, z)
			StructureRotation.CLOCKWISE_90 -> Vector(-z, y, x)
			StructureRotation.CLOCKWISE_180 -> Vector(-x, y, -z)
			StructureRotation.COUNTERCLOCKWISE_90 -> Vector(z, y, -x)
		}
	}

	fun clearArena() {
		val world = config.world() ?: return
		val margin = config.spawnDistance + config.despawnDistance + config.followupRealGap + 16
		val minX = config.originX - margin
		val maxX = config.originX + 11 + margin
		val minY = config.originY + 1
		val maxY = config.originY + config.sizeY + 4
		val minZ = config.originZ - margin
		val maxZ = config.originZ + 11 + margin
		for (y in minY..maxY) {
			for (x in minX..maxX) {
				for (z in minZ..maxZ) {
					val block = world.getBlockAt(x, y, z)
					if (isArenaDebris(block.type)) {
						SilentBlocks.air(block)
					}
				}
			}
		}
	}

	private fun isArenaDebris(type: Material): Boolean = type in ARENA_DEBRIS

	private fun wipePlaced(origin: Location, direction: WallDirection) {
		val world = origin.world ?: return
		val floorY = config.originY
		for (y in 0 until config.sizeY) {
			for (x in 0 until config.sizeX) {
				for (z in 0 until config.sizeZ + 2) {
					val rotated = rotateLocal(x, y, z, direction.rotation)
					val block = world.getBlockAt(
						origin.blockX + rotated.blockX,
						origin.blockY + rotated.blockY,
						origin.blockZ + rotated.blockZ
					)
					if (block.y <= floorY) continue
					SilentBlocks.air(block)
				}
			}
		}
	}

	companion object {
		private val ARENA_DEBRIS = setOf(
			Material.SLIME_BLOCK,
			Material.WAXED_WEATHERED_CUT_COPPER,
			Material.WAXED_WEATHERED_CUT_COPPER_SLAB,
			Material.WAXED_WEATHERED_CUT_COPPER_STAIRS,
			Material.IRON_TRAPDOOR,
			Material.BAMBOO_FENCE,
			Material.STICKY_PISTON,
			Material.PISTON_HEAD,
			Material.MOVING_PISTON,
			Material.BLACKSTONE_WALL,
			Material.STONE_BUTTON
		)
	}
}
