package kcl.hitw.wall

import kcl.hitw.arena.WallDirection
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.Directional
import org.bukkit.block.data.type.Switch
import org.bukkit.util.Vector
import java.util.UUID

class WallInstance(
	val id: UUID,
	val direction: WallDirection,
	val structureName: String,
	val isFake: Boolean,
	val groupId: Int?,
	val stepTicks: Int,
	val pistonExtendTicks: Int,
	val fakeDespawnDistance: Int,
	val despawnDistance: Int,
	var origin: Location,
	val sizeX: Int,
	val sizeY: Int,
	val sizeZ: Int,
	val pistonOffsets: MutableList<Vector>
) {
	var step: Int = 0
	var ticksLeft: Int = 0
	var phase: Phase = Phase.BUTTON

	enum class Phase { BUTTON, ADVANCE }

	fun tick(): Result {
		if (ticksLeft > 0) {
			ticksLeft--
			return Result.ALIVE
		}
		return when (phase) {
			Phase.BUTTON -> {
				placeButtons()
				phase = Phase.ADVANCE
				ticksLeft = stepTicks.coerceAtLeast(pistonExtendTicks)
				Result.ALIVE
			}
			Phase.ADVANCE -> {
				advancePistons()
				step++
				if (isFake && step >= fakeDespawnDistance) {
					clearVolume()
					return Result.FAKE_DESPAWN
				}
				if (!isFake && step >= despawnDistance) {
					clearVolume()
					return Result.FINISHED
				}
				phase = Phase.BUTTON
				ticksLeft = 1
				Result.ALIVE
			}
		}
	}

	fun clearVolume() {
		val world = origin.world ?: return
		forEachBlock(world) { it.type = Material.AIR }
		pistonOffsets.clear()
	}

	private fun placeButtons() {
		val world = origin.world ?: return
		for (offset in pistonOffsets.toList()) {
			val piston = origin.clone().add(offset)
			val buttonLoc = piston.clone().add(direction.buttonOffset)
			val block = world.getBlockAt(buttonLoc)
			val data = Material.STONE_BUTTON.createBlockData() as Switch
			data.facing = direction.buttonFace
			data.isPowered = true
			block.blockData = data
		}
	}

	private fun advancePistons() {
		val world = origin.world ?: return
		val nextOffsets = ArrayList<Vector>(pistonOffsets.size)
		for (offset in pistonOffsets) {
			val pistonLoc = origin.clone().add(offset)
			val buttonLoc = pistonLoc.clone().add(direction.buttonOffset)
			world.getBlockAt(buttonLoc).type = Material.AIR
			world.getBlockAt(pistonLoc).type = Material.AIR

			val next = offset.clone().add(direction.travel)
			val nextLoc = origin.clone().add(next)
			val data = Material.STICKY_PISTON.createBlockData() as Directional
			data.facing = direction.pistonFace
			world.getBlockAt(nextLoc).blockData = data
			nextOffsets.add(next)
		}
		pistonOffsets.clear()
		pistonOffsets.addAll(nextOffsets)
		origin.add(direction.travel)
	}

	private fun forEachBlock(world: World, action: (Block) -> Unit) {
		val ox = origin.blockX
		val oy = origin.blockY
		val oz = origin.blockZ
		for (y in 0 until sizeY) {
			for (x in 0 until sizeX) {
				for (z in 0 until sizeZ) {
					val local = rotateLocal(x, z)
					action(world.getBlockAt(ox + local.first, oy + y, oz + local.second))
				}
			}
		}
	}

	private fun rotateLocal(x: Int, z: Int): Pair<Int, Int> = when (direction) {
		WallDirection.NORTH -> x to z
		WallDirection.EAST -> z to sizeX - 1 - x
		WallDirection.SOUTH -> sizeX - 1 - x to sizeZ - 1 - z
		WallDirection.WEST -> sizeZ - 1 - z to x
	}

	enum class Result { ALIVE, FAKE_DESPAWN, FINISHED }
}
