package com.mathrabbit1028.yutnori.board

import org.bukkit.NamespacedKey
import org.bukkit.persistence.PersistentDataType
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.EntityType
import org.bukkit.util.Transformation
import org.joml.Vector3f
import org.joml.Quaternionf
import org.bukkit.Material
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Interaction
import org.bukkit.entity.TextDisplay
import org.bukkit.entity.Display
import com.mathrabbit1028.yutnori.state.BoardState
import com.mathrabbit1028.yutnori.state.GameState
import com.mathrabbit1028.yutnori.YutnoriPlugin
import com.mathrabbit1028.yutnori.state.YutResult

/**
 * Manager of the "Yutnori board" using Minecraft's Display entities.
 * This includes managing the board and the pieces on it.
 * 
 * Notes:
 * - ONLY one board in existence at a time.
 */
object YutBoardManager {

    // Persistent data keys stored on display entities for later identification
    private val PIECE_TILE = NamespacedKey(YutnoriPlugin.instance, "piece_tile")
    private val PIECE_COUNT = NamespacedKey(YutnoriPlugin.instance, "piece_count")

    /**
     * Relative positions of the Yutnori board tiles.
     * 10 - 09 - 08 - 07 - 06 - 05
     * |                        |
     * 11   25             20   04
     * |       26       21      |
     * 12                       03 
     * |           22           |
     * 13                       02
     * |       23       27      |
     * 14   24             28   01
     * |                        |
     * 15 - 16 - 17 - 18 - 19 - 00
     */
    val boardDelta: Array<Triple<Int, Int, Int>> = arrayOf(
        Triple(30,  0, 0), Triple(30,  6, 0), Triple(30, 12, 0), Triple(30, 18, 0), Triple(30, 24, 0),
        Triple(30, 30, 0), Triple(24, 30, 0), Triple(18, 30, 0), Triple(12, 30, 0), Triple( 6, 30, 0),
        Triple( 0, 30, 0), Triple( 0, 24, 0), Triple( 0, 18, 0), Triple( 0, 12, 0), Triple( 0,  6, 0),
        Triple( 0,  0, 0), Triple( 6,  0, 0), Triple(12,  0, 0), Triple(18,  0, 0), Triple(24,  0, 0),
        Triple(25, 25, 0), Triple(20, 20, 0), Triple(15, 15, 0), Triple(10, 10, 0), Triple( 5,  5, 0),
        Triple( 5, 25, 0), Triple(10, 20, 0), Triple(20, 10, 0), Triple(25,  5, 0)
    )

    private val adjacencyMatrix: Array<Array<Int>> = arrayOf(
        arrayOf(-1), // 0
        arrayOf(2), // 1
        arrayOf(3), // 2
        arrayOf(4), // 3
        arrayOf(5), // 4
        arrayOf(6, 20), // 5
        arrayOf(7), // 6
        arrayOf(8), // 7
        arrayOf(9), // 8
        arrayOf(10), // 9
        arrayOf(11, 25), // 10
        arrayOf(12), // 11
        arrayOf(13), // 12
        arrayOf(14), // 13
        arrayOf(15), // 14
        arrayOf(16), // 15
        arrayOf(17), // 16
        arrayOf(18), // 17
        arrayOf(19), // 18
        arrayOf(0), // 19
        arrayOf(21), // 20
        arrayOf(22), // 21
        arrayOf(23, 27), // 22
        arrayOf(24), // 23
        arrayOf(15), // 24
        arrayOf(26), // 25
        arrayOf(27), // 26
        arrayOf(28), // 27
        arrayOf(0), // 28
    )

    /**
     * Creates a Yut stick item with the given [backProbability].
     * 
     * @param backProbability The probability of getting a back side (0-100).
     * @return The created Yut stick item.
     */
    fun createYutStickItem(
        backProbability: Int
    ): org.bukkit.inventory.ItemStack {
        val item = org.bukkit.inventory.ItemStack(org.bukkit.Material.BAMBOO, 1)
        val meta = item.itemMeta
        meta?.setDisplayName("윷 막대기")
        val lore = listOf(
            "뒷면 확률: $backProbability%",
            "앞면 확률: ${100 - backProbability}%",
        )
        meta?.lore = lore
        meta.persistentDataContainer.set(
            NamespacedKey(YutnoriPlugin.instance, "is_yut"),
            PersistentDataType.BYTE,
            1.toByte()
        )
        meta.persistentDataContainer.set(
            NamespacedKey(YutnoriPlugin.instance, "back_prob"),
            PersistentDataType.INTEGER,
            backProbability
        )
        item.itemMeta = meta
        return item
    }

