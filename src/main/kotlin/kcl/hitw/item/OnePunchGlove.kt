package kcl.hitw.item

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

/** Special item that allows a player to punch other players during a match. */
object OnePunchGlove {
	private const val MARK: Byte = 1

	fun create(plugin: Plugin): ItemStack {
		val item = ItemStack(Material.LEATHER)
		val meta = item.itemMeta
		meta.displayName(
			Component.text("One-Punch Glove", NamedTextColor.GOLD)
				.decoration(TextDecoration.ITALIC, false)
		)
		meta.lore(
			listOf(
				Component.text("Lets you punch other players.", NamedTextColor.GRAY)
					.decoration(TextDecoration.ITALIC, false)
			)
		)
		meta.setEnchantmentGlintOverride(true)
		meta.setMaxStackSize(1)
		meta.persistentDataContainer.set(key(plugin), PersistentDataType.BYTE, MARK)
		item.itemMeta = meta
		return item
	}

	fun owns(plugin: Plugin, player: Player): Boolean {
		if (isGlove(plugin, player.inventory.itemInOffHand)) return true
		return player.inventory.contents.any { isGlove(plugin, it) }
	}

	private fun isGlove(plugin: Plugin, stack: ItemStack?): Boolean {
		if (stack == null || stack.type.isAir) return false
		val mark = stack.itemMeta.persistentDataContainer.get(key(plugin), PersistentDataType.BYTE)
		return mark == MARK
	}

	private fun key(plugin: Plugin) = NamespacedKey(plugin, "one_punch_glove")
}
