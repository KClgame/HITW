package kcl.hitw.trap

import org.bukkit.NamespacedKey
import org.bukkit.entity.Entity
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

object TrapMarks {
	private fun idKey(plugin: Plugin) = NamespacedKey(plugin, "trap_entity")
	private fun aiKey(plugin: Plugin) = NamespacedKey(plugin, "trap_ai")

	fun tag(plugin: Plugin, entity: Entity, id: TrapId, ai: Boolean) {
		val data = entity.persistentDataContainer
		data.set(idKey(plugin), PersistentDataType.STRING, id.name)
		data.set(aiKey(plugin), PersistentDataType.BYTE, if (ai) 1 else 0)
	}

	fun kind(plugin: Plugin, entity: Entity): TrapId? {
		val raw = entity.persistentDataContainer.get(idKey(plugin), PersistentDataType.STRING) ?: return null
		return TrapId.entries.find { it.name == raw }
	}

	fun isTrap(plugin: Plugin, entity: Entity): Boolean = kind(plugin, entity) != null

	fun of(plugin: Plugin, entity: Entity, id: TrapId): Boolean = kind(plugin, entity) == id

	fun wantsAi(plugin: Plugin, entity: Entity): Boolean =
		entity.persistentDataContainer.get(aiKey(plugin), PersistentDataType.BYTE) == 1.toByte()
}