    /**
     * Renders a Yutnori board using the [boardState].
     * 
     * @param boardState The saved board state to render.
     * @return A message indicating the result of the rendering.
     */
    fun render(
        gameState: GameState?
    ): String {
        if (gameState == null) {
            return "[rendering] No game state available to render."
        }

        val boardState = gameState.board ?: return "[rendering] No board state available to render."
        val world: World? = Bukkit.getWorld(boardState.worldName)
        if (world != null) {
            val loc: Location = org.bukkit.Location(
                world,
                boardState.origin.x,
                boardState.origin.y,
                boardState.origin.z,
                boardState.origin.yaw,
                boardState.origin.pitch
            )
            clearWorld(world);
            renderBoard(world, loc, boardState.size.toDouble() / 30.0)
            val pieces: Map<Int, Pair<Material, Int>> = gameState.locations.entries.associate {
                (k, v) -> k to ((gameState.blocks.get(v.first)?: error("[rendering] The block of player $v is not defined.")) to v.second)
            }
            renderPieces(world, loc, boardState.size.toDouble() / 30.0, pieces)
            renderOutside(world, loc, boardState.size.toDouble() / 30.0, gameState.blocks, gameState.remaining)
            return "[rendering] Board rendered at ${boardState.origin.x}, ${boardState.origin.y}, ${boardState.origin.z} in world ${boardState.worldName}"
        } else {
            return "[rendering] Saved world not found: ${boardState.worldName}"
        }
    }

    private fun clearWorld(
        world: World
    ) {
        val toRemove = world.entities.filter { it is BlockDisplay || it is TextDisplay || it is Interaction }
        toRemove.forEach { it.remove() }
    }

    private fun renderBoard(
        world: World, base: Location, scale: Double
    ) {
        for (i in boardDelta.indices) {
            val (dx, dy, dz) = boardDelta[i]

            val loc = base.clone().add(
                dx * scale,
                dy * scale,
                dz * scale
            )

            val blockType = when (i) {
                22 -> Material.GOLD_BLOCK
                in 20..21, in 23..28 -> Material.QUARTZ_BLOCK
                else -> Material.SMOOTH_STONE
            }

            val display = world.spawnEntity(
                loc,
                EntityType.BLOCK_DISPLAY
            ) as BlockDisplay

            display.block = Bukkit.createBlockData(blockType)
            display.transformation = Transformation(
                Vector3f(-0.5f * scale.toFloat(), -0.5f * scale.toFloat(), 0f),
                Quaternionf(),
                Vector3f(scale.toFloat() * 3f, scale.toFloat() * 3f, 0.3f),
                Quaternionf()
            )
        }

        val backBoardLoc = base.clone().add(0.0, 0.0, -0.2)

        val backBoard = world.spawnEntity(
            backBoardLoc,
            EntityType.BLOCK_DISPLAY
        ) as BlockDisplay

        backBoard.block = Bukkit.createBlockData(Material.STRIPPED_OAK_WOOD)

        backBoard.transformation = Transformation(
            Vector3f(-4f * scale.toFloat(), -4f * scale.toFloat(), 0f),
            Quaternionf(),
            Vector3f(
                40f * scale.toFloat(),
                40f * scale.toFloat(),
                0.2f
            ),
            Quaternionf()
        )
    }

    private fun renderPieces(
        world: World,
        base: Location,
        scale: Double,
        pieces: Map<Int, Pair<Material, Int>>
    ) {
        for ((tileIndex, pair) in pieces) {
            val (material, counts) = pair
            val delta = boardDelta.getOrNull(tileIndex) ?: continue
            val (dx, dy, dz) = delta

            val loc = base.clone().add(
                dx * scale,
                dy * scale,
                dz * scale + 0.5
            )

            val display = world.spawnEntity(
                loc,
                EntityType.BLOCK_DISPLAY
            ) as BlockDisplay

            display.block = Bukkit.createBlockData(material)
            display.transformation = Transformation(
                Vector3f(-0.25f * scale.toFloat(), -0.25f * scale.toFloat(), 0f),
                Quaternionf(),
                Vector3f(scale.toFloat() * 2.5f, scale.toFloat() * 2.5f, scale.toFloat() * 2.5f),
                Quaternionf()
            )

            val interaction = loc.world.spawnEntity(
                loc.add(-0.25 * scale, -0.25 * scale, 0.0).add(1.25 * scale, 0.0, 1.25 * scale),
                EntityType.INTERACTION
            ) as Interaction
            interaction.interactionWidth = scale.toFloat() * 2.5f
            interaction.interactionHeight = scale.toFloat() * 2.5f
            interaction.persistentDataContainer.set(PIECE_TILE, PersistentDataType.INTEGER, tileIndex)
            interaction.persistentDataContainer.set(PIECE_COUNT, PersistentDataType.INTEGER, counts)

            if (counts > 1) {
                YutnoriPlugin.instance.logger.info("Rendering a stack of $counts pieces at tile $tileIndex")

                val text = world.spawnEntity(
                    loc.clone().add(0.0, 0.0, scale * 2.5),
                    EntityType.TEXT_DISPLAY
                ) as TextDisplay

                text.text = counts.toString()
                // Face the camera so it's readable from any direction.
                text.billboard = Display.Billboard.CENTER
                text.isSeeThrough = false
                text.backgroundColor = org.bukkit.Color.fromARGB(0, 0, 0, 0)

                // Prevent distance/coordinate-related culling: make it render from far away and ignore light.
                text.viewRange = 128f
                text.brightness = Display.Brightness(15, 15)


                // roughly scale text with board scale
                text.transformation = Transformation(
                    Vector3f(0f, 0f, 0f),
                    Quaternionf(),
                    Vector3f((scale * 5.0).toFloat(), (scale * 5.0).toFloat(), (scale * 5.0).toFloat()),
                    Quaternionf(),
                )
            }
        }
    }

