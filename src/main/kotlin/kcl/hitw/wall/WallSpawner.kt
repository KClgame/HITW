package kcl.hitw.wall

import kcl.hitw.arena.WallDirection
import kcl.hitw.config.HitwConfig
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.structure.Mirror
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
		structure.place(origin, false, org.bukkit.block.structure.StructureRotation.NONE, Mirror.NONE, 0, 1f, Random())
	}

	private fun spawnOrigin(direction: WallDirection, distanceFromFloorEdge: Int): Location? {
		val world = config.world() ?: return null
		val ox = config.originX
		val oy = config.originY + 1
		val oz = config.originZ
		val overhang = 1
		val floor = 12
		return when (direction) {
			WallDirection.NORTH -> Location(
				world,
				(ox - overhang).toDouble(),
				oy.toDouble(),
				(oz + floor + distanceFromFloorEdge - (config.sizeZ - 1)).toDouble()
			)
			WallDirection.SOUTH -> Location(
				world,
				(ox - overhang).toDouble(),
				oy.toDouble(),
				(oz - distanceFromFloorEdge).toDouble()
			)
			WallDirection.EAST -> Location(
				world,
				(ox - distanceFromFloorEdge).toDouble(),
				oy.toDouble(),
				(oz - overhang).toDouble()
			)
			WallDirection.WEST -> Location(
				world,
				(ox + floor + distanceFromFloorEdge - (config.sizeZ - 1)).toDouble(),
				oy.toDouble(),
				(oz - overhang).toDouble()
			)
		}
	}

	private fun place(structure: Structure, origin: Location, direction: WallDirection) {
		structure.place(origin, false, direction.rotation, Mirror.NONE, 0, 1f, java.util.Random())
	}

	private fun scanPistons(origin: Location, direction: WallDirection): MutableList<Vector> {
		val world = origin.world ?: return mutableListOf()
		val (sx, sy, sz) = placedSize(direction)
		val found = ArrayList<Vector>()
		for (y in 0 until sy) {
			for (x in 0 until sx) {
				for (z in 0 until sz) {
					val block = world.getBlockAt(origin.blockX + x, origin.blockY + y, origin.blockZ + z)
					if (block.type == Material.STICKY_PISTON) {
						found.add(Vector(x, y, z))
					}
				}
			}
		}
		return found
	}

	private fun placedSize(direction: WallDirection): Triple<Int, Int, Int> {
		return when (direction) {
			WallDirection.NORTH, WallDirection.SOUTH -> Triple(config.sizeX, config.sizeY, config.sizeZ)
			WallDirection.EAST, WallDirection.WEST -> Triple(config.sizeZ, config.sizeY, config.sizeX)
		}
	}
}
