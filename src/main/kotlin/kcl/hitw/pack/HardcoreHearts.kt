package kcl.hitw.pack

import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelOutboundHandlerAdapter
import io.netty.channel.ChannelPromise
import io.papermc.paper.connection.PlayerConfigurationConnection
import io.papermc.paper.event.connection.configuration.PlayerConnectionInitialConfigureEvent
import io.papermc.paper.event.connection.configuration.PlayerConnectionReconfigureEvent
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import java.lang.reflect.Field
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Rewrites the play-login packet so the client draws hardcore hearts.
 * The world difficulty and the world hardcore flag are left alone.
 * Paper 26.2 keeps that boolean on [ClientboundLoginPacket], not on spawn info.
 */
class HardcoreHearts : Listener {
	@EventHandler
	fun onConfigure(event: PlayerConnectionInitialConfigureEvent) {
		install(event.connection)
	}

	@EventHandler
	fun onReconfigure(event: PlayerConnectionReconfigureEvent) {
		install(event.connection)
	}

	private fun install(connection: PlayerConfigurationConnection) {
		try {
			val channel = channel(connection) ?: return
			channel.eventLoop().execute {
				try {
					val pipeline = channel.pipeline()
					if (pipeline.get(HANDLER) != null) return@execute
					// One instance per channel. Netty rejects a shared handler.
					pipeline.addLast(HANDLER, Rewriter())
				} catch (error: Exception) {
					report(error)
				}
			}
		} catch (error: Exception) {
			report(error)
		}
	}

	private fun channel(connection: PlayerConfigurationConnection): io.netty.channel.Channel? {
		val listener = field(connection.javaClass, "packetListener").get(connection)
		val network = field(listener.javaClass, "connection").get(listener)
		return field(network.javaClass, "channel").get(network) as? io.netty.channel.Channel
	}

	private fun field(start: Class<*>, name: String): Field {
		var type: Class<*>? = start
		while (type != null) {
			try {
				return type.getDeclaredField(name).apply { isAccessible = true }
			} catch (_: NoSuchFieldException) {
				type = type.superclass
			}
		}
		throw NoSuchFieldException("$name on $start")
	}

	private fun report(error: Throwable) {
		if (!reported.compareAndSet(false, true)) return
		Bukkit.getLogger().warning("[HITW] Hardcore hearts were not applied: ${error.message ?: error.javaClass.simpleName}")
	}

	private class Rewriter : ChannelOutboundHandlerAdapter() {
		override fun write(ctx: ChannelHandlerContext, msg: Any, promise: ChannelPromise) {
			ctx.write(rewrite(msg), promise)
		}

		private fun rewrite(msg: Any): Any {
			if (msg.javaClass.name != LOGIN_PACKET) return msg
			return try {
				withHardcore(msg)
			} catch (_: Exception) {
				msg
			}
		}

		private fun withHardcore(packet: Any): Any {
			val type = packet.javaClass
			if (type.getMethod("hardcore").invoke(packet) == true) return packet
			val ctor = type.constructors.single()
			return ctor.newInstance(
				type.getMethod("playerId").invoke(packet),
				true,
				type.getMethod("levels").invoke(packet),
				type.getMethod("maxPlayers").invoke(packet),
				type.getMethod("chunkRadius").invoke(packet),
				type.getMethod("simulationDistance").invoke(packet),
				type.getMethod("reducedDebugInfo").invoke(packet),
				type.getMethod("showDeathScreen").invoke(packet),
				type.getMethod("doLimitedCrafting").invoke(packet),
				type.getMethod("commonPlayerSpawnInfo").invoke(packet),
				type.getMethod("onlineMode").invoke(packet),
				type.getMethod("enforcesSecureChat").invoke(packet),
			)
		}
	}

	private companion object {
		const val HANDLER = "hitw_hardcore_hearts"
		const val LOGIN_PACKET = "net.minecraft.network.protocol.game.ClientboundLoginPacket"
		val reported = AtomicBoolean()
	}
}