    private fun renderOutside(
        world : World,
        base : Location,
        scale : Double,
        blocks : Map<String, Material>,
        remaining : Map<String, Int>
    ) {
        var index = 0
        for ((playerId, blockType) in blocks) {
            val remain = remaining.getOrDefault(playerId, 0)

            val rowBase = base.clone().add(
                40.0 * scale,
                index * 5.0 * scale,
                0.0,
            )

            repeat(remain) { i ->
                val loc = rowBase.clone().add(
                    i * 3.0 * scale,
                    0.0,
                    0.0,
                )

                val display = world.spawnEntity(
                    loc,
                    EntityType.BLOCK_DISPLAY
                ) as BlockDisplay

                display.block = Bukkit.createBlockData(blockType)
                display.transformation = Transformation(
                    Vector3f(
                        -0.5f * scale.toFloat(),
                        -0.5f * scale.toFloat(),
                        0f,
                    ),
                    Quaternionf(),
                    Vector3f(
                        scale.toFloat() * 2.5f,
                        scale.toFloat() * 2.5f,
                        scale.toFloat() * 2.5f,
                    ),
                    Quaternionf()
                )

                val interaction = loc.world.spawnEntity(
                    loc.add(-0.5 * scale, -0.5 * scale, 0.0).add(1.25 * scale, 0.0, 1.25 * scale),
                    EntityType.INTERACTION
                ) as Interaction
                interaction.interactionWidth = scale.toFloat() * 2.5f
                interaction.interactionHeight = scale.toFloat() * 2.5f
                interaction.persistentDataContainer.set(PIECE_TILE, PersistentDataType.INTEGER, -1)

            }

            index += 1
        }
    }

    fun nextLocations(
        current: Int,
        result: YutResult,
    ): Array<Int> {
        val acc = linkedSetOf<Int>()
        when (result) {
            YutResult.BACK_DO -> back(current, acc)
            else -> front(current, acc, result.value)
        }
        return acc.toTypedArray()
    }

    private fun front(
        current: Int,
        acc: MutableSet<Int>,
        distance: Int,
        isFirst: Boolean = false
    ) {
        if (current == -1) {
            acc.add(-1)
        } else if (distance == 0) {
            acc.add(current)
        }
        else {
            val nextTiles = adjacencyMatrix.getOrNull(current) ?: arrayOf()
            if (isFirst) {
                for (nextTile in nextTiles) {
                    front(nextTile, acc, distance - 1)
                }
            } else {
                front(nextTiles.first(), acc, distance - 1)
            }
        }
    }

    private fun back(
        current: Int,
        acc: MutableSet<Int>,
    ) {
        if (current == 1) {
            acc.add(0)
            return
        }

        val prev = adjacencyMatrix.indexOfFirst { it.contains(current) }
        if (prev != -1) acc.add(prev)
    }

    fun applyMove(
        state: GameState,
        playerId: String,
        from: Int,
        to: Int
    ): GameState {
        var newRemaining: Map<String, Int> = state.remaining

        val moveCount = state.locations[from]?.let { 
            moving -> moving.second
        } ?: run {
            newRemaining = newRemaining + (playerId to (state.remaining.getOrDefault(playerId, 0) - 1))
            1
        }

        // Remove moving stack from from-tile
        var locations = state.locations - from

        if (to != -1) {
            // Capture / stacking logic
            val dest = locations[to]
            if (dest == null) {
                // empty destination => move
                locations = locations + (to to (playerId to moveCount))
            } else {
                val (destOwner, destCount) = dest
                YutnoriPlugin.instance.logger.info("Destination tile $to has $destCount pieces($playerId) belonging to player $destOwner")
                if (destOwner == playerId) {
                    // stack with own
                    locations = locations + (to to (playerId to (destCount + moveCount)))
                } else {
                    // capture opponent: send their pieces back to remaining
                    newRemaining = newRemaining + (destOwner to (state.remaining.getOrDefault(destOwner, 0) + destCount))
                    locations = (locations - to) + (to to (playerId to moveCount))
                    giveBonus(Bukkit.getPlayer(java.util.UUID.fromString(playerId)) 
                        ?: throw Error("Player not found"), "Capture")
                }
            }
        }

        return state.copy(
            locations = locations,
            remaining = newRemaining,
            playerQueue = state.playerQueue.drop(1),
            resultQueue = state.resultQueue.drop(1),
        )
    }

    fun giveBonus(
        player: org.bukkit.entity.Player,
        type: String,
    ) {
        val probability: Int = if (type == "Mo") {
            0
        } else if (type == "Yut") {
            100
        } else {
            if (Math.random() < 0.5) 0 else 100
        }

        val item = YutBoardManager.createYutStickItem(probability)
        player.inventory.addItem(item)
        player.sendMessage("보너스 윷 막대기 획득! ($type, 뒷면 확률: $probability%)")
    }
}
