package kcl.hitw.trap

import kcl.hitw.wall.SilentBlocks
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.SoundCategory
import org.bukkit.World
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Directional
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Arrow
import org.bukkit.entity.Blaze
import org.bukkit.entity.Ageable
import org.bukkit.entity.Chicken
import org.bukkit.entity.Egg
import org.bukkit.entity.Entity
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Guardian
import org.bukkit.entity.Hoglin
import org.bukkit.entity.Husk
import org.bukkit.entity.LargeFireball
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Pillager
import org.bukkit.entity.Player
import org.bukkit.entity.Slime
import org.bukkit.entity.Snowman
import org.bukkit.entity.Spider
import org.bukkit.entity.Villager
import org.bukkit.entity.Zombie
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector
import java.util.UUID
import kotlin.random.Random

fun createCast(id: TrapId, context: TrapContext): TrapCast = when (id) {
	TrapId.SPRINGY_SHOES -> EffectCast(id, context, PotionEffectType.JUMP_BOOST, 20 * 10, 3, restoreJump = true)
	TrapId.SUPER_SPEED -> EffectCast(id, context, PotionEffectType.SPEED, 20 * 10, 4, restoreJump = false)
	TrapId.SLOW_FALLING -> EffectCast(id, context, PotionEffectType.SLOW_FALLING, 20 * 15, 1, restoreJump = false)
	TrapId.LEG_DAY -> EffectCast(id, context, PotionEffectType.SLOWNESS, 20 * 10, 2, restoreJump = false)
	TrapId.SNOWBALL_FIGHT -> ItemCast(id, context, 20 * 10) { TrapItems.give(it, TrapItems.snowballs(context.plugin)) }
	TrapId.HOT_POTATO -> PotatoCast(context)
	TrapId.FISHING_ROD -> ItemCast(id, context, 20 * 15) { TrapItems.give(it, TrapItems.fishingRod(context.plugin)) }
	TrapId.LEVI_DART -> ItemCast(id, context, 20 * 15) { TrapItems.give(it, TrapItems.leviDart(context.plugin)) }
	TrapId.COBWEB -> ItemCast(id, context, 20 * 15) { TrapItems.give(it, TrapItems.cobwebs(context.plugin)) }
	TrapId.BLAST_OFF -> ItemCast(id, context, 20 * 30) { TrapItems.give(it, TrapItems.blastOff(context.plugin)) }
	TrapId.ONE_PUNCH -> ItemCast(id, context, 20 * 10) { TrapItems.give(it, TrapItems.onePunch(context.plugin)) }
	TrapId.PILLAGERS -> MobWave(id, context, 10, MOB_CLEAR) { spawnMob(it, context, id, Pillager::class.java, true) {} }
	TrapId.SO_LONELY -> MobWave(id, context, 6, MOB_CLEAR) { spot ->
		spawnMob(spot, context, id, Zombie::class.java, true) { zombie ->
			zombie.setShouldBurnInDay(false)
			zombie.setAdult()
		}
	}
	TrapId.CREEPY_CRAWLIES -> MobWave(id, context, 5, MOB_CLEAR) { spawnMob(it, context, id, Spider::class.java, true) {} }
	TrapId.REVENGE -> MobWave(id, context, 4, MOB_CLEAR) { spot ->
		spawnMob(spot, context, id, Slime::class.java, true) { slime -> slime.size = 1 }
	}
	TrapId.MUMMY -> MobWave(id, context, 9, MOB_CLEAR) { spawnMob(it, context, id, Husk::class.java, true) {} }
	TrapId.FEELING_HOT -> BlazeWave(context)
	TrapId.HOGLIN -> MobWave(id, context, 3, MOB_CLEAR) { spot ->
		spawnMob(spot, context, id, Hoglin::class.java, true) { hoglin -> hoglin.setImmuneToZombification(true) }
	}
	TrapId.SWIMMY_FISH -> MobWave(id, context, 12, MOB_CLEAR) { spawnMob(it, context, id, Guardian::class.java, true) {} }
	TrapId.HMM -> MobWave(id, context, 8, MOB_CLEAR) { spawnMob(it, context, id, Villager::class.java, true) {} }
	TrapId.JACK_SNOW -> MobWave(id, context, 8, 20 * 10, spawn = { spot ->
		spawnMob(spot, context, id, Snowman::class.java, true) { snow -> snow.setDerp(false) }
	}, afterClear = { world -> clearJackSnow(context, world) })
	TrapId.MATRIX -> MatrixCast(context)
	TrapId.SANDFALL -> SandCast(context)
	TrapId.CHICKEN_TORNADO -> PerimeterCast(id, context, clearAfter = 20 * 8) { loc, vel ->
		val world = loc.world ?: return@PerimeterCast null
		val chicken = world.spawn(loc, Chicken::class.java) { mob ->
			TrapMarks.tag(context.plugin, mob, id, true)
			mob.setRemoveWhenFarAway(false)
			mob.isPersistent = true
			mob.setAdult()
			mob.setAgeLock(true)
			mob.setIsChickenJockey(false)
			mob.velocity = vel
		}
		context.field.entities.add(chicken.uniqueId)
		chicken.uniqueId
	}
	TrapId.EGGS -> PerimeterCast(id, context, clearAfter = 20 * 12, removeOnClear = false) { loc, vel ->
		val world = loc.world ?: return@PerimeterCast null
		val egg = world.spawn(loc, Egg::class.java) { projectile ->
			TrapMarks.tag(context.plugin, projectile, id, false)
			projectile.velocity = vel
		}
		context.field.entities.add(egg.uniqueId)
		egg.uniqueId
	}
	TrapId.ARROW_STORM -> PerimeterCast(id, context, clearAfter = 20 * 8) { loc, vel ->
		val world = loc.world ?: return@PerimeterCast null
		val arrow = world.spawn(loc, Arrow::class.java) { projectile ->
			TrapMarks.tag(context.plugin, projectile, id, false)
			projectile.pickupStatus = AbstractArrow.PickupStatus.DISALLOWED
			projectile.velocity = vel
		}
		context.field.entities.add(arrow.uniqueId)
		arrow.uniqueId
	}
	TrapId.HOT_COAL -> RingCast(id, context, Material.FIRE)
	TrapId.STICKY_SHOES -> RingCast(id, context, Material.COBWEB)
}

