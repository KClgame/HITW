package kcl.hitw.trap

import org.bukkit.Location
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Arrow
import org.bukkit.entity.Chicken
import org.bukkit.entity.Egg
import org.bukkit.entity.Entity
import org.bukkit.entity.LargeFireball
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import java.util.UUID

/** Ghast fireballs spawned by `/hitw kit fireball`. Speed stays at the entry value. */
internal object KitFireballs {
	private class Shot(val direction: Vector, val speed: Double)
	private val shots = HashMap<UUID, Shot>()

	fun track(id: UUID, direction: Vector, speed: Double) {
		shots[id] = Shot(direction, speed)
	}

	fun forget(id: UUID) {
		shots.remove(id)
	}

	fun holds(id: UUID): Boolean = id in shots

	/** Point the shot along the slap. The speed value does not change. */
	fun deflect(entity: Entity, player: Player): Boolean {
		val shot = shots[entity.uniqueId] ?: return false
		val look = player.location.direction
		if (look.lengthSquared() < 1.0e-6) return true
		look.normalize()
		shot.direction.copy(look)
		val fireball = entity as? LargeFireball ?: return true
		holdFireball(fireball, look, shot.speed)
		return true
	}

	fun reinforce(fireball: LargeFireball) {
		val shot = shots[fireball.uniqueId] ?: return
		holdFireball(fireball, shot.direction, shot.speed)
	}
}

/**
 * Ghast fireballs add their power, then multiply velocity by 0.95, then move.
 * Power stays 0. Velocity is pre-scaled so the move that tick is [speed].
 */
internal fun holdFireball(ball: LargeFireball, direction: Vector, speed: Double) {
	clearFireballPower(ball)
	val step = direction.clone()
	if (step.lengthSquared() < 1.0e-8) return
	ball.velocity = step.normalize().multiply(speed / FIREBALL_INERTIA)
}

private const val FIREBALL_INERTIA = 0.95

private fun clearFireballPower(ball: LargeFireball) {
	val handle = runCatching { ball.javaClass.getMethod("getHandle").invoke(ball) }.getOrNull() ?: return
	var type: Class<*>? = handle.javaClass
	while (type != null) {
		val field = type.declaredFields.firstOrNull { it.name == "accelerationPower" }
		if (field != null) {
			field.isAccessible = true
			field.setDouble(handle, 0.0)
			return
		}
		type = type.superclass
	}
}

private val potatoFuses = HashMap<UUID, BukkitTask>()

fun giveKitPotato(plugin: Plugin, player: Player) {
	TrapItems.give(player, TrapItems.potato(plugin))
	potatoFuses.remove(player.uniqueId)?.cancel()
	playPotatoInit(player)
	spawnPotatoFlames(player)
	var age = 0
	lateinit var task: BukkitTask
	task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
		age++
		if (!player.isOnline || !TrapItems.holds(plugin, player, TrapId.HOT_POTATO)) {
			potatoFuses.remove(player.uniqueId)
			task.cancel()
			return@Runnable
		}
		spawnPotatoFlames(player)
		if (age % 20 == 0 && age < 20 * 15) playPotatoInit(player)
		if (age >= 20 * 15) {
			launchPotato(player)
			TrapItems.removeOne(plugin, player, TrapId.HOT_POTATO)
			potatoFuses.remove(player.uniqueId)
			task.cancel()
		}
	}, 1L, 1L)
	potatoFuses[player.uniqueId] = task
}

fun giveKitBow(plugin: Plugin, player: Player, blast: Boolean) {
	val item = if (blast) TrapItems.blastOff(plugin) else TrapItems.leviDart(plugin)
	TrapItems.give(player, item)
}

/** One entry impulse of `perimeter.speed` along the flat look. Vanilla drag applies after that. */
fun spawnEntryShot(plugin: Plugin, player: Player, kind: TrapId) {
	val forward = flatLook(player)
	val loc = player.location.clone()
	val vel = forward.multiply(TrapTuning.get("perimeter.speed"))
	when (kind) {
		TrapId.CHICKEN_TORNADO -> spawnChicken(plugin, loc, vel)
		TrapId.ARROW_STORM -> spawnArrow(plugin, loc, vel)
		TrapId.EGGS -> spawnEgg(plugin, loc, vel)
		else -> return
	}
}

