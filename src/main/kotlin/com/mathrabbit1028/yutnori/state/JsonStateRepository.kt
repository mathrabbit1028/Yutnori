package com.mathrabbit1028.yutnori.state

import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

class JsonStateRepository(
    private val dataFolder: Path,
    private val fileName: String = "state.json"
) {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val stateFile: Path
        get() = dataFolder.resolve(fileName)

    fun load(): GameState {
        if (!Files.exists(stateFile)) return GameState()
        val content = Files.readString(stateFile, StandardCharsets.UTF_8)
        if (content.isBlank()) return GameState()
        return json.decodeFromString(GameState.serializer(), content)
    }

    fun save(state: GameState) {
        Files.createDirectories(dataFolder)
        val content = json.encodeToString(GameState.serializer(), state)
        Files.writeString(stateFile, content, StandardCharsets.UTF_8)
    }
}