private class EffectCast(
	id: TrapId,
	private val context: TrapContext,
	private val type: PotionEffectType,
	private val duration: Int,
	private val amplifier: Int,
	private val restoreJump: Boolean,
) : TrapCast(id) {
	override fun onStart() {
		val effect = PotionEffect(type, duration, amplifier, false, false, true)
		context.session.alivePlayers().forEach { it.addPotionEffect(effect) }
	}

	override fun onTick() {
		if (age + 1 >= duration) finish()
	}

	override fun onCleanup() {
		if (restoreJump) context.session.refreshMatchJump()
	}
}

private class ItemCast(
	id: TrapId,
	private val context: TrapContext,
	private val duration: Int,
	private val give: (Player) -> Unit,
) : TrapCast(id) {
	override fun onStart() {
		context.session.alivePlayers().forEach(give)
	}

	override fun onTick() {
		if (age + 1 >= duration) finish()
	}

	override fun onCleanup() {
		Bukkit.getOnlinePlayers().forEach { TrapItems.strip(context.plugin, it, id) }
	}
}

private class PotatoCast(private val context: TrapContext) : TrapCast(TrapId.HOT_POTATO) {
	private val borders = HashMap<UUID, org.bukkit.WorldBorder>()

	override fun onStart() {
		val players = context.session.alivePlayers().toMutableList()
		players.shuffle()
		val count = players.size / 3
		players.take(count).forEach { player ->
			TrapItems.give(player, TrapItems.potato(context.plugin))
			spawnPotatoFlames(player)
		}
		if (count == 0) finish()
	}

