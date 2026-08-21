package kcl.hitw.wall

import kcl.hitw.arena.WallDirection
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.Directional
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.Switch
import org.bukkit.util.Vector
import java.util.UUID

/**
 * Strict piston cycle:
 * 1. Detect sticky pistons.
 * 2. Place a pressed wall stone button behind each piston **with block updates** so it extends.
 * 3. Wait [stepTicks].
 * 4. Force-clear piston body + arm + button (no drops, no break sound).
 * 5. Place the same-facing piston one block forward of the old body.
 * 6. Repeat.
 *
 * [stepsWalked] is owned by this wall only. A followup wall starts at 0 and must
 * travel [despawnDistance] (7+12+3) on its own before it is cleared.
 */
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
	origin: Location,
	val sizeX: Int,
	val sizeY: Int,
	val sizeZ: Int,
	pistonOffsets: MutableList<Vector>
) {
	var origin: Location = origin.clone()
		private set

	/** Steps this wall itself has advanced. Never shared with other walls. */
	var stepsWalked: Int = 0
		private set

	var ticksLeft: Int = 0
		private set
	var phase: Phase = Phase.BUTTON
		private set

	private val pistons = ArrayList<Location>()
	private val floorY: Int = this.origin.blockY - 1

	enum class Phase { BUTTON, WAIT }

	init {
		for (offset in pistonOffsets) {
			pistons.add(this.origin.clone().add(offset))
		}
	}

	fun tick(): Result {
		if (ticksLeft > 0) {
			ticksLeft--
			return Result.ALIVE
		}
		return when (phase) {
			Phase.BUTTON -> {
				detectPistons()
				if (pistons.isEmpty()) {
					clearOwnBlocks()
					return if (isFake) Result.FAKE_DESPAWN else Result.FINISHED
				}
				placeButtonsBehindPistons()
				playExtendSounds()
				phase = Phase.WAIT
				ticksLeft = stepTicks
				Result.ALIVE
			}
			Phase.WAIT -> {
				advancePistons()
				stepsWalked++
				origin.add(direction.travel)
				if (isFake && stepsWalked >= fakeDespawnDistance) {
					clearOwnBlocks()
					return Result.FAKE_DESPAWN
				}
				if (!isFake && stepsWalked >= despawnDistance) {
					clearOwnBlocks()
					return Result.FINISHED
				}
				phase = Phase.BUTTON
				ticksLeft = 1
				Result.ALIVE
			}
		}
	}

	fun clearVolume() {
		clearOwnBlocks()
	}

	private fun clearOwnBlocks() {
		detectPistons()
		val world = origin.world ?: return
		for (piston in pistons.toList()) {
			forceClearPistonArmBodyButton(world, piston)
		}
		clearOwnFootprint()
		pistons.clear()
	}

	/**
	 * Only the 14x5x2 structure, plus one block in front (piston head / pushed face)
	 * and one block behind (button). Must not reach a wall 7 steps away.
	 */
	private fun clearOwnFootprint() {
		val world = origin.world ?: return
		for (y in 0 until sizeY) {
			for (x in 0 until sizeX) {
				for (z in -1 until sizeZ + 1) {
					val (rx, rz) = rotate(x, z)
					airIfAboveFloor(world.getBlockAt(origin.blockX + rx, origin.blockY + y, origin.blockZ + rz))
				}
			}
		}
	}

	private fun rotate(x: Int, z: Int): Pair<Int, Int> = when (direction) {
		WallDirection.NORTH -> x to z
		WallDirection.SOUTH -> -x to -z
		WallDirection.EAST -> -z to x
		WallDirection.WEST -> z to -x
	}

	private fun detectPistons() {
		val world = origin.world ?: return
		val found = LinkedHashSet<String>()
		val next = ArrayList<Location>()

		fun consider(loc: Location) {
			val block = world.getBlockAt(loc)
			if (block.type != Material.STICKY_PISTON && block.type != Material.PISTON) {
				return
			}
			val key = "${block.x},${block.y},${block.z}"
			if (found.add(key)) {
				next.add(block.location)
			}
		}

		for (loc in pistons.toList()) {
			consider(loc)
			consider(loc.clone().add(direction.travel))
		}
		if (next.isEmpty()) {
			scanOwnFootprint(world, next, found)
		}
		pistons.clear()
		pistons.addAll(next)
	}

	private fun scanOwnFootprint(world: World, next: ArrayList<Location>, found: MutableSet<String>) {
		for (y in 0 until sizeY) {
			for (x in 0 until sizeX) {
				for (z in 0 until sizeZ) {
					val (rx, rz) = rotate(x, z)
					val block = world.getBlockAt(origin.blockX + rx, origin.blockY + y, origin.blockZ + rz)
					if (block.type != Material.STICKY_PISTON && block.type != Material.PISTON) continue
					val key = "${block.x},${block.y},${block.z}"
					if (found.add(key)) {
						next.add(block.location)
					}
				}
			}
		}
	}

	private fun behind(piston: Location): Location = piston.clone().subtract(direction.travel)

	/**
	 * MCC Island HITW: one slime-extend per piston, BLOCKS, volume 0.4,
	 * pitch = 0.6 + random * 0.25 (vanilla piston formula). No block.piston.extend.
	 */
	private fun playExtendSounds() {
		val world = origin.world ?: return
		val random = java.util.concurrent.ThreadLocalRandom.current()
		for (piston in pistons) {
			val pitch = 0.6f + random.nextFloat() * 0.25f
			world.playSound(piston, "mcc:block.piston.slime.extend", SoundCategory.BLOCKS, 0.4f, pitch)
		}
	}

	private fun placeButtonsBehindPistons() {
		val world = origin.world ?: return
		for (piston in pistons) {
			val buttonBlock = world.getBlockAt(behind(piston))
			val button = Material.STONE_BUTTON.createBlockData() as Switch
			button.facing = direction.buttonFace
			button.attachedFace = FaceAttachable.AttachedFace.WALL
			button.isPowered = false
			SilentBlocks.setUpdating(buttonBlock, button)
			button.isPowered = true
			SilentBlocks.setUpdating(buttonBlock, button)
		}
	}

	private fun advancePistons() {
		val world = origin.world ?: return
		val face = direction.pistonFace
		val moved = ArrayList<Location>(pistons.size)
		for (piston in pistons) {
			forceClearPistonArmBodyButton(world, piston)
			val forward = piston.clone().add(direction.travel)
			val data = Material.STICKY_PISTON.createBlockData() as Directional
			data.facing = face
			SilentBlocks.setSilent(world.getBlockAt(forward), data)
			moved.add(forward)
		}
		pistons.clear()
		pistons.addAll(moved)
	}

	private fun forceClearPistonArmBodyButton(world: World, piston: Location) {
		val body = world.getBlockAt(piston)
		val arm = body.getRelative(direction.pistonFace)
		val button = world.getBlockAt(behind(piston))
		SilentBlocks.air(arm)
		SilentBlocks.air(body)
		SilentBlocks.air(button)
	}

	private fun airIfAboveFloor(block: Block) {
		if (block.y <= floorY) {
			return
		}
		SilentBlocks.air(block)
	}

	enum class Result { ALIVE, FAKE_DESPAWN, FINISHED }
}
