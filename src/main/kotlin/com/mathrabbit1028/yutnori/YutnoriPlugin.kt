package com.mathrabbit1028.yutnori

import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.inventory.InventoryHolder
import com.mathrabbit1028.yutnori.board.YutBoardManager
import com.mathrabbit1028.yutnori.board.YutBoardManagerListener
import com.mathrabbit1028.yutnori.gui.ThrowGui
import com.mathrabbit1028.yutnori.gui.ThrowGuiListener
import com.mathrabbit1028.yutnori.state.BoardState
import com.mathrabbit1028.yutnori.state.GameState
import com.mathrabbit1028.yutnori.state.JsonStateRepository
import com.mathrabbit1028.yutnori.state.SerializableLocation
import com.mathrabbit1028.yutnori.turn.TurnQueueSidebar
import com.mathrabbit1028.yutnori.turn.TurnTimerManager
import com.mathrabbit1028.yutnori.turn.TurnQueueListener

class YutnoriPlugin : JavaPlugin() {

    companion object {
        lateinit var instance: YutnoriPlugin
            private set
    }
    private lateinit var repo: JsonStateRepository
    private var state: GameState = GameState()

    /**
     * When the current front-of-queue player's 30s turn timer started.
     * Null means there is no active timed turn.
     */
    @Volatile
    var turnStartedAtMillis: Long? = null

    /**
     * Thread-safe accessor/updater for GameState.
     * Prefer using these instead of reflectively touching the private `state` field.
     */
    @Synchronized
    fun getState(): GameState = state

    @Synchronized
    fun setState(newState: GameState) {
        state = newState
        // update any views / rendered boards after a change
        YutBoardManager.render(state)
        TurnQueueSidebar.updateAll(state)
    }

    /**
     * Convenience updater that applies a transform to the current state atomically.
     */
    @Synchronized
    fun updateState(transform: GameState.() -> GameState) {
        state = state.transform()
        YutBoardManager.render(state)
        TurnQueueSidebar.updateAll(state)
    }

    override fun onEnable() {
        instance = this

        logger.info("YutnoriPlugin enabled (v${description.version})")

        server.pluginManager.registerEvents(ThrowGuiListener(), this)
        server.pluginManager.registerEvents(YutBoardManagerListener(), this)
        server.pluginManager.registerEvents(TurnQueueListener(), this)

        repo = JsonStateRepository(dataFolder.toPath())
        state = runCatching { repo.load() }
            .onFailure { logger.warning("Failed to load state.json: ${it.message}") }
            .getOrDefault(GameState())

        logger.info(YutBoardManager.render(state))

        // Start sidebar + turn timer loop
        TurnQueueSidebar.updateAll(state)
        TurnTimerManager.restart(this)
    }

    override fun onDisable() {
        // Persist latest state on shutdown
        runCatching { repo.save(state) }
            .onFailure { logger.warning("Failed to save state.json: ${it.message}") }
            .onSuccess { logger.info("Successfully saved state.json") }
        logger.info("YutnoriPlugin disabled")
    }

