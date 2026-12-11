package kcl.hitw.trap

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import kcl.hitw.item.OnePunchGlove
import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.CrossbowMeta
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.FireworkMeta
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.FireworkEffect

object TrapItems {
	private fun key(plugin: Plugin) = NamespacedKey(plugin, "trap_item")

	fun kind(plugin: Plugin, stack: ItemStack?): TrapId? {
		if (stack == null || stack.type.isAir) return null
		val raw = stack.itemMeta?.persistentDataContainer?.get(key(plugin), PersistentDataType.STRING) ?: return null
		return TrapId.entries.find { it.name == raw }
	}

	fun holds(plugin: Plugin, player: Player, id: TrapId): Boolean {
		if (kind(plugin, player.inventory.itemInMainHand) == id) return true
		if (kind(plugin, player.inventory.itemInOffHand) == id) return true
		return player.inventory.contents.any { kind(plugin, it) == id }
	}

	fun holdsAny(plugin: Plugin, player: Player): Boolean {
		if (kind(plugin, player.inventory.itemInMainHand) != null) return true
		if (kind(plugin, player.inventory.itemInOffHand) != null) return true
		return false
	}

	fun give(player: Player, stack: ItemStack) {
		val leftover = player.inventory.addItem(stack)
		leftover.values.forEach { player.world.dropItem(player.location, it) }
	}

	fun removeOne(plugin: Plugin, player: Player, id: TrapId): Boolean {
		val inventory = player.inventory
		for (index in 0 until inventory.size) {
			val stack = inventory.getItem(index) ?: continue
			if (kind(plugin, stack) != id) continue
			if (stack.amount <= 1) inventory.setItem(index, null) else stack.amount -= 1
			return true
		}
		return false
	}

	fun strip(plugin: Plugin, player: Player, id: TrapId) {
		val inventory = player.inventory
		for (index in 0 until inventory.size) {
			val stack = inventory.getItem(index) ?: continue
			if (kind(plugin, stack) == id) inventory.setItem(index, null)
		}
	}

	fun stripAll(plugin: Plugin, player: Player) {
		val inventory = player.inventory
		for (index in 0 until inventory.size) {
			val stack = inventory.getItem(index) ?: continue
			if (kind(plugin, stack) != null) inventory.setItem(index, null)
		}
	}

	fun snowballs(plugin: Plugin): ItemStack = stack(plugin, TrapId.SNOWBALL_FIGHT, Material.SNOWBALL, 16)

	fun potato(plugin: Plugin): ItemStack {
		val item = stack(plugin, TrapId.HOT_POTATO, Material.BAKED_POTATO, 1)
		val meta = item.itemMeta
		meta.displayName(label("Hot potato"))
		item.itemMeta = meta
		// Drop the food components after meta is applied, or the client still plays the eat animation.
		item.unsetData(DataComponentTypes.FOOD)
		item.unsetData(DataComponentTypes.CONSUMABLE)
		return item
	}

	fun cobwebs(plugin: Plugin): ItemStack = stack(plugin, TrapId.COBWEB, Material.COBWEB, 2)

	fun fishingRod(plugin: Plugin): ItemStack {
		val item = stack(plugin, TrapId.FISHING_ROD, Material.FISHING_ROD, 1)
		val meta = item.itemMeta as Damageable
		meta.setMaxDamage(6)
		meta.damage = 0
		item.itemMeta = meta
		item.setData(DataComponentTypes.MAX_DAMAGE, 6)
		item.setData(DataComponentTypes.DAMAGE, 0)
		return item
	}

	fun leviDart(plugin: Plugin): ItemStack {
		val arrow = ItemStack(Material.TIPPED_ARROW)
		val potion = arrow.itemMeta as PotionMeta
		potion.addCustomEffect(PotionEffect(PotionEffectType.LEVITATION, 60, 0, false, false, true), true)
		potion.color = Color.WHITE
		arrow.itemMeta = potion
		val bow = stack(plugin, TrapId.LEVI_DART, Material.CROSSBOW, 1)
		val meta = bow.itemMeta as CrossbowMeta
		meta.setChargedProjectiles(listOf(arrow))
		val damageable = meta as Damageable
		damageable.setMaxDamage(1)
		damageable.damage = 0
		bow.itemMeta = meta
		return bow
	}

	fun blastOff(plugin: Plugin): ItemStack {
		val rocket = ItemStack(Material.FIREWORK_ROCKET)
		val firework = rocket.itemMeta as FireworkMeta
		firework.displayName(
			Component.text("Blast-Off Rocket", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)
		)
		firework.power = 1
		firework.addEffect(
			FireworkEffect.builder()
				.with(FireworkEffect.Type.BALL)
				.withColor(Color.fromRGB(8421504))
				.build()
		)
		rocket.itemMeta = firework
		val bow = stack(plugin, TrapId.BLAST_OFF, Material.CROSSBOW, 1)
		val meta = bow.itemMeta as CrossbowMeta
		meta.setChargedProjectiles(listOf(rocket))
		val damageable = meta as Damageable
		damageable.setMaxDamage(1)
		damageable.damage = 0
		bow.itemMeta = meta
		return bow
	}

	fun onePunch(plugin: Plugin): ItemStack {
		val item = OnePunchGlove.create(plugin)
		val meta = item.itemMeta
		meta.persistentDataContainer.set(key(plugin), PersistentDataType.STRING, TrapId.ONE_PUNCH.name)
		item.itemMeta = meta
		OnePunchGlove.tint(item)
		return item
	}

	private fun stack(plugin: Plugin, id: TrapId, material: Material, amount: Int): ItemStack {
		val item = ItemStack(material, amount)
		val meta = item.itemMeta
		meta.displayName(label(id.title))
		meta.lore(listOf(Component.text("HITW trap", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)))
		meta.persistentDataContainer.set(key(plugin), PersistentDataType.STRING, id.name)
		item.itemMeta = meta
		return item
	}

	private fun label(text: String): Component =
		Component.text(text, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false)
}
