package com.mathrabbit1028.yutnori.state

import kotlinx.serialization.Serializable
import org.bukkit.Material

@Serializable
data class BoardState (
    var worldName: String,
    var origin: SerializableLocation,
    var size: Int
)

@Serializable
data class SerializableLocation (
    var x: Double,
    var y: Double,
    var z: Double,
    var yaw: Float = 0f,
    var pitch: Float = 0f
)

@Serializable
enum class YutResult(val value: Int) {
    BACK_DO(-1),
    DO(1),
    GAE(2),
    GEOL(3),
    YUT(4),
    MO(5),
}

@Serializable
data class GameState (
    var board: BoardState? = null,
    var locations: Map<Int, Pair<String, Int>> = emptyMap(),
    var blocks: Map<String, Material> = emptyMap(),
    var remaining: Map<String, Int> = emptyMap(),
    var playerQueue: List<String> = emptyList(),
    var resultQueue: List<YutResult> = emptyList(),
)
