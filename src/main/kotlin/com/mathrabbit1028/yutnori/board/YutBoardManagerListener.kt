package com.mathrabbit1028.yutnori.board

import com.mathrabbit1028.yutnori.YutnoriPlugin
import com.mathrabbit1028.yutnori.state.GameState
import com.mathrabbit1028.yutnori.board.YutBoardManager.applyMove
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Interaction
import org.bukkit.entity.EntityType
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.block.Action
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.bukkit.util.RayTraceResult
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * Handles right-click interactions on BlockDisplay-based yut pieces.
 *
 * Behavior:
 * 1) If the current player's piece display is right-clicked, spawn "option" BlockDisplays (GRAY_WOOL)
 *    on all reachable next tiles (based on resultQueue) and tag them with option metadata.
 * 2) If an option display is right-clicked, apply the move to GameState (including stacking/capture).
 */
class YutBoardManagerListener : Listener {

    companion object {
        private val KEY_DISPLAY_KIND = NamespacedKey(YutnoriPlugin.instance, "yut_display_kind")
        private const val KIND_OPTION = "option"

        private val KEY_OPTION_FROM = NamespacedKey(YutnoriPlugin.instance, "yut_option_from")
        private val KEY_OPTION_TO = NamespacedKey(YutnoriPlugin.instance, "yut_option_to")
        private val KEY_OPTION_PLAYER = NamespacedKey(YutnoriPlugin.instance, "yut_option_player")

        private val KEY_PIECE_TILE = NamespacedKey(YutnoriPlugin.instance, "piece_tile")
        private val KEY_PIECE_COUNT = NamespacedKey(YutnoriPlugin.instance, "piece_count")
    }

    @EventHandler
    fun onInteract(
        e: PlayerInteractEvent
    ) {
        if (e.action != Action.LEFT_CLICK_AIR &&
            e.action != Action.LEFT_CLICK_BLOCK) return

        val player = e.player
        val result: RayTraceResult? = player.world.rayTraceEntities(
            player.eyeLocation,
            player.eyeLocation.direction,
            128.0
        ) { entity ->
            entity is Interaction
        }

        val hitEntity = result?.hitEntity as? Interaction ?: return

        e.isCancelled = true

        if (player.uniqueId.toString() != YutnoriPlugin.instance.getState().playerQueue.firstOrNull()) {
            YutnoriPlugin.instance.logger.info("[YBMListener] Player ${player.uniqueId} attempted to interact but it's not their turn.")
            return
        }

        handleDisplayClick(player.uniqueId.toString(), hitEntity)
    }

    fun handleDisplayClick(
        playerId: String,
        clicked: Interaction,
    ) {
        // 1) If it's an option display: apply move
        val kind = clicked.persistentDataContainer.get(KEY_DISPLAY_KIND, PersistentDataType.STRING)
        YutnoriPlugin.instance.logger.info("[YBMListener] Player $playerId interacted at entity ${clicked.type}, kind=$kind")
        if (kind == KIND_OPTION) {
            handleOptionClick(playerId, clicked)
            return
        }

        // 2) Otherwise, allow only current player's piece displays to open options
        val plugin = YutnoriPlugin.instance
        val state = plugin.getState()

        val fromTile = clicked.persistentDataContainer.get(KEY_PIECE_TILE, PersistentDataType.INTEGER) ?: return

        YutnoriPlugin.instance.logger.info("[YBMListener] Player $playerId clicked piece at tile $fromTile")

        var tos = emptyList<Int>()
    val result = state.resultQueue.firstOrNull() ?: return
        if (fromTile < 0) {
            // outside pieces
            if (result.value <= 0) return
            tos = tos.plus(result.value)
        }
        else {
            // Ensure that this tile actually has current player's piece at top level
            val atTile = state.locations[fromTile] ?: return
            YutnoriPlugin.instance.logger.info("[YBMListener] Tile $fromTile has piece of player ${atTile.first} with count ${atTile.second}")
            if (atTile.first != playerId) return

            tos = YutBoardManager.nextLocations(fromTile, result).distinct()
        }

        YutnoriPlugin.instance.logger.info("[YBMListener] Possible moves from tile $fromTile with result ${result.name}: $tos")

        if (tos.isEmpty()) return
        val board = state.board ?: return
        val world = Bukkit.getWorld(board.worldName) ?: return

        val base = org.bukkit.Location(
            world,
            board.origin.x,
            board.origin.y,
            board.origin.z,
            board.origin.yaw,
            board.origin.pitch
        )
        val scale = board.size.toDouble() / 30.0

        clearOptions(world)

        for (to in tos) {
            spawnOptionDisplay(world, base, scale, fromTile, to, playerId)
        }
    }