	override fun onTick() {
		if (wantsFinish()) return
		val holders = holders()
		val span = (20 * 15).toDouble()
		val t = (age / span).coerceIn(0.0, 1.0)
		val second = age % 20 == 0 && age < 20 * 15
		for (player in holders) {
			vignet(player, t)
			spawnPotatoFlames(player)
			if (second) playPotatoInit(player)
		}
		if (age + 1 >= 20 * 15) {
			holders.forEach { launchPotato(it) }
			finish()
		}
	}

	override fun onCleanup() {
		for ((id, _) in borders) {
			Bukkit.getPlayer(id)?.setWorldBorder(null)
		}
		borders.clear()
		Bukkit.getOnlinePlayers().forEach { TrapItems.strip(context.plugin, it, TrapId.HOT_POTATO) }
	}

	private fun holders(): List<Player> =
		context.session.alivePlayers().filter { TrapItems.holds(context.plugin, it, TrapId.HOT_POTATO) }

	private fun vignet(player: Player, t: Double) {
		val border = borders.getOrPut(player.uniqueId) {
			Bukkit.createWorldBorder().also { created ->
				created.size = 1.0
				created.warningDistance = 1
				player.setWorldBorder(created)
			}
		}
		border.center = player.location
		border.warningDistance = (1 + t * 20).toInt()
	}
}

internal fun spawnPotatoFlames(player: Player) {
	val amount = TrapTuning.get("potato.particles")
	if (amount <= 0.0) return
	val whole = amount.toInt()
	val count = whole + if (Random.nextDouble() < amount - whole) 1 else 0
	if (count <= 0) return
	player.world.spawnParticle(
		Particle.FLAME,
		player.location.clone().add(0.0, 1.0, 0.0),
		count,
		0.25, 0.4, 0.25,
		0.01,
	)
}

internal fun playPotatoInit(player: Player) {
	player.world.playSound(
		player.location,
		"mcc:games.dynaball.hot_potato_init",
		SoundCategory.PLAYERS,
		1.0f,
		1.0f,
	)
}

/** Same launch the hot-potato fuse uses. The blast particle is public. The sound is only for the holder. */
internal fun launchPotato(player: Player) {
	val horizontal = TrapTuning.get("potato.horizontal")
	val vertical = TrapTuning.get("potato.vertical")
	val sx = if (Random.nextBoolean()) 1.0 else -1.0
	val sz = if (Random.nextBoolean()) 1.0 else -1.0
	player.velocity = Vector(horizontal * sx, vertical, horizontal * sz)
	player.noDamageTicks = 20
	player.playHurtAnimation(player.location.yaw)
	player.world.spawnParticle(Particle.EXPLOSION, player.location, 1, 0.0, 0.0, 0.0, 0.0)
	val pitch = (1.0f + (Random.nextFloat() - Random.nextFloat()) * 0.2f) * 0.7f
	player.playSound(player.location, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 4.0f, pitch)
}

private const val MOB_CLEAR = 20 * 30

private class MobWave(
	id: TrapId,
	private val context: TrapContext,
	private val count: Int,
	private val clearAfter: Int?,
	private val afterClear: (World) -> Unit = {},
	private val spawn: (Location) -> UUID?,
) : TrapCast(id) {
	private val ids = ArrayList<UUID>()

	override fun onStart() {
		val spots = standSpots(context)
		if (spots.isEmpty()) {
			finish()
			return
		}
		repeat(count) {
			spawn(spots.random())?.let { ids.add(it) }
		}
		if (ids.isEmpty()) finish()
	}

	override fun onTick() {
		val world = context.config.world()
		ids.removeAll { uuid ->
			val entity = world?.getEntity(uuid)
			entity == null || !entity.isValid || entity.isDead
		}
		if (ids.isEmpty() || (clearAfter != null && age + 1 >= clearAfter)) finish()
	}

	override fun onCleanup() {
		val world = context.config.world() ?: return
		ids.forEach { world.getEntity(it)?.remove() }
		afterClear(world)
	}
}

