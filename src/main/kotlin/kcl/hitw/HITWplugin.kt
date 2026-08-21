package kcl.hitw

import kcl.hitw.command.HitwCommand
import kcl.hitw.config.HitwConfig
import kcl.hitw.game.GameSession
import kcl.hitw.listener.FallListener
import kcl.hitw.listener.ShapeLockListener
import kcl.hitw.wall.StructureLibrary
import kcl.hitw.wall.WallSpawner
import org.bukkit.plugin.java.JavaPlugin

class HITWplugin : JavaPlugin() {
	lateinit var hitwConfig: HitwConfig
		private set
	lateinit var structures: StructureLibrary
		private set
	lateinit var session: GameSession
		private set

	override fun onEnable() {
		saveDefaultConfig()
		hitwConfig = HitwConfig(this)
		hitwConfig.reload()
		structures = StructureLibrary(this)
		structures.load()
		session = GameSession(this, hitwConfig, WallSpawner(hitwConfig, structures))

		val command = HitwCommand(this)
		getCommand("hitw")?.setExecutor(command)
		getCommand("hitw")?.tabCompleter = command

		server.pluginManager.registerEvents(FallListener(this), this)
		server.pluginManager.registerEvents(ShapeLockListener(this), this)
		logger.info("HITW enabled. Author KCl. https://github.com/KClgame/HITW")
		logger.info("Maps: ${structures.mapIds().ifEmpty { listOf("(none)") }}")
	}

	override fun onDisable() {
		if (this::session.isInitialized) {
			session.stop(announce = false)
		}
	}

	fun reloadHitw() {
		hitwConfig.reload()
		structures.load()
	}
}
