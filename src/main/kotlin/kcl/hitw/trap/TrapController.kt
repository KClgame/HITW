package kcl.hitw.trap

import kcl.hitw.HITWplugin
import kcl.hitw.config.HitwConfig
import kcl.hitw.game.GameSession
import kcl.hitw.item.OnePunchGlove
import kcl.hitw.wall.SilentBlocks
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.Egg
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Firework
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.entity.Zombie
import org.bukkit.entity.Projectile
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import java.util.UUID

class TrapController(
	private val plugin: HITWplugin,
	private val config: HitwConfig,
	private val session: GameSession,
) {
	private val field = TrapField()
	private val context = TrapContext(plugin, config, session, field)
	private val casts = ArrayList<TrapCast>()
	private val active = HashSet<TrapId>()
	private var roster: TrapRoster? = null
	private var reveal: Reveal? = null
	private var task: BukkitTask? = null
	private var pausedMobs = false
	private val seen = HashSet<Int>()
	/** Filled with `/hitw trap list`. Applied the next time a match begins. */
	private var pendingList: MutableList<TrapId>? = null
	private var script: List<TrapId>? = null
	private var scriptCursor = 0

	init {
		kcl.hitw.wall.WallInstance.clearSandAt = { world, x, y, z ->
			clearSandCell(world, x, y, z)
		}
	}

	fun arm() {
		if (task != null) return
		task = plugin.server.scheduler.runTaskTimer(plugin, Runnable { tick() }, 1L, 1L)
	}

	fun beginMatch() {
		val rolled = TrapRoster(config.mapId)
		val alive = session.alivePlayers().size
		rolled.applyPopulation(alive, session.startedPlayerCount().coerceAtLeast(alive))
		roster = rolled
		script = pendingList?.toList()
		scriptCursor = 0
		seen.clear()
		reveal = null
		arm()
	}

	fun shutdown() {
		reveal = null
		casts.toList().forEach { it.cleanup() }
		casts.clear()
		active.clear()
		field.clear(config.world())
		Bukkit.getOnlinePlayers().forEach { player ->
			player.setWorldBorder(null)
			TrapItems.stripAll(plugin, player)
		}
		task?.cancel()
		task = null
		pausedMobs = false
		seen.clear()
		roster = null
		script = null
		scriptCursor = 0
	}

	fun onSecond(elapsed: Int) {
		if (elapsed !in SCHEDULE || elapsed in seen) return
		seen.add(elapsed)
		if (reveal == null) reveal = Reveal()
		if (elapsed == 60 || elapsed == 90 || elapsed == 140) {
			session.increaseTrapFrequency()
		}
	}

	fun fire(raw: String): String {
		val id = TrapId.parse(raw) ?: return "Unknown trap '$raw'."
		if (id == TrapId.HOT_POTATO && session.alivePlayers().size <= 2) {
			return "Hot Potato needs more than 2 players."
		}
		if (id in active) return "${id.title} is still running."
		arm()
		return if (activate(id, score = false)) "Fired ${id.title}." else "Could not fire ${id.title}."
	}

	fun rosterLines(): List<String> {
		val planned = script
		if (planned != null) {
			return listOf("This game uses the trap list:") + planned.mapIndexed { index, id ->
				val mark = when {
					index < scriptCursor && id in active -> "running"
					index < scriptCursor -> "used"
					else -> "next"
				}
				"${index + 1}. ${id.title} ($mark)"
			}
		}
		val seats = roster?.seats ?: return listOf("No roster yet. Start a match or /hitw trap continue.")
		if (seats.isEmpty()) return listOf("Roster is empty for map ${config.mapId}.")
		return seats.mapIndexed { index, id ->
			val mark = if (id in active) "running" else "ready"
			"${index + 1}. ${id.title} ($mark)"
		}
	}

	fun nextListLines(): List<String> {
		val list = pendingList
		if (list.isNullOrEmpty()) return listOf("Next game trap list: random.")
		return listOf("Next game trap list:") + list.mapIndexed { index, id ->
			"${index + 1}. ${id.name.lowercase()} (${id.title})"
		}
	}

	fun clearNextList(): String {
		pendingList = null
		return "Next game will roll traps at random."
	}

	fun setNextList(raw: List<String>, append: Boolean): String {
		if (raw.isEmpty()) return "Usage: /hitw trap list <id...> | add <id...> | clear"
		val parsed = ArrayList<TrapId>(raw.size)
		for (token in raw) {
			val id = TrapId.parse(token) ?: return "Unknown trap '$token'."
			parsed.add(id)
		}
		if (append) {
			val dest = pendingList ?: ArrayList<TrapId>().also { pendingList = it }
			dest.addAll(parsed)
		} else {
			pendingList = parsed
		}
		return "Next game trap list has ${pendingList!!.size} trap(s). It applies when the next match starts."
	}

	fun tune(key: String?, value: String?): String {
		if (key.isNullOrBlank()) return TrapTuning.lines().joinToString("\n")
		if (value.isNullOrBlank()) {
			return if (TrapTuning.lines().any { it.startsWith("$key ") || it.startsWith("$key=") }) {
				TrapTuning.lines().first { it.startsWith(key) }
			} else {
				"Unknown tune '$key'."
			}
		}
		val number = value.toDoubleOrNull() ?: return "Need a number."
		return if (TrapTuning.set(key, number)) "$key = $number" else "Unknown tune '$key'."
	}

	fun ids(): List<String> = TrapId.entries.map { it.commandName }

	fun holdsTrapItem(player: Player): Boolean = TrapItems.holdsAny(plugin, player)

	fun tryPlaceCobweb(event: PlayerInteractEvent): Boolean {
		if (event.hand != EquipmentSlot.HAND) return false
		val stack = event.item ?: return false
		if (TrapItems.kind(plugin, stack) != TrapId.COBWEB) return false
		if (event.action != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return false
		if (event.blockFace != org.bukkit.block.BlockFace.UP) return false
		val floor = event.clickedBlock ?: return false
		if (floor.y != config.originY || !floor.type.isSolid || floor.type == Material.BARRIER) return false
		val above = floor.getRelative(org.bukkit.block.BlockFace.UP)
		if (!above.type.isAir) return false
		above.type = Material.COBWEB
		field.webs.add(above.pos())
		stack.amount -= 1
		event.isCancelled = true
		return true
	}

	fun noteSnow(block: Block) {
		field.snow.add(block.pos())
	}

	/**
	 * A falling-sand change during the match. True means this event is ours:
	 * either the block may form naturally, or it was rejected.
	 * Empty first-layer cells become sand. An occupied cell does not.
	 * A tracked sand block whose support vanished may turn back into a falling entity.
	 */
	fun handleSandChange(event: EntityChangeBlockEvent): Boolean {
		val falling = event.entity as? FallingBlock ?: return false
		val to = event.to
		val becomingSand = to == Material.SAND
		val block = event.block
		if (block.type == Material.SAND && to.isAir && block.pos() in field.sand) {
			TrapMarks.tag(plugin, falling, TrapId.SANDFALL, false)
			falling.dropItem = false
			falling.setHurtEntities(false)
			field.sand.remove(block.pos())
			field.entities.add(falling.uniqueId)
			return true
		}
		if (!TrapMarks.of(plugin, falling, TrapId.SANDFALL) || !becomingSand) return false
		val emptyFirst = block.y == config.originY + 1 && block.type.isAir
		if (emptyFirst) return true
		falling.dropItem = false
		event.isCancelled = true
		falling.remove()
		field.entities.remove(falling.uniqueId)
		return true
	}

	fun claimSupportedSand(falling: FallingBlock) {
		if (falling.blockData.material != Material.SAND) return
		val pos = BlockPos(falling.location.blockX, falling.location.blockY, falling.location.blockZ)
		if (pos !in field.sand) return
		field.sand.remove(pos)
		if (!TrapMarks.of(plugin, falling, TrapId.SANDFALL)) {
			TrapMarks.tag(plugin, falling, TrapId.SANDFALL, false)
		}
		falling.dropItem = false
		falling.setHurtEntities(false)
		field.entities.add(falling.uniqueId)
	}

	fun noteSandLanded(block: Block) {
		field.sand.add(block.pos())
	}

	/** Landed sand and a falling-sand entity sitting in this one cell. */
	private fun clearSandCell(world: World, x: Int, y: Int, z: Int) {
		val block = world.getBlockAt(x, y, z)
		if (block.type == Material.SAND || block.type == Material.RED_SAND) {
			SilentBlocks.air(block)
		}
		field.sand.remove(BlockPos(x, y, z))
		val iterator = field.entities.iterator()
		while (iterator.hasNext()) {
			val entity = world.getEntity(iterator.next()) as? FallingBlock ?: continue
			if (entity.location.blockX != x || entity.location.blockY != y || entity.location.blockZ != z) continue
			entity.remove()
			iterator.remove()
		}
	}

	fun isHotCoal(block: Block): Boolean = block.pos() in field.fires || block.getRelative(org.bukkit.block.BlockFace.DOWN).pos() in field.fires

	fun isBlastOffHit(event: EntityDamageEvent): Boolean {
		val by = event as? EntityDamageByEntityEvent ?: return false
		return TrapMarks.of(plugin, by.damager, TrapId.BLAST_OFF)
	}

	fun markedHit(event: EntityDamageEvent): Boolean {
		val by = event as? EntityDamageByEntityEvent ?: return false
		val damager = by.damager
		if (TrapMarks.isTrap(plugin, damager)) return true
		if (damager is Projectile) {
			if (TrapMarks.isTrap(plugin, damager)) return true
			val shooter = damager.shooter as? Entity ?: return false
			return TrapMarks.isTrap(plugin, shooter)
		}
		return false
	}

	fun playerMayHit(player: Player): Boolean {
		if (OnePunchGlove.owns(plugin, player)) return true
		if (TrapItems.holds(plugin, player, TrapId.ONE_PUNCH)) return true
		return TrapItems.holds(plugin, player, TrapId.HOT_POTATO)
	}

	fun afterMelee(attacker: Player, victim: Player) {
		if (eventHandIs(attacker, TrapId.ONE_PUNCH)) {
			TrapItems.removeOne(plugin, attacker, TrapId.ONE_PUNCH)
		}
		if (TrapItems.holds(plugin, attacker, TrapId.HOT_POTATO)) {
			if (TrapItems.removeOne(plugin, attacker, TrapId.HOT_POTATO)) {
				TrapItems.give(victim, TrapItems.potato(plugin))
			}
		}
	}

	fun onFish(event: PlayerFishEvent) {
		val player = event.player
		val slot = when {
			TrapItems.kind(plugin, player.inventory.itemInMainHand) == TrapId.FISHING_ROD -> EquipmentSlot.HAND
			TrapItems.kind(plugin, player.inventory.itemInOffHand) == TrapId.FISHING_ROD -> EquipmentSlot.OFF_HAND
			else -> return
		}
		event.hook.setSkyInfluenced(false)
		event.hook.setRainInfluenced(false)
		// A hooked entity is pulled by vanilla, and that reel costs vanilla durability.
		if (event.state != PlayerFishEvent.State.CAUGHT_FISH) return
		val equipment = player.equipment
		val hand = equipment.getItem(slot)
		val before = (hand.itemMeta as? Damageable)?.damage ?: return
		val meta = hand.itemMeta as Damageable
		val kept = hand.clone()
		val keptMeta = kept.itemMeta as Damageable
		keptMeta.damage = before
		kept.itemMeta = keptMeta
		// Vanilla charges 1 for a fish. Keep one point in reserve so that reel cannot break the rod.
		if (meta.maxDamage - before <= 1) {
			meta.damage = (before - 1).coerceAtLeast(0)
			hand.itemMeta = meta
			equipment.setItem(slot, hand)
		}
		plugin.server.scheduler.runTask(plugin, Runnable {
			if (!player.isOnline) return@Runnable
			val liveEquipment = player.equipment
			val live = liveEquipment.getItem(slot)
			if (TrapItems.kind(plugin, live) != TrapId.FISHING_ROD) {
				if (live.type.isAir) liveEquipment.setItem(slot, kept)
				return@Runnable
			}
			val liveMeta = live.itemMeta as? Damageable ?: return@Runnable
			liveMeta.damage = before
			live.itemMeta = liveMeta
			liveEquipment.setItem(slot, live)
		})
	}

	fun onShoot(event: EntityShootBowEvent) {
		val kind = TrapItems.kind(plugin, event.bow) ?: return
		if (kind != TrapId.LEVI_DART && kind != TrapId.BLAST_OFF) return
		TrapMarks.tag(plugin, event.projectile, kind, false)
		val player = event.entity as? Player ?: return
		if (kind == TrapId.BLAST_OFF) {
			(event.projectile as? Firework)?.setTicksToDetonate(1_000_000)
			val look = player.location.direction
			if (look.lengthSquared() > 1.0e-8) {
				val recoil = TrapTuning.get("blast.recoil")
				player.velocity = player.velocity.add(look.normalize().multiply(-recoil))
			}
			val slot = event.hand
			plugin.server.scheduler.runTask(plugin, Runnable {
				if (!player.isOnline) return@Runnable
				val equipment = player.equipment
				val live = equipment.getItem(slot)
				if (TrapItems.kind(plugin, live) != TrapId.BLAST_OFF) return@Runnable
				player.broadcastSlotBreak(slot)
				equipment.setItem(slot, ItemStack(Material.AIR))
			})
			return
		}
		plugin.server.scheduler.runTask(plugin, Runnable {
			if (!player.isOnline) return@Runnable
			val main = player.inventory.itemInMainHand
			val off = player.inventory.itemInOffHand
			if (TrapItems.kind(plugin, main) == kind) main.amount = 0
			else if (TrapItems.kind(plugin, off) == kind) off.amount = 0
		})
	}

	fun onSnowball(projectile: Projectile) {
		if (TrapId.SNOWBALL_FIGHT !in active) return
		val shooter = projectile.shooter as? Player ?: return
		if (!session.alivePlayers().contains(shooter) && !session.inMatchRules()) return
		TrapMarks.tag(plugin, projectile, TrapId.SNOWBALL_FIGHT, false)
	}

	fun onGuardianThorns(guardian: LivingEntity, attacker: Player) {
		if (!TrapMarks.of(plugin, guardian, TrapId.SWIMMY_FISH)) return
		val dx = guardian.location.x - attacker.location.x
		val dz = guardian.location.z - attacker.location.z
		if (dx * dx + dz * dz < 1.0e-4) return
		attacker.knockback(0.4, dx, dz)
		attacker.playHurtAnimation(attacker.location.yaw)
		attacker.noDamageTicks = attacker.maximumNoDamageTicks.coerceAtLeast(10)
	}

	private fun tick() {
		keepFire()
		if (session.paused) {
			freezeMobs()
			return
		}
		if (pausedMobs) thawMobs()
		cull()
		sweepWebs()
		reveal?.let { current ->
			current.tick()
			if (current.done) reveal = null
		}
		val iterator = casts.iterator()
		while (iterator.hasNext()) {
			val cast = iterator.next()
			cast.tick()
			if (cast.wantsFinish()) {
				cast.cleanup()
				iterator.remove()
				active.remove(cast.id)
			}
		}
	}

	private fun activate(id: TrapId, score: Boolean): Boolean {
		if (id in active) return false
		if (id == TrapId.HOT_POTATO && session.alivePlayers().size <= 2) return false
		val cast = createCast(id, context)
		active.add(id)
		cast.start()
		if (cast.wantsFinish()) {
			cast.cleanup()
			active.remove(id)
		} else {
			casts.add(cast)
		}
		if (score) session.noteTrapActivated()
		return true
	}

	private fun draw(): TrapId? {
		val seats = roster ?: return null
		val alive = session.alivePlayers().size
		val started = session.startedPlayerCount().coerceAtLeast(alive)
		val planned = script
		if (planned != null && scriptCursor < planned.size) {
			val id = planned[scriptCursor]
			scriptCursor++
			return seats.resolveScripted(id, active, alive, started)
		}
		return seats.draw(active, alive, started)
	}

	private fun cull() {
		val world = config.world() ?: return
		val floor = config.originY - 4.0
		val iterator = field.entities.iterator()
		while (iterator.hasNext()) {
			val entity = world.getEntity(iterator.next())
			if (entity == null || !entity.isValid || entity.isDead) {
				iterator.remove()
				continue
			}
			if (entity is Egg) continue
			if (entity.location.y < floor) {
				entity.remove()
				iterator.remove()
			}
		}
	}

	/** Zombies never stay on fire. Players show fire only while their feet are inside a fire block. */
	private fun keepFire() {
		val world = config.world() ?: return
		for (id in field.entities) {
			val zombie = world.getEntity(id) as? Zombie ?: continue
			zombie.setShouldBurnInDay(false)
			if (zombie.fireTicks > 0) zombie.fireTicks = 0
		}
		if (!session.inMatchRules()) return
		for (player in world.players) {
			val feet = player.location.block
			val inFire = feet.type == Material.FIRE || feet.type == Material.SOUL_FIRE
			if (inFire) {
				if (player.fireTicks < 20) player.fireTicks = 20
			} else if (player.fireTicks > 0) {
				player.fireTicks = 0
			}
		}
	}

	private fun sweepWebs() {
		val world = config.world() ?: return
		val iterator = field.webs.iterator()
		while (iterator.hasNext()) {
			val pos = iterator.next()
			val block = world.getBlockAt(pos.x, pos.y, pos.z)
			if (block.type != Material.COBWEB) {
				iterator.remove()
				continue
			}
			if (pistonFacesWeb(block)) {
				SilentBlocks.air(block)
				iterator.remove()
			}
		}
	}

	private fun freezeMobs() {
		pausedMobs = true
		val world = config.world() ?: return
		for (id in field.entities) {
			val mob = world.getEntity(id) as? Mob ?: continue
			mob.setAI(false)
			mob.velocity = Vector(0.0, 0.0, 0.0)
		}
	}

	private fun thawMobs() {
		pausedMobs = false
		val world = config.world() ?: return
		for (id in field.entities) {
			val mob = world.getEntity(id) as? Mob ?: continue
			mob.setAI(TrapMarks.wantsAi(plugin, mob))
		}
	}

	private fun eventHandIs(player: Player, id: TrapId): Boolean {
		if (TrapItems.kind(plugin, player.inventory.itemInMainHand) == id) return true
		return player.inventory.itemInMainHand.type.isAir &&
			TrapItems.kind(plugin, player.inventory.itemInOffHand) == id
	}

	private inner class Reveal {
		private var age = 0
		private var rolled: TrapId? = null
		var done = false

		fun tick() {
			when {
				age == 0 -> {
					TrapMessages.startReveal()
					TrapMessages.play(TrapMessages.SCRABBLE)
				}
				age == 30 -> {
					val id = draw()
					rolled = id
					if (id == null) {
						TrapMessages.replaceReveal(TrapMessages.SCRAMBLE, obfuscated = true)
					} else {
						TrapMessages.replaceReveal(id.title, obfuscated = false)
						TrapMessages.play(TrapMessages.REVEAL)
					}
				}
				age == 60 -> {
					val id = rolled
					if (id != null && (id != TrapId.HOT_POTATO || session.alivePlayers().size > 2)) {
						session.broadcast(TrapMessages.activated(id))
						activate(id, score = true)
					}
					done = true
				}
			}
			age++
		}
	}

	private companion object {
		val SCHEDULE: Set<Int> = buildSet {
			add(20)
			add(40)
			add(60)
			add(75)
			add(90)
			var time = 100
			while (time <= 140) {
				add(time)
				time += 10
			}
			time = 145
			while (time <= 205) {
				add(time)
				time += 5
			}
		}
	}
}
