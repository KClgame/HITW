package kcl.hitw.wall

import kcl.hitw.arena.WallDirection
import kcl.hitw.config.HitwConfig
import org.bukkit.Location
import org.bukkit.Material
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
		stepTicks: Int,
		behindSteps: Int
	): WallInstance? {
		val structure = library.wall(structureId) ?: return null
		val origin = spawnOrigin(direction, config.spawnDistance + behindSteps) ?: return null
		place(structure, origin, direction)
		val pistons = scanPistons(origin, direction)
		if (pistons.isEmpty()) {
			wipePlaced(origin, direction)
			return null
		}
		return WallInstance(
			id = UUID.randomUUID(),
			direction = direction,
			structureName = structureId,
			isFake = isFake,
			groupId = groupId,
			stepTicks = stepTicks,
			pistonExtendTicks = config.pistonExtendTicks,
			fakeDespawnDistance = config.fakeDespawnDistance,
			despawnDistance = config.despawnDistance,
			origin = origin,
			sizeX = config.sizeX,
			sizeY = config.sizeY,
			sizeZ = config.sizeZ,
			pistonOffsets = pistons
		)
	}

	fun randomWallId(): String? = library.randomWallId()

	fun placePlatform(state: Int) {
		val origin = config.origin() ?: return
		val structure = library.platform(config.platformId, state) ?: return
		structure.place(origin, false, StructureRotation.NONE, Mirror.NONE, 0, 1f, Random())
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
		val wipe = setOf(
			Material.SLIME_BLOCK,
			Material.STICKY_PISTON,
			Material.PISTON,
			Material.PISTON_HEAD,
			Material.MOVING_PISTON,
			Material.STONE_BUTTON,
			Material.OAK_PLANKS,
			Material.OAK_STAIRS,
			Material.OAK_SLAB,
			Material.OAK_FENCE,
			Material.NETHER_BRICK_FENCE,
			Material.IRON_TRAPDOOR,
			Material.COBBLESTONE_WALL
		)
		for (y in minY..maxY) {
			for (x in minX..maxX) {
				for (z in minZ..maxZ) {
					val block = world.getBlockAt(x, y, z)
					if (block.type in wipe) {
						SilentBlocks.air(block)
					}
				}
			}
		}
	}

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
}