    private fun handleOptionClick(
        clickerId: String,
        option: Interaction,
    ) {
        val from = option.persistentDataContainer.get(KEY_OPTION_FROM, PersistentDataType.INTEGER) ?: return
        val to = option.persistentDataContainer.get(KEY_OPTION_TO, PersistentDataType.INTEGER) ?: return
        val playerId = option.persistentDataContainer.get(KEY_OPTION_PLAYER, PersistentDataType.STRING) ?: return

        // only the owning player can click their own options
        if (playerId != clickerId) return

        val plugin = YutnoriPlugin.instance

        YutnoriPlugin.instance.logger.info("[YBMListener] Player $clickerId clicked option from $from to $to")

        plugin.updateState {
            applyMove(this, playerId, from, to)
        }

        clearOptions(option.world)
    }

    private fun spawnOptionDisplay(
        world: org.bukkit.World,
        base: org.bukkit.Location,
        scale: Double,
        from: Int,
        to: Int,
        playerId: String,
    ) {
        val delta = YutBoardManager.boardDelta
        val (dx, dy, dz) = if (to == -1) Triple(30, -5, 0) else (delta.getOrNull(to) ?: return)

        val loc = base.clone().add(
            dx * scale,
            dy * scale,
            dz * scale + 0.9
        )

        val display = world.spawnEntity(loc, EntityType.BLOCK_DISPLAY) as BlockDisplay
        display.block = Bukkit.createBlockData(Material.GRAY_WOOL)
        display.transformation = Transformation(
            Vector3f(-0.25f * scale.toFloat(), -0.25f * scale.toFloat(), 0f),
            Quaternionf(),
            Vector3f(scale.toFloat() * 1.5f, scale.toFloat() * 1.5f, scale.toFloat() * 1.5f),
            Quaternionf()
        )
        display.persistentDataContainer.set(KEY_DISPLAY_KIND, PersistentDataType.STRING, KIND_OPTION)

        val interaction = loc.world.spawnEntity(
            loc.add(-0.25 * scale, -0.25 * scale, 0.0).add(0.75 * scale, 0.0, 0.75 * scale),
            EntityType.INTERACTION
        ) as Interaction
        interaction.interactionWidth = scale.toFloat() * 1.5f
        interaction.interactionHeight = scale.toFloat() * 1.5f
        interaction.persistentDataContainer.set(KEY_DISPLAY_KIND, PersistentDataType.STRING, KIND_OPTION)
        interaction.persistentDataContainer.set(KEY_OPTION_FROM, PersistentDataType.INTEGER, from)
        interaction.persistentDataContainer.set(KEY_OPTION_TO, PersistentDataType.INTEGER, to)
        interaction.persistentDataContainer.set(KEY_OPTION_PLAYER, PersistentDataType.STRING, playerId)
    }

    private fun clearOptions(
        world: org.bukkit.World
    ) {
        val toRemove = world.entities.filter { (it is BlockDisplay || it is Interaction) && it.persistentDataContainer.get(KEY_DISPLAY_KIND, PersistentDataType.STRING) == KIND_OPTION }
        toRemove.forEach { it.remove() }
    }
}
