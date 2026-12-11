package kcl.hitw.trap

import kcl.hitw.HITWplugin
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.SoundCategory
import org.bukkit.GameMode
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Guardian
import org.bukkit.entity.LargeFireball
import org.bukkit.entity.Player
import org.bukkit.entity.Zombie
import org.bukkit.entity.Projectile
import org.bukkit.entity.Snowball
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.EntityBlockFormEvent
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.FireworkExplodeEvent
import io.papermc.paper.event.entity.EntityKnockbackEvent
import org.bukkit.event.entity.EntitySpawnEvent
import org.bukkit.event.entity.EntityCombustEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.entity.EntityTargetEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent

class TrapListener(private val plugin: HITWplugin) : Listener {
	private val traps get() = plugin.session.traps

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	fun onSandLanded(event: EntityChangeBlockEvent) {
		if (event.to != Material.SAND) return
		if (!TrapMarks.of(plugin, event.entity, TrapId.SANDFALL)) return
		traps.noteSandLanded(event.block)
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	fun onSandSpawn(event: EntitySpawnEvent) {
		val falling = event.entity as? FallingBlock ?: return
		traps.claimSupportedSand(falling)
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	fun onSnowLayer(event: EntityBlockFormEvent) {
		if (event.newState.type != Material.SNOW) return
		if (TrapMarks.kind(plugin, event.entity) != TrapId.JACK_SNOW) return
		traps.noteSnow(event.block)
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	fun onEggChicken(event: CreatureSpawnEvent) {
		if (!plugin.session.inMatchRules()) return
		if (event.spawnReason == CreatureSpawnEvent.SpawnReason.EGG) event.isCancelled = true
	}

	@EventHandler
	fun onDeath(event: EntityDeathEvent) {
		if (!TrapMarks.isTrap(plugin, event.entity)) return
		event.drops.clear()
		event.droppedExp = 0
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	fun onTarget(event: EntityTargetEvent) {
		val kind = TrapMarks.kind(plugin, event.entity) ?: return
		if (kind == TrapId.JACK_SNOW) {
			event.isCancelled = true
			return
		}
		if (kind.category != TrapCategory.AGGRESSIVE && kind != TrapId.SWIMMY_FISH) return
		val target = event.target
		if (target is Player && plugin.session.alivePlayers().contains(target)) return
		val next = plugin.session.alivePlayers().randomOrNull()
		if (next == null) {
			event.isCancelled = true
			return
		}
		event.target = next
	}

	@EventHandler
	fun onShoot(event: EntityShootBowEvent) {
		traps.onShoot(event)
	}

	@EventHandler
	fun onLaunch(event: ProjectileLaunchEvent) {
		val snowball = event.entity as? Snowball ?: return
		val shooter = snowball.shooter
		if (shooter is org.bukkit.entity.Entity && TrapMarks.kind(plugin, shooter) == TrapId.JACK_SNOW) {
			event.isCancelled = true
			return
		}
		traps.onSnowball(snowball)
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
	fun onBlastDamage(event: EntityDamageByEntityEvent) {
		if (!TrapMarks.of(plugin, event.damager, TrapId.BLAST_OFF)) return
		event.isCancelled = false
		event.damage = 0.0
	}

	/** Vanilla rocket knockback is replaced by `blast.knockback`. */
	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	fun onBlastKnock(event: EntityKnockbackEvent) {
		val hit = event.entity.lastDamageCause as? EntityDamageByEntityEvent ?: return
		if (!TrapMarks.of(plugin, hit.damager, TrapId.BLAST_OFF)) return
		event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	fun onBlastExplode(event: FireworkExplodeEvent) {
		val firework = event.entity
		if (!TrapMarks.of(plugin, firework, TrapId.BLAST_OFF)) return
		val strength = TrapTuning.get("blast.knockback")
		if (strength == 0.0) return
		val center = firework.location.clone()
		val world = firework.world
		plugin.server.scheduler.runTask(plugin, Runnable {
			for (entity in world.getNearbyLivingEntities(center, 5.0)) {
				if (entity is org.bukkit.entity.Player && entity.gameMode == GameMode.SPECTATOR) continue
				if (entity.location.distanceSquared(center) > 25.0) continue
				val away = entity.location.toVector().subtract(center.toVector())
				if (away.lengthSquared() < 1.0e-8) away.y = 1.0
				entity.velocity = entity.velocity.add(away.normalize().multiply(strength))
			}
		})
	}

	@EventHandler
	fun onFish(event: PlayerFishEvent) {
		traps.onFish(event)
	}

	/** Right-click never starts the eat animation, in or out of a match. */
	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
	fun onPotatoUse(event: PlayerInteractEvent) {
		if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
		if (TrapItems.kind(plugin, event.item) != TrapId.HOT_POTATO) return
		event.setUseItemInHand(org.bukkit.event.Event.Result.DENY)
		event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
	fun onPotatoEat(event: PlayerItemConsumeEvent) {
		if (TrapItems.kind(plugin, event.item) != TrapId.HOT_POTATO) return
		event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	fun onMatrixExplode(event: EntityExplodeEvent) {
		val ball = event.entity as? LargeFireball ?: return
		if (!TrapMarks.of(plugin, ball, TrapId.MATRIX)) return
		event.blockList().clear()
	}

	/** 0.01 keeps the vanilla hurt animation, sound, and i-frames, and cannot kill. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
	fun onMatrixHurt(event: EntityDamageByEntityEvent) {
		if (event.entity !is Player) return
		val ball = event.damager as? LargeFireball ?: return
		if (!isMatrixBall(ball)) return
		event.isCancelled = false
		event.damage = 0.01
	}

	private fun isMatrixBall(ball: LargeFireball): Boolean {
		return TrapMarks.of(plugin, ball, TrapId.MATRIX) || KitFireballs.holds(ball.uniqueId)
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	fun onFireballSlap(event: PrePlayerAttackEntityEvent) {
		if (!event.willAttack()) return
		val player = event.player
		if (!KitFireballs.deflect(event.attacked, player)) return
		event.isCancelled = true
		player.world.playSound(player.location, Sound.ENTITY_PLAYER_ATTACK_NODAMAGE, SoundCategory.PLAYERS, 1.0f, 1.0f)
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	fun onGuardianAir(event: EntityDamageEvent) {
		val guardian = event.entity as? Guardian ?: return
		if (!TrapMarks.of(plugin, guardian, TrapId.SWIMMY_FISH)) return
		val cause = event.cause
		if (cause == EntityDamageEvent.DamageCause.DROWNING || cause == EntityDamageEvent.DamageCause.SUFFOCATION) {
			event.isCancelled = true
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	fun onGuardianHurt(event: EntityDamageByEntityEvent) {
		val guardian = event.entity as? Guardian ?: return
		val player = event.damager as? Player
			?: (event.damager as? Projectile)?.shooter as? Player
			?: return
		traps.onGuardianThorns(guardian, player)
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
	fun onCombust(event: EntityCombustEvent) {
		val entity = event.entity
		if (entity is Zombie) {
			event.isCancelled = true
			entity.fireTicks = 0
			return
		}
		if (entity is Player && plugin.session.inMatchRules()) event.isCancelled = true
	}
}