/** Ghast fireball from the eyes along the full look. Speed stays `matrix.speed`. */
fun spawnMatrixShot(plugin: Plugin, player: Player) {
	val world = player.world
	val direction = player.location.direction
	if (direction.lengthSquared() < 1.0e-8) direction.z = 1.0
	direction.normalize()
	val speed = TrapTuning.get("matrix.speed")
	val fireball = world.spawn(player.eyeLocation, LargeFireball::class.java) { ball ->
		TrapMarks.tag(plugin, ball, TrapId.MATRIX, false)
		ball.setYield(1f)
		ball.setIsIncendiary(false)
		ball.velocity = direction.clone().multiply(speed)
	}
	holdFireball(fireball, direction, speed)
	var task: BukkitTask? = null
	task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
		val live = world.getEntity(fireball.uniqueId) as? LargeFireball
		if (live == null || !live.isValid) {
			task?.cancel()
			return@Runnable
		}
		val dir = live.velocity
		if (dir.lengthSquared() > 1.0e-8) holdFireball(live, dir, speed)
	}, 1L, 1L)
}

/** Ghast fireball. Entry speed is `matrix.speed` and is reapplied every tick, so it never slows down. */
fun spawnKitFireball(plugin: Plugin, player: Player) {
	val world = player.world
	val forward = flatLook(player)
	val loc = player.location.clone()
	val speed = TrapTuning.get("matrix.speed")
	val direction = forward.clone()
	val fireball = world.spawn(loc, LargeFireball::class.java) { ball ->
		ball.setYield(0f)
		ball.setIsIncendiary(false)
		ball.velocity = direction.clone().multiply(speed)
	}
	holdFireball(fireball, direction, speed)
	KitFireballs.track(fireball.uniqueId, direction, speed)
	var task: BukkitTask? = null
	task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
		val live = world.getEntity(fireball.uniqueId) as? LargeFireball
		if (live == null || !live.isValid || !KitFireballs.holds(live.uniqueId)) {
			KitFireballs.forget(fireball.uniqueId)
			task?.cancel()
			return@Runnable
		}
		KitFireballs.reinforce(live)
	}, 1L, 1L)
}

private fun flatLook(player: Player): Vector {
	val forward = player.location.direction.clone()
	forward.y = 0.0
	if (forward.lengthSquared() < 1.0e-6) forward.z = 1.0
	return forward.normalize()
}

private fun spawnChicken(plugin: Plugin, loc: Location, vel: Vector) {
	val world = loc.world ?: return
	val chicken = world.spawn(loc, Chicken::class.java) { mob ->
		TrapMarks.tag(plugin, mob, TrapId.CHICKEN_TORNADO, true)
		mob.setRemoveWhenFarAway(false)
		mob.isPersistent = true
		mob.setAdult()
		mob.setAgeLock(true)
		mob.setIsChickenJockey(false)
		mob.velocity = vel
	}
	chicken.velocity = vel
	removeLater(plugin, chicken, 20L * 8)
}

private fun spawnEgg(plugin: Plugin, loc: Location, vel: Vector) {
	val world = loc.world ?: return
	val egg = world.spawn(loc, Egg::class.java) { projectile ->
		TrapMarks.tag(plugin, projectile, TrapId.EGGS, false)
		projectile.velocity = vel
	}
	egg.velocity = vel
}

private fun spawnArrow(plugin: Plugin, loc: Location, vel: Vector) {
	val world = loc.world ?: return
	val arrow = world.spawn(loc, Arrow::class.java) { projectile ->
		TrapMarks.tag(plugin, projectile, TrapId.ARROW_STORM, false)
		projectile.pickupStatus = AbstractArrow.PickupStatus.DISALLOWED
		projectile.velocity = vel
	}
	arrow.velocity = vel
	removeLater(plugin, arrow, 20L * 8)
}

private fun removeLater(plugin: Plugin, entity: Entity, ticks: Long) {
	plugin.server.scheduler.runTaskLater(plugin, Runnable {
		if (entity.isValid) entity.remove()
	}, ticks)
}
