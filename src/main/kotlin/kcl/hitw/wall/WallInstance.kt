package kcl.hitw.wall

import kcl.hitw.arena.WallDirection
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Directional
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.Piston
import org.bukkit.block.data.type.Switch
import org.bukkit.util.Vector
import java.util.UUID

/**
 * Strict piston cycle:
 * 1. First push: vanilla-charge (redstone if the back is a wall) and **keep
 *    power until the next movement**. Then delete body+arm without depowering,
 *    place a sticky piston one block forward, restore any swapped wall.
 * 2. Later pushes: pressed stone button, then the same delete-and-place step.
 *
 * [cruiseTicks] is the whole step (BUTTON + wait + WAIT).
 */
class WallInstance(
	val id: UUID,
	var direction: WallDirection,
	val structureName: String,
	var isFake: Boolean,
	val groupId: Int?,
	var cruiseTicks: Int,
	var rush: Boolean,
	val pistonExtendTicks: Int,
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
	var parked: Boolean = false
		private set

	private val pistons = ArrayList<Location>()
	private val floorY: Int = this.origin.blockY - 1
	private var needsFirstPush: Boolean = true
	private var holdingFirstCharge: Boolean = false
	private val flushRestore = ArrayList<Pair<Location, BlockData>>()
	private var animationExtraWaits: Int = 0

	enum class Phase { BUTTON, WAIT }

	init {
		for (offset in pistonOffsets) {
			pistons.add(this.origin.clone().add(offset))
		}
	}

	fun interval(): Int {
		val period = if (rush && stepsWalked < 11) minOf(RUSH_PERIOD, cruiseTicks) else cruiseTicks
		return (period - PHASE_OVERHEAD).coerceAtLeast(0)
	}

	fun park() {
		parked = true
	}

	fun unpark() {
		parked = false
		phase = Phase.BUTTON
		ticksLeft = 0
	}

	fun rewriteSteps(steps: Int) {
		stepsWalked = steps.coerceAtLeast(0)
	}

	/** Call right after the structure is in the world: first extend, hold through the animation. */
	fun beginFirstPush() {
		if (!needsFirstPush || parked) {
			return
		}
		detectPistons()
		if (pistons.isEmpty()) {
			needsFirstPush = false
			return
		}
		startFirstPush()
		playExtendSounds()
		needsFirstPush = false
		holdingFirstCharge = true
		phase = Phase.WAIT
		ticksLeft = firstHoldTicks()
		animationExtraWaits = 0
	}

	fun tick(): Result {
		if (parked) {
			return Result.ALIVE
		}
		if (ticksLeft > 0) {
			ticksLeft--
			return Result.ALIVE
		}
		return when (phase) {
			Phase.BUTTON -> {
				detectPistons()
				if (pistons.isEmpty()) {
					clearOwnBlocks()
					return Result.DESTROYED
				}
				if (needsFirstPush) {
					beginFirstPush()
				} else {
					pressButtons()
					playExtendSounds()
					phase = Phase.WAIT
					ticksLeft = interval()
				}
				Result.ALIVE
			}
			Phase.WAIT -> {
				if (holdingFirstCharge && stillAnimating() && animationExtraWaits < 5) {
					animationExtraWaits++
					ticksLeft = 1
					return Result.ALIVE
				}
				val keepCharge = holdingFirstCharge
				holdingFirstCharge = false
				advancePistons(keepCharge = keepCharge)
				restoreFlushWalls()
				stepsWalked++
				origin.add(direction.travel)
				phase = Phase.BUTTON
				ticksLeft = 0
				Result.STEPPED
			}
		}
	}

	/**
	 * Place reverse pistons two blocks in front of the current bodies, drop the
	 * old pistons, switch [direction], and rebase [origin] onto the shifted
	 * 14x5x2 (new pistons + existing slime).
	 *
	 * Return runs after a finished step, so pistons are retracted: the block in
	 * front is slime, not a head. Do not use [forceClearPistonArmBodyButton].
	 */
	fun reverseToOpposite(writtenSteps: Int) {
		detectPistons()
		val world = origin.world ?: return
		val oldDir = direction
		val newDir = oldDir.opposite()
		val bounds = footprintBounds()
		val placed = ArrayList<Location>(pistons.size)
		for (piston in pistons.toList()) {
			val target = piston.clone().add(oldDir.travel.clone().multiply(2.0))
			SilentBlocks.air(world.getBlockAt(piston.clone().subtract(oldDir.travel)))
			SilentBlocks.air(world.getBlockAt(piston))
			val data = Material.STICKY_PISTON.createBlockData() as Piston
			data.facing = newDir.pistonFace
			data.isExtended = false
			SilentBlocks.setSilent(world.getBlockAt(target), data)
			placed.add(target)
		}
		pistons.clear()
		pistons.addAll(placed)
		direction = newDir
		val sx = oldDir.travel.blockX
		val sz = oldDir.travel.blockZ
		origin = originCorner(
			newDir,
			bounds.minX + sx,
			bounds.maxX + sx,
			bounds.minZ + sz,
			bounds.maxZ + sz
		)
		rush = false
		stepsWalked = writtenSteps.coerceAtLeast(0)
		phase = Phase.BUTTON
		ticksLeft = 0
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
		restoreFlushWalls()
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

	private data class Bounds(val minX: Int, val maxX: Int, val minZ: Int, val maxZ: Int)

	private fun originCorner(dir: WallDirection, minX: Int, maxX: Int, minZ: Int, maxZ: Int): Location {
		val world = origin.world
		return Location(
			world,
			when (dir) {
				WallDirection.NORTH, WallDirection.WEST -> minX.toDouble()
				WallDirection.SOUTH, WallDirection.EAST -> maxX.toDouble()
			},
			origin.y,
			when (dir) {
				WallDirection.NORTH, WallDirection.EAST -> minZ.toDouble()
				WallDirection.SOUTH, WallDirection.WEST -> maxZ.toDouble()
			}
		)
	}

	private fun footprintBounds(): Bounds {
		var minX = Int.MAX_VALUE
		var maxX = Int.MIN_VALUE
		var minZ = Int.MAX_VALUE
		var maxZ = Int.MIN_VALUE
		for (x in 0 until sizeX) {
			for (z in 0 until sizeZ) {
				val (rx, rz) = rotate(x, z)
				val wx = origin.blockX + rx
				val wz = origin.blockZ + rz
				if (wx < minX) minX = wx
				if (wx > maxX) maxX = wx
				if (wz < minZ) minZ = wz
				if (wz > maxZ) maxZ = wz
			}
		}
		return Bounds(minX, maxX, minZ, maxZ)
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

	private fun firstHoldTicks(): Int = interval().coerceAtLeast(3)

	/**
	 * First spawn push. Charge and hold until WAIT. Open back → pressed button.
	 * Flush wall → redstone (do not restore until the piston body is already gone).
	 */
	private fun startFirstPush() {
		val world = origin.world ?: return
		dropSandAhead()
		restoreFlushWalls()
		for (piston in pistons) {
			val cell = world.getBlockAt(behind(piston))
			if (isOpenChargeCell(cell.type)) {
				placePressedButton(cell)
			} else {
				flushRestore.add(cell.location.clone() to cell.blockData.clone())
				SilentBlocks.setUpdating(cell, Material.REDSTONE_BLOCK.createBlockData())
			}
		}
	}

	private fun stillAnimating(): Boolean {
		val world = origin.world ?: return false
		for (piston in pistons) {
			val head = world.getBlockAt(piston).getRelative(direction.pistonFace)
			if (head.type == Material.MOVING_PISTON) {
				return true
			}
		}
		return false
	}

	private fun restoreFlushWalls() {
		if (flushRestore.isEmpty()) {
			return
		}
		for ((loc, data) in flushRestore) {
			SilentBlocks.setSilent(loc.block, data)
		}
		flushRestore.clear()
	}

	private fun placePressedButton(cell: Block) {
		val button = Material.STONE_BUTTON.createBlockData() as Switch
		button.facing = direction.buttonFace
		button.attachedFace = FaceAttachable.AttachedFace.WALL
		button.isPowered = true
		SilentBlocks.setUpdating(cell, button)
	}

	private fun pressButtons() {
		val world = origin.world ?: return
		dropSandAhead()
		for (piston in pistons) {
			val cell = world.getBlockAt(behind(piston))
			if (!isOpenChargeCell(cell.type)) {
				continue
			}
			placePressedButton(cell)
		}
	}

	/**
	 * The instant before the pistons are powered. The front face's lowest row
	 * (partial blocks included) drops the sand one step ahead, one block above
	 * the platform. A bottom slime also drops the sand on its left, right, and
	 * directly behind it. A slime one block higher also drops the sand under it.
	 */
	private fun dropSandAhead() {
		val world = origin.world ?: return
		val clear = clearSandAt ?: return
		val sandY = floorY + 1
		val dx = direction.travel.blockX
		val dz = direction.travel.blockZ
		val (bottom, second) = frontSandRows(world)
		for (block in bottom) {
			clear(world, block.x + dx, sandY, block.z + dz)
			if (block.type == Material.SLIME_BLOCK) {
				clearSandSides(clear, world, block.x, sandY, block.z)
				clear(world, block.x - dx, sandY, block.z - dz)
			}
		}
		for (block in second) {
			if (block.type != Material.SLIME_BLOCK) continue
			clear(world, block.x, block.y - 1, block.z)
			clearSandSides(clear, world, block.x, sandY, block.z)
		}
	}

	private fun clearSandSides(
		clear: (World, Int, Int, Int) -> Unit,
		world: World,
		x: Int,
		y: Int,
		z: Int,
	) {
		for (side in direction.sides()) {
			clear(world, x + side.travel.blockX, y, z + side.travel.blockZ)
		}
	}

	/** Leading face: lowest occupied row, and the row one block above it. */
	private fun frontSandRows(world: World): Pair<List<Block>, List<Block>> {
		var lowest = Int.MAX_VALUE
		val blocks = ArrayList<Block>()
		for (y in 0 until sizeY) {
			for (x in 0 until sizeX) {
				val (rx, rz) = rotate(x, 0)
				val block = world.getBlockAt(origin.blockX + rx, origin.blockY + y, origin.blockZ + rz)
				if (block.type.isAir) continue
				blocks.add(block)
				if (block.y < lowest) lowest = block.y
			}
		}
		if (blocks.isEmpty()) return emptyList<Block>() to emptyList()
		return blocks.filter { it.y == lowest } to blocks.filter { it.y == lowest + 1 }
	}

	private fun isOpenChargeCell(type: Material): Boolean = when (type) {
		Material.AIR, Material.CAVE_AIR, Material.VOID_AIR, Material.STONE_BUTTON -> true
		else -> false
	}

	private fun advancePistons(keepCharge: Boolean = false) {
		val world = origin.world ?: return
		val face = direction.pistonFace
		val moved = ArrayList<Location>(pistons.size)
		for (piston in pistons) {
			forceClearPistonArmBodyButton(world, piston, keepCharge)
			val forward = piston.clone().add(direction.travel)
			val data = Material.STICKY_PISTON.createBlockData() as Directional
			data.facing = face
			SilentBlocks.setSilent(world.getBlockAt(forward), data)
			moved.add(forward)
		}
		pistons.clear()
		pistons.addAll(moved)
	}

	private fun forceClearPistonArmBodyButton(world: World, piston: Location, keepCharge: Boolean = false) {
		val body = world.getBlockAt(piston)
		val arm = body.getRelative(direction.pistonFace)
		SilentBlocks.air(arm)
		SilentBlocks.air(body)
		if (keepCharge) {
			return
		}
		val button = world.getBlockAt(behind(piston))
		if (button.type == Material.STONE_BUTTON) {
			SilentBlocks.air(button)
		}
	}

	private fun airIfAboveFloor(block: Block) {
		if (block.y <= floorY) {
			return
		}
		SilentBlocks.air(block)
	}

	enum class Result { ALIVE, STEPPED, DESTROYED }

	companion object {
		/** Set by the trap controller. Clears one sand cell before a wall is powered. */
		var clearSandAt: ((World, Int, Int, Int) -> Unit)? = null

		/** BUTTON tick + WAIT tick; the rest of [cruiseTicks] is piston-extend wait. */
		const val PHASE_OVERHEAD: Int = 2
		/** Rush full-step period until the near edge. */
		const val RUSH_PERIOD: Int = 4
	}
}