private class BlazeWave(context: TrapContext) : TrapCast(TrapId.FEELING_HOT) {
	private val context = context
	private val ids = ArrayList<UUID>()

	override fun onStart() {
		val spots = blazeSpots(context)
		if (spots.isEmpty()) {
			finish()
			return
		}
		repeat(10) {
			val id = spawnMob(spots.random(), context, TrapId.FEELING_HOT, Blaze::class.java, true) {}
			if (id != null) ids.add(id)
		}
		if (ids.isEmpty()) finish()
	}

	override fun onTick() {
		val world = context.config.world()
		ids.removeAll { uuid ->
			val entity = world?.getEntity(uuid)
			entity == null || !entity.isValid || entity.isDead
		}
		if (ids.isEmpty() || age + 1 >= 20 * 12) finish()
	}

	override fun onCleanup() {
		val world = context.config.world() ?: return
		ids.forEach { world.getEntity(it)?.remove() }
	}
}

private class PerimeterCast(
	id: TrapId,
	private val context: TrapContext,
	private val clearAfter: Int,
	private val removeOnClear: Boolean = true,
	private val spawn: (Location, Vector) -> UUID?,
) : TrapCast(id) {
	private val total = 18 + Random.nextInt(5)
	private var spawned = 0
	private val ids = ArrayList<UUID>()

	override fun onStart() {}

	override fun onTick() {
		if (spawned < total && age % 4 == 0) {
			val (loc, direction) = perimeterPoint(context)
			val speed = TrapTuning.get("perimeter.speed")
			spawn(loc, direction.multiply(speed))?.let { ids.add(it) }
			spawned++
		}
		val world = context.config.world()
		ids.removeAll { uuid ->
			val entity = world?.getEntity(uuid)
			entity == null || !entity.isValid || entity.isDead
		}
		if (age + 1 >= clearAfter) finish()
	}

	override fun onCleanup() {
		if (!removeOnClear) return
		val world = context.config.world() ?: return
		ids.forEach { world.getEntity(it)?.remove() }
	}
}

private class SandCast(private val context: TrapContext) : TrapCast(TrapId.SANDFALL) {
	private val groups = 43 + Random.nextInt(5)
	private var spawned = 0

	override fun onStart() {}

	override fun onTick() {
		val world = context.config.world() ?: return
		if (spawned < groups && age % 4 == 0) {
			val columns = sandColumns(context).toMutableList()
			repeat(2) {
				val column = columns.randomOrNull() ?: return@repeat
				columns.remove(column)
				val loc = Location(world, column.first + 0.5, context.config.originY + 7.0, column.second + 0.5)
				val falling = world.spawn(loc, FallingBlock::class.java) { block ->
					block.blockData = Material.SAND.createBlockData()
					block.dropItem = false
					block.setHurtEntities(false)
					TrapMarks.tag(context.plugin, block, TrapId.SANDFALL, false)
				}
				context.field.entities.add(falling.uniqueId)
			}
			spawned++
		}
		if (age + 1 >= 20 * 12) finish()
	}

	override fun onCleanup() {
		val world = context.config.world() ?: return
		for (id in context.field.entities.toList()) {
			val falling = world.getEntity(id) as? FallingBlock ?: continue
			if (!TrapMarks.of(context.plugin, falling, TrapId.SANDFALL)) continue
			falling.remove()
			context.field.entities.remove(id)
		}
		for (pos in context.field.sand.toList()) {
			val block = world.getBlockAt(pos.x, pos.y, pos.z)
			if (block.type == Material.SAND) SilentBlocks.air(block)
			context.field.sand.remove(pos)
		}
	}
}

private class MatrixCast(private val context: TrapContext) : TrapCast(TrapId.MATRIX) {
	private val total = 18 + Random.nextInt(5)
	private var spawned = 0
	private val ids = ArrayList<UUID>()

