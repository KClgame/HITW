package kcl.hitw.listener

import kcl.hitw.HITWplugin
import kcl.hitw.item.OnePunchGlove
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.SoundCategory
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDamageEvent.DamageCause
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.entity.ItemSpawnEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent

class FallListener(private val plugin: HITWplugin) : Listener {
	private val suppressDrops = setOf(
		Material.SLIME_BLOCK,
		Material.WAXED_WEATHERED_CUT_COPPER,
		Material.WAXED_WEATHERED_CUT_COPPER_SLAB,
		Material.WAXED_WEATHERED_CUT_COPPER_STAIRS,
		Material.IRON_TRAPDOOR,
		Material.BAMBOO_FENCE,
		Material.STICKY_PISTON,
		Material.PISTON_HEAD,
		Material.MOVING_PISTON,
		Material.BLACKSTONE_WALL,
		Material.STONE_BUTTON
	)

	@EventHandler
	fun onMove(event: PlayerMoveEvent) {
		val session = plugin.session
		val floorY = plugin.hitwConfig.originY
		val fall = plugin.hitwConfig.deathFallBlocks
		val below = event.to.y < floorY - fall
		if (!session.running) {
			if (below && session.inPreStartPit(event.to)) {
				session.rescueToSeat(event.player)
			}
			return
		}
		event.player.fallDistance = 0f
		if (session.paused) return
		if (below) {
			if (session.opening) session.rescueToSeat(event.player) else session.eliminate(event.player)
		}
	}

	@EventHandler
	fun onQuit(event: PlayerQuitEvent) {
		plugin.session.releaseSafeFall(event.player)
		if (plugin.session.running) {
			plugin.session.eliminate(event.player, fromQuit = true)
		}
	}

	/** Server-list hardcore still tries to spectate after the respawn click. Hearts come from the login packet. */
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
	fun onHardcoreSpectate(event: PlayerGameModeChangeEvent) {
		if (event.cause != PlayerGameModeChangeEvent.Cause.HARDCORE_DEATH) return
		if (event.newGameMode != GameMode.SPECTATOR) return
		event.isCancelled = true
	}

	@EventHandler
	fun onDeath(event: PlayerDeathEvent) {
		val session = plugin.session
		if (!session.running) return
		event.keepInventory = true
		event.drops.clear()
		event.deathMessage(null)
		if (session.opening) {
			session.rescueToSeat(event.entity)
			return
		}
		session.eliminate(event.entity)
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	fun onRespawn(event: PlayerRespawnEvent) {
		plugin.session.handleRespawn(event)
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onBreak(event: BlockBreakEvent) {
		if (plugin.session.running) event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onPlace(event: BlockPlaceEvent) {
		if (plugin.session.running) event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onBucketEmpty(event: PlayerBucketEmptyEvent) {
		if (plugin.session.running) event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onBucketFill(event: PlayerBucketFillEvent) {
		if (plugin.session.running) event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	fun onInteract(event: PlayerInteractEvent) {
		if (!plugin.session.running) return
		if (event.action == Action.LEFT_CLICK_BLOCK || event.action == Action.RIGHT_CLICK_BLOCK) {
			event.isCancelled = true
		}
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onTrample(event: EntityChangeBlockEvent) {
		if (plugin.session.running) event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onFood(event: FoodLevelChangeEvent) {
		if (!plugin.session.running) return
		val player = event.entity as? Player ?: return
		if (event.foodLevel < player.foodLevel) event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
	fun onDamage(event: EntityDamageEvent) {
		val player = event.entity as? Player ?: return
		if (event.cause == DamageCause.SUFFOCATION && player.world.name == plugin.hitwConfig.worldName) {
			event.isCancelled = true
			return
		}
		if (event.isCancelled || !plugin.session.running) return
		if (event.cause == DamageCause.FALL || event.cause == DamageCause.FLY_INTO_WALL) return
		if (event.cause !in HIT_CAUSES) {
			event.isCancelled = true
			return
		}
		event.isCancelled = true
		if (player.isDead) return
		val attacker = playerAttacker(event)
		if (attacker != null && attacker != player && !OnePunchGlove.owns(plugin, attacker)) return
		if (player.noDamageTicks > player.maximumNoDamageTicks / 2) return
		val from = hitSource(event)
		if (from != null && from != player) {
			val dx = from.location.x - player.location.x
			val dz = from.location.z - player.location.z
			if (dx * dx + dz * dz > 1.0e-4) {
				val strength = if (event.cause == DamageCause.ENTITY_EXPLOSION || event.cause == DamageCause.BLOCK_EXPLOSION) 0.8 else 0.4
				player.knockback(strength, dx, dz)
				player.playHurtAnimation(Math.toDegrees(kotlin.math.atan2(-dx, dz)).toFloat())
			} else {
				player.playHurtAnimation(player.location.yaw)
			}
		} else {
			player.playHurtAnimation(player.location.yaw)
		}
		player.noDamageTicks = player.maximumNoDamageTicks.coerceAtLeast(10)
		val hurt = player.hurtSound ?: org.bukkit.Sound.ENTITY_PLAYER_HURT
		player.world.playSound(player.location, hurt, SoundCategory.PLAYERS, 1.0f, 1.0f)
	}

	private fun playerAttacker(event: EntityDamageEvent): Player? {
		val byEntity = event as? EntityDamageByEntityEvent ?: return null
		val damager = byEntity.damager
		if (damager is Player) return damager
		if (damager is Projectile) return damager.shooter as? Player
		return null
	}

	private fun hitSource(event: EntityDamageEvent): org.bukkit.entity.Entity? {
		val byEntity = event as? EntityDamageByEntityEvent ?: return null
		val damager = byEntity.damager
		return if (damager is Projectile) (damager.shooter as? org.bukkit.entity.Entity) ?: damager else damager
	}

	@EventHandler(priority = EventPriority.LOWEST)
	fun onFallLand(event: EntityDamageEvent) {
		val session = plugin.session
		if (event.cause != DamageCause.FALL && event.cause != DamageCause.FLY_INTO_WALL) return
		if (session.running) {
			event.isCancelled = true
			(event.entity as? Player)?.fallDistance = 0f
			return
		}
		val player = event.entity as? Player ?: return
		if (session.inPreStartPit(player.location)) {
			event.isCancelled = true
			player.fallDistance = 0f
		}
	}

	private companion object {
		val HIT_CAUSES = setOf(
			DamageCause.ENTITY_ATTACK,
			DamageCause.ENTITY_SWEEP_ATTACK,
			DamageCause.PROJECTILE,
			DamageCause.ENTITY_EXPLOSION,
			DamageCause.BLOCK_EXPLOSION,
			DamageCause.THORNS,
			DamageCause.SONIC_BOOM,
		)
	}

	@EventHandler
	fun onItemSpawn(event: ItemSpawnEvent) {
		if (!plugin.session.running) return
		if (event.entity.itemStack.type in suppressDrops) {
			event.isCancelled = true
		}
	}
}
