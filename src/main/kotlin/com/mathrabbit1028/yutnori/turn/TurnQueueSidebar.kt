package com.mathrabbit1028.yutnori.turn

import com.mathrabbit1028.yutnori.YutnoriPlugin
import com.mathrabbit1028.yutnori.state.GameState
import org.bukkit.Bukkit
import org.bukkit.ChatColor
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard

/**
 * Renders the current player/result queue to a sidebar scoreboard.
 *
 * Note: This uses a dedicated scoreboard so it won't fight with the main scoreboard.
 */
object TurnQueueSidebar {

    private const val OBJECTIVE_NAME = "yut_queue"

    private fun scoreboard(): Scoreboard = Bukkit.getScoreboardManager().newScoreboard

    fun updateAll(state: GameState, titleSuffix: String? = null) {
        val board = scoreboard()
        val obj = objective(board)

        val pairs = state.playerQueue.toList().zip(state.resultQueue.toList())

        // Clear old lines (fresh scoreboard each time)
        val title = if (titleSuffix.isNullOrBlank()) "Yut Queue" else "Yut Queue $titleSuffix"
        obj.displayName(title)

        val max = 15
        val shown = pairs.take(max)

        // Scoreboard lines must be unique.
        // We'll append an invisible color reset code with the index.
        shown.forEachIndexed { idx, (playerId, result) ->
            val name = Bukkit.getPlayer(java.util.UUID.fromString(playerId))?.name ?: playerId.take(8)
            val line = "${idx + 1}. $name : ${result.name}" + ChatColor.values()[idx % ChatColor.values().size]
            obj.getScore(line).score = max - idx
        }

        // Apply to all online players
        Bukkit.getOnlinePlayers().forEach { it.scoreboard = board }
    }

    private fun objective(board: Scoreboard): Objective {
        val existing = board.getObjective(OBJECTIVE_NAME)
        if (existing != null) return existing

        val obj = board.registerNewObjective(OBJECTIVE_NAME, "dummy", "Yut Queue")
        obj.displaySlot = DisplaySlot.SIDEBAR
        return obj
    }

    private fun Objective.displayName(name: String) {
        // Spigot API still uses String here
        this.displayName = name
    }
}