	override fun onStart() {}

	override fun onTick() {
		val world = context.config.world() ?: return
		if (spawned < total && age % 4 == 0) {
			spawn(world)
			spawned++
		}
		val speed = TrapTuning.get("matrix.speed")
		val still = ArrayList<UUID>()
		for (id in ids) {
			val ball = world.getEntity(id) as? LargeFireball
			if (ball == null || !ball.isValid) continue
			val dir = ball.velocity
			if (dir.lengthSquared() > 1.0e-8) holdFireball(ball, dir, speed)
			still.add(id)
		}
		ids.clear()
		ids.addAll(still)
		if (age + 1 >= 20 * 11) finish()
	}

	override fun onCleanup() {
		val world = context.config.world() ?: return
		ids.forEach { world.getEntity(it)?.remove() }
	}

	private fun spawn(world: World) {
		val (loc, direction) = perimeterPoint(context)
		direction.y = Random.nextDouble(-0.15, 0.15)
		if (direction.lengthSquared() < 1.0e-8) direction.z = 1.0
		direction.normalize()
		val speed = TrapTuning.get("matrix.speed")
		val fireball = world.spawn(loc, LargeFireball::class.java) { ball ->
			TrapMarks.tag(context.plugin, ball, TrapId.MATRIX, false)
			ball.setYield(1f)
			ball.setIsIncendiary(false)
			ball.velocity = direction.clone().multiply(speed)
		}
		holdFireball(fireball, direction, speed)
		context.field.entities.add(fireball.uniqueId)
		ids.add(fireball.uniqueId)
	}
}

private class RingCast(
	id: TrapId,
	private val context: TrapContext,
	private val material: Material,
) : TrapCast(id) {
	private val placed = ArrayList<BlockPos>()

	override fun onStart() {
		val ring = finalRing(context)
		if (ring.isEmpty()) {
			finish()
			return
		}
		val world = context.config.world() ?: run {
			finish()
			return
		}
		for (floor in ring) {
			val above = world.getBlockAt(floor.x, floor.y + 1, floor.z)
			if (!above.type.isAir && above.type != material) continue
			above.type = material
			val pos = above.pos()
			placed.add(pos)
			if (material == Material.FIRE) context.field.fires.add(pos) else context.field.webs.add(pos)
		}
		if (placed.isEmpty()) finish()
	}

	override fun onTick() {
		if (age + 1 >= 20 * 10) finish()
	}

	override fun onCleanup() {
		val world = context.config.world() ?: return
		for (pos in placed) {
			val block = world.getBlockAt(pos.x, pos.y, pos.z)
			if (block.type == material) SilentBlocks.air(block)
			context.field.fires.remove(pos)
			context.field.webs.remove(pos)
		}
	}
}

private fun <T : Mob> spawnMob(
	spot: Location,
	context: TrapContext,
	id: TrapId,
	type: Class<T>,
	ai: Boolean,
	edit: (T) -> Unit,
): UUID? {
	val world = spot.world ?: return null
	val head = spot.block
	if (!head.type.isAir) return null
	val entity = world.spawn(spot, type) { mob ->
		TrapMarks.tag(context.plugin, mob, id, ai)
		mob.setRemoveWhenFarAway(false)
		mob.isPersistent = true
		mob.canPickupItems = false
		mob.setAI(ai)
		plainGear(mob)
		edit(mob)
		if (ai && (id.category == TrapCategory.AGGRESSIVE || id == TrapId.SWIMMY_FISH)) {
			context.session.alivePlayers().randomOrNull()?.let { mob.target = it }
		}
	}
	context.field.entities.add(entity.uniqueId)
	return entity.uniqueId
}

