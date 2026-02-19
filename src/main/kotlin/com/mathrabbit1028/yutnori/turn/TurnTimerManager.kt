package com.mathrabbit1028.yutnori.turn

import com.mathrabbit1028.yutnori.YutnoriPlugin
import com.mathrabbit1028.yutnori.board.YutBoardManager
import com.mathrabbit1028.yutnori.state.GameState
import com.mathrabbit1028.yutnori.state.SerializableLocation
import com.mathrabbit1028.yutnori.state.YutResult
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask
import kotlin.random.Random

object TurnTimerManager {

    private var task: BukkitTask? = null

    fun restart(plugin: YutnoriPlugin) {
        task?.cancel()
        task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            tick(plugin)
        }, 20L, 20L) // 1s
    }

    private fun tick(plugin: YutnoriPlugin) {
        val state = plugin.getState()

        val currentPlayerId = state.playerQueue.firstOrNull() ?: return
        val currentResult = state.resultQueue.firstOrNull() ?: return

        // Player might be offline; timeout/auto-move should still advance the queue.
        val player = Bukkit.getPlayer(java.util.UUID.fromString(currentPlayerId))

        val now = System.currentTimeMillis()
        val startedAt = plugin.turnStartedAtMillis ?: run {
            plugin.turnStartedAtMillis = now
            if (player != null) teleportToBoard(player, state)
            TurnQueueSidebar.updateAll(state, "(30s)")
            return
        }

        val elapsed = (now - startedAt) / 1000
        val remaining = 30 - elapsed

        TurnQueueSidebar.updateAll(state, "(${remaining}s)")

        if (remaining <= 0) {
            plugin.logger.info("[turn] timeout: auto-moving for $currentPlayerId result=$currentResult")
            autoMove(plugin, currentPlayerId, currentResult)
            plugin.turnStartedAtMillis = null
        }
    }

    private fun teleportToBoard(player: Player, state: GameState) {
        val board = state.board ?: return
        val world = Bukkit.getWorld(board.worldName) ?: return
        val o: SerializableLocation = board.origin
        val loc = org.bukkit.Location(
            world,
            o.x + board.size.toFloat() / 2,
            o.y,
            o.z + board.size.toFloat(),
            if (o.yaw > 0) o.yaw - 180 else o.yaw + 180,
            o.pitch,
        )
        player.teleport(loc)
    }

    private fun autoMove(plugin: YutnoriPlugin, playerId: String, result: YutResult) {
        val state = plugin.getState()

        // Determine candidate pieces: outside (-1) if any remaining pieces, plus all on-board tiles owned by player.
        val ownedTiles = state.locations
            .filterValues { it.first == playerId }
            .keys
            .toList()

        val hasOutside = (state.remaining[playerId] ?: 0) > 0

        val from: Int = if (result == YutResult.BACK_DO && ownedTiles.isNotEmpty()) {
            // For BACK_DO: must choose an on-board piece if any exist.
            ownedTiles.random()
        } else {
            val candidates = mutableListOf<Int>()
            if (hasOutside) candidates.add(-1)
            candidates.addAll(ownedTiles)
            if (candidates.isEmpty()) return
            candidates.random()
        }

        val tos: List<Int> = if (from == -1) {
            if (result.value <= 0) return
            listOf(result.value) // current listener logic expects this
        } else {
            YutBoardManager.nextLocations(from, result).toList().distinct()
        }
        if (tos.isEmpty()) return
        val to = tos.random()

        plugin.updateState { YutBoardManager.applyMove(this, playerId, from, to) }
    }
}
