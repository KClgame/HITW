package kcl.hitw.listener

import kcl.hitw.HITWplugin
import org.bukkit.Material
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.attribute.Attribute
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
		if (!session.running) return
		event.player.fallDistance = 0f
		if (session.paused) return
		val floorY = plugin.hitwConfig.originY
		val fall = plugin.hitwConfig.deathFallBlocks
		if (event.to.y < floorY - fall) {
			session.eliminate(event.player)
		}
	}

	@EventHandler
	fun onQuit(event: PlayerQuitEvent) {
		if (plugin.session.running) {
			plugin.session.eliminate(event.player, fromQuit = true)
		}
	}

	@EventHandler
	fun onDeath(event: PlayerDeathEvent) {
		if (!plugin.session.running) return
		event.keepInventory = true
		event.drops.clear()
		event.deathMessage(null)
		plugin.session.eliminate(event.entity)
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
		if (plugin.session.running) event.isCancelled = true
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onDamageByEntity(event: EntityDamageByEntityEvent) {
		if (!plugin.session.running) return
		val victim = event.entity as? Player ?: return
		val attacker = pvpAttacker(event) ?: return
		if (attacker.uniqueId == victim.uniqueId) return
		event.isCancelled = true
		attacker.playSound(attacker.location, "minecraft:entity.player.attack.nodamage", SoundCategory.PLAYERS, 1.0f, 1.0f)
	}

	@EventHandler(priority = EventPriority.LOWEST)
	fun onFallLand(event: EntityDamageEvent) {
		if (!plugin.session.running) return
		if (event.cause != DamageCause.FALL && event.cause != DamageCause.FLY_INTO_WALL) return
		event.isCancelled = true
		(event.entity as? Player)?.fallDistance = 0f
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	fun onDamage(event: EntityDamageEvent) {
		if (!plugin.session.running) return
		val player = event.entity as? Player ?: return
		when (event.cause) {
			DamageCause.ENTITY_ATTACK,
			DamageCause.ENTITY_SWEEP_ATTACK,
			DamageCause.PROJECTILE,
			DamageCause.ENTITY_EXPLOSION,
			DamageCause.BLOCK_EXPLOSION -> {
				plugin.server.scheduler.runTask(plugin, Runnable {
					if (!player.isOnline || player.isDead) return@Runnable
					val max = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
					player.health = max
				})
			}
			else -> event.isCancelled = true
		}
	}

	private fun pvpAttacker(event: EntityDamageByEntityEvent): Player? {
		val damager = event.damager
		if (damager is Player) return damager
		if (damager is Projectile) {
			return damager.shooter as? Player
		}
		return null
	}

	@EventHandler
	fun onItemSpawn(event: ItemSpawnEvent) {
		if (!plugin.session.running) return
		if (event.entity.itemStack.type in suppressDrops) {
			event.isCancelled = true
		}
	}
}