/** Adults only, no random armor or enchanted weapons. Snowmen keep a pumpkin. */
private fun plainGear(mob: Mob) {
	if (mob is Ageable) {
		mob.setAdult()
		mob.setAgeLock(true)
	}
	if (mob is Zombie) mob.setShouldBurnInDay(false)
	val equip = mob.equipment
	if (mob is Snowman) {
		mob.setDerp(false)
		equip.setHelmet(ItemStack(Material.CARVED_PUMPKIN))
		equip.helmetDropChance = 0f
		return
	}
	equip.clear()
	for (slot in EquipmentSlot.entries) {
		equip.setDropChance(slot, 0f)
	}
	if (mob is Pillager) {
		equip.setItemInMainHand(ItemStack(Material.CROSSBOW))
		equip.setItemInMainHandDropChance(0f)
	}
}

private fun clearJackSnow(context: TrapContext, world: World) {
	for (pos in context.field.snow.toList()) {
		val block = world.getBlockAt(pos.x, pos.y, pos.z)
		if (block.type == Material.SNOW) SilentBlocks.air(block)
		context.field.snow.remove(pos)
	}
}

private fun standSpots(context: TrapContext): List<Location> =
	context.session.trapStandSpots().filter { spot ->
		spot.block.type.isAir && spot.block.getRelative(BlockFace.UP).type.isAir
	}

private fun blazeSpots(context: TrapContext): List<Location> {
	val world = context.config.world() ?: return emptyList()
	val floors = context.session.trapStandSpots()
	val minX: Int
	val maxX: Int
	val minZ: Int
	val maxZ: Int
	if (floors.isEmpty()) {
		minX = context.config.originX
		maxX = context.config.originX + 11
		minZ = context.config.originZ
		maxZ = context.config.originZ + 11
	} else {
		minX = floors.minOf { it.blockX }
		maxX = floors.maxOf { it.blockX }
		minZ = floors.minOf { it.blockZ }
		maxZ = floors.maxOf { it.blockZ }
	}
	val spots = ArrayList<Location>()
	fun offer(x: Int, y: Int, z: Int) {
		val block = world.getBlockAt(x, y, z)
		if (!block.type.isAir || !block.getRelative(BlockFace.UP).type.isAir) return
		spots.add(Location(world, x + 0.5, y.toDouble(), z + 0.5))
	}
	for (y in (context.config.originY - 2)..(context.config.originY + 7)) {
		for (x in minX..maxX) {
			for (out in 4..6) {
				offer(x, y, minZ - out)
				offer(x, y, maxZ + out)
			}
		}
		for (z in minZ..maxZ) {
			for (out in 4..6) {
				offer(minX - out, y, z)
				offer(maxX + out, y, z)
			}
		}
	}
	return spots
}

private fun perimeterPoint(context: TrapContext): Pair<Location, Vector> {
	val world = context.config.world() ?: return Location(null, 0.0, 0.0, 0.0) to Vector()
	val ox = context.config.originX
	val oz = context.config.originZ
	val y = perimeterHeight(context.config.originY)
	val along = Random.nextInt(14)
	return when (Random.nextInt(4)) {
		0 -> Location(world, ox - 1 + along + 0.5, y, oz - 1 + 0.5) to Vector(0.0, 0.0, 1.0)
		1 -> Location(world, ox - 1 + along + 0.5, y, oz + 12 + 0.5) to Vector(0.0, 0.0, -1.0)
		2 -> Location(world, ox - 1 + 0.5, y, oz - 1 + along + 0.5) to Vector(1.0, 0.0, 0.0)
		else -> Location(world, ox + 12 + 0.5, y, oz - 1 + along + 0.5) to Vector(-1.0, 0.0, 0.0)
	}
}

/** From half a block under the platform floor to five blocks above it. */
private fun perimeterHeight(originY: Int): Double {
	val low = originY - 0.5
	val high = originY + 5.0
	return low + Random.nextDouble() * (high - low)
}