    override fun onCommand(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>
    ): Boolean {
        if (command.name.equals("yut", ignoreCase = true)) {
            val sub = args.firstOrNull()?.lowercase()

            if (sub == "board") {
                val player = sender as? org.bukkit.entity.Player
                if (player == null) {
                    sender.sendMessage("This command can only be used by a player: /yut board")
                    return true
                }

                // Update state (store only data; entities are re-spawned on load)
                val origin = player.location.block.location.add(0.5, 0.5, 0.5)
                state = state.copy(
                    board = BoardState(
                        worldName = origin.world!!.name,
                        origin = SerializableLocation(origin.x, origin.y, origin.z, 0.0f, 0.0f),
                        size = 5
                    )
                )
                YutBoardManager.render(state)

                sender.sendMessage("Spawned yut board near you.")
                return true
            }

            if (sub == "save") {
                runCatching { repo.save(state) }
                    .onSuccess { sender.sendMessage("Saved state to state.json") }
                    .onFailure { sender.sendMessage("Failed to save: ${it.message}") }
                return true
            }

            if (sub == "load") {
                state = runCatching { repo.load() }
                    .onFailure { sender.sendMessage("Failed to load: ${it.message}") }
                    .getOrDefault(state)

                sender.sendMessage(YutBoardManager.render(state))
                return true
            }

            if (sub == "setpiece") {
                val player = sender as? org.bukkit.entity.Player
                if (player == null) {
                    sender.sendMessage("This command can only be used by a player: /yut setpiece")
                    return true
                }
                args.getOrNull(1)?.let { blockTypeStr ->
                    val blockType = runCatching {
                        org.bukkit.Material.valueOf(blockTypeStr.uppercase())
                    }.getOrNull()
                    if (blockType == null) {
                        sender.sendMessage("Invalid block type: $blockTypeStr")
                        return true
                    }
                    state = state.copy(
                        blocks = state.blocks + (player.uniqueId.toString() to blockType)
                    )
                    sender.sendMessage("Set your piece: $blockTypeStr")
                } ?: run {
                    sender.sendMessage("Usage: /yut setpiece <block_type>")
                }
                YutBoardManager.render(state)
                return true
            }

            if (sub == "remove") {
                val player = sender as? org.bukkit.entity.Player
                if (player == null) {
                    sender.sendMessage("This command can only be used by a player: /yut remove")
                    return true
                }
                state = state.copy(
                    blocks = state.blocks - player.uniqueId.toString(),
                    remaining = state.remaining - player.uniqueId.toString(),
                    locations = state.locations.filterValues { it.first != player.uniqueId.toString() },
                )
                sender.sendMessage("Removed you from the game.")
                YutBoardManager.render(state)
                return true
            }

            if (sub == "start") {
                if (state.blocks.isEmpty()) {
                    sender.sendMessage("No players have joined the game yet. Use /yut setpiece first.")
                    return true
                }
                state = state.copy(
                    remaining = state.blocks.keys.associateWith { 4 },
                    locations = emptyMap(),
                    playerQueue = emptyList(),
                    resultQueue = emptyList(),
                )
                YutBoardManager.render(state)
                return true
            }

            if (sub == "skip") {
                if (state.playerQueue.isEmpty()) {
                    sender.sendMessage("This command can only be used by a player: /yut skip")
                    return true
                }
                state = state.copy(
                    playerQueue = state.playerQueue.drop(1),
                    resultQueue = state.resultQueue.drop(1)
                )
                TurnTimerManager.restart(this)
                sender.sendMessage("Skipped one queue.")
                return true
            }

            if (sub == "give") {
                val player = sender as? org.bukkit.entity.Player
                if (player == null) {
                    sender.sendMessage("This command can only be used by a player: /yut give")
                    return true
                }

                val probability: Int = args.getOrNull(1)
                    ?.toIntOrNull()
                    ?.takeIf { it in 0..100 }
                    ?: 50

                val item = YutBoardManager.createYutStickItem(probability)
                item.amount = args.getOrNull(2)?.let { it.toIntOrNull() ?: 1 } ?: 1
                player.inventory.addItem(item)
                sender.sendMessage("Given Yut sticks to your inventory with $probability% chance of 'front'.")
                return true
            }

            if (sub == "throw") {
                val player = sender as? org.bukkit.entity.Player
                if (player == null) {
                    sender.sendMessage("This command can only be used by a player: /yut throw")
                    return true
                }

                state.playerQueue.forEach { playerId ->
                    if (playerId == player.uniqueId.toString()) {
                        sender.sendMessage("You have already throwing sticks in the queue.")
                        return true
                    }
                }

                state.remaining.get(player.uniqueId.toString())?.let { remaining ->
                    if (remaining <= 0) {
                        if (state.locations.values.none { it.first == player.uniqueId.toString() }) {
                            sender.sendMessage("You have no remaining pieces to move.")
                            return true
                        }
                    }
                } ?: run {
                    sender.sendMessage("You are not part of the game. Use /yut setpiece first.")
                    return true
                }
                
                ThrowGui.open(player)
                return true
            }

            sender.sendMessage("Yutnori plugin is alive. Try: /yut board")
            return true
        }
        return false
    }
}
