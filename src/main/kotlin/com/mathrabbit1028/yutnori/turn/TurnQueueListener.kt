package com.mathrabbit1028.yutnori.turn

import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.Plugin
import com.mathrabbit1028.yutnori.YutnoriPlugin

class TurnQueueListener : Listener {
    @EventHandler
    fun onPlayerJoin(e: PlayerJoinEvent) {
        TurnQueueSidebar.updateAll(YutnoriPlugin.instance.getState())
    }
}