private fun sandColumns(context: TrapContext): List<Pair<Int, Int>> {
	val world = context.config.world() ?: return emptyList()
	val columns = ArrayList<Pair<Int, Int>>()
	val y0 = context.config.originY
	for (x in context.config.originX..(context.config.originX + 11)) {
		for (z in context.config.originZ..(context.config.originZ + 11)) {
			val floor = world.getBlockAt(x, y0, z)
			if (!floor.type.isSolid || floor.type == Material.BARRIER) continue
			var open = true
			for (y in (y0 + 1)..(y0 + 7)) {
				val block = world.getBlockAt(x, y, z)
				if (block.type == Material.SAND || !block.isPassable) {
					open = false
					break
				}
			}
			if (!open || columnHasFallingSand(context, world, x, z)) continue
			columns.add(x to z)
		}
	}
	return columns
}

private fun columnHasFallingSand(context: TrapContext, world: World, x: Int, z: Int): Boolean {
	for (id in context.field.entities) {
		val falling = world.getEntity(id) as? FallingBlock ?: continue
		if (!TrapMarks.of(context.plugin, falling, TrapId.SANDFALL)) continue
		if (falling.location.blockX == x && falling.location.blockZ == z) return true
	}
	return false
}

/**
 * Innermost bedrock ring of platform state 2. Hot coal and sticky shoes may
 * fire on the first or second platform, and still use this shape.
 */
private fun finalRing(context: TrapContext): List<Block> {
	val structure = context.plugin.structures.platform(context.config.mapId, 2) ?: return emptyList()
	val origin = context.config.origin() ?: return emptyList()
	val floor = structure.palettes.firstOrNull()?.blocks.orEmpty()
	if (floor.isEmpty()) return emptyList()
	val floorY = floor.groupBy { it.y }.maxBy { it.value.size }.key
	val layer = floor.filter { it.y == floorY }
	val minX = layer.minOf { it.x }
	val maxX = layer.maxOf { it.x }
	val minZ = layer.minOf { it.z }
	val maxZ = layer.maxOf { it.z }
	val solid = HashSet<Pair<Int, Int>>()
	val bedrock = ArrayList<Pair<Int, Int>>()
	for (block in layer) {
		val cell = block.x to block.z
		if (block.type == Material.BEDROCK) bedrock.add(cell)
		if (block.type.isSolid && block.type != Material.BARRIER) solid.add(cell)
	}
	val outside = HashSet<Pair<Int, Int>>()
	val queue = ArrayDeque<Pair<Int, Int>>()
	fun open(x: Int, z: Int) {
		if (x !in minX..maxX || z !in minZ..maxZ) return
		if ((x to z) in solid) return
		if (!outside.add(x to z)) return
		queue.addLast(x to z)
	}
	for (x in minX..maxX) {
		open(x, minZ)
		open(x, maxZ)
	}
	for (z in minZ..maxZ) {
		open(minX, z)
		open(maxX, z)
	}
	while (queue.isNotEmpty()) {
		val (x, z) = queue.removeFirst()
		open(x - 1, z)
		open(x + 1, z)
		open(x, z - 1)
		open(x, z + 1)
	}
	fun hole(x: Int, z: Int): Boolean =
		x in minX..maxX && z in minZ..maxZ && (x to z) !in solid && (x to z) !in outside
	val inner = bedrock.filter { (x, z) ->
		hole(x - 1, z) || hole(x + 1, z) || hole(x, z - 1) || hole(x, z + 1)
	}
	val world = origin.world ?: return emptyList()
	return inner.map { (x, z) -> world.getBlockAt(origin.blockX + x, origin.blockY + floorY, origin.blockZ + z) }
}

fun pistonFacesWeb(block: Block): Boolean {
	for (face in BlockFace.entries) {
		if (face == BlockFace.SELF) continue
		val behind = block.getRelative(face.oppositeFace)
		if (behind.type != Material.STICKY_PISTON && behind.type != Material.PISTON) continue
		val data = behind.blockData as? Directional ?: continue
		if (data.facing == face) return true
	}
	return false
}
