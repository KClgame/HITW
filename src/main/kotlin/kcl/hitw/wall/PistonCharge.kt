package kcl.hitw.wall

import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import java.lang.reflect.Method

/**
 * Direct vanilla extend: [PistonBaseBlock.moveBlocks], no redstone.
 * Locate the piston via CraftBlock.getPosition / getBlockState (0-arg NMS),
 * not a random Level.getBlockState overload.
 */
object PistonCharge {
	data class Result(val ok: Boolean, val detail: String = "")

	fun extend(block: Block, face: BlockFace): Result {
		return try {
			val pos = block.javaClass.getMethod("getPosition").invoke(block)
			val nmsState = block.javaClass.getMethod("getBlockState").invoke(block)
			val nmsBlock = nmsState.javaClass.getMethod("getBlock").invoke(nmsState)
			val nmsBlockClass = nmsBlock.javaClass
			if (!nmsBlockClass.name.contains("Piston")) {
				return Result(false, "not-piston ${block.type} ${nmsBlockClass.simpleName}")
			}
			val craftWorld = block.javaClass.getMethod("getCraftWorld").invoke(block)
			val nmsWorld = craftWorld.javaClass.getMethod("getHandle").invoke(craftWorld)
			val nmsDir = Class.forName("org.bukkit.craftbukkit.block.CraftBlock")
				.getMethod("blockFaceToNotch", BlockFace::class.java)
				.invoke(null, face)
			val move = declared(nmsBlockClass, "moveBlocks")
				?: return Result(false, "no moveBlocks on ${nmsBlockClass.simpleName}")
			move.isAccessible = true
			val pushed = move.invoke(nmsBlock, nmsWorld, pos, nmsDir, true) as Boolean
			if (!pushed) {
				return Result(false, "moveBlocks=false ${block.type} ${block.x},${block.y},${block.z}")
			}
			val extendedProp = nmsBlockClass.getField("EXTENDED").get(null)
			val setValue = nmsState.javaClass.methods.first { it.name == "setValue" && it.parameterCount == 2 }
			val extendedState = setValue.invoke(nmsState, extendedProp, java.lang.Boolean.TRUE)
			val setBlock = nmsWorld.javaClass.methods.first { method ->
				method.name == "setBlock" && method.parameterCount == 3 &&
					method.parameterTypes[2] == Int::class.javaPrimitiveType
			}
			setBlock.invoke(nmsWorld, pos, extendedState, 67)
			Result(true)
		} catch (thrown: Throwable) {
			val cause = thrown.cause ?: thrown
			Result(
				false,
				"${cause.javaClass.simpleName}:${cause.message} @${block.x},${block.y},${block.z} ${block.type}"
			)
		}
	}

	private fun declared(start: Class<*>, name: String): Method? {
		var type: Class<*>? = start
		while (type != null && type != Any::class.java) {
			val match = type.declaredMethods.firstOrNull { it.name == name && it.parameterCount == 4 }
			if (match != null) {
				return match
			}
			type = type.superclass
		}
		return null
	}
}
