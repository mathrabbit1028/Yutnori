package com.mathrabbit1028.yutnori.gui

import com.mathrabbit1028.yutnori.YutnoriPlugin
import com.mathrabbit1028.yutnori.state.SerializableLocation
import com.mathrabbit1028.yutnori.state.YutResult
import com.mathrabbit1028.yutnori.board.YutBoardManager.giveBonus
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.ItemStack

class ThrowGuiListener : Listener {

    // Added: track players who just pressed the throw button
    companion object {
        private val recentlyThrew = mutableSetOf<java.util.UUID>()
    }

    @EventHandler
    fun onClick(e: InventoryClickEvent) {
        val holder = e.inventory.holder
        if (holder !is ThrowGui.Holder) return

        // 기본적으로 전부 막고, 허용 슬롯만 조건부로 통과
        val raw = e.rawSlot
        val topSize = e.view.topInventory.size

        val clickedTop = raw in 0 until topSize
        if (!clickedTop) {
            // 플레이어 인벤토리 쪽 클릭은 허용
            // if (e.isShiftClick) e.isCancelled = true // shift-click으로 위로 보내는 것 차단 여부
            return
        }

        // 위(=GUI) 인벤토리
        // 1) 던지기 버튼 처리
        if (raw == 16) {
            e.isCancelled = true
            if (!ThrowGui.isThrowButton(e.currentItem)) return

            val dist = ThrowGui.getDistributionIfReady(e.inventory)
            if (dist == null) {
                e.whoClicked.sendMessage("윷 4개를 먼저 넣으세요.")
                return
            }

            val result: YutResult = ThrowGui.sampleThrow(dist)
            if (result == YutResult.MO) {
                giveBonus(e.whoClicked as org.bukkit.entity.Player, "Mo")
            } else if (result == YutResult.YUT) {
                giveBonus(e.whoClicked as org.bukkit.entity.Player, "Yut")
            }
            e.whoClicked.sendMessage("결과: $result")

            // mark the player so that the following InventoryCloseEvent (if fired) is identified
            val p = e.whoClicked as? org.bukkit.entity.Player
            p?.let {
                recentlyThrew.add(it.uniqueId)
                // safety: clear the flag after a short delay in case close doesn't happen immediately
                // e.whoClicked.server.scheduler.runTaskLater(ThrowGuiPlugin.instanceOrNull() ?: return, Runnable {
                //     recentlyThrew.remove(it.uniqueId)
                // }, 5L)
            }

            // 보드 위치로 텔레포트 (board origin)
            val plugin = ThrowGuiPlugin.instanceOrNull() ?: return

            plugin.updateState {
                // val pid = p?.uniqueId?.toString() ?: return@updateState this
                copy(
                    playerQueue = playerQueue + p!!.uniqueId.toString(),
                    resultQueue = resultQueue + result
                )
            }

            // The timed turn (and teleport) should begin when the player reaches the head of the queue.
            // Reset timer so the scheduler can start it immediately if this player is at the front.
            plugin.turnStartedAtMillis = null

            return
        }

        // 2) 입력 슬롯만 허용, 나머지는 전부 막기
        if (raw !in ThrowGui.YUT_INPUT_SLOTS) {
            e.isCancelled = true
            return
        }

        // 입력 슬롯(10,12,13,14): 윷 스틱만 허용
        // - 커서로 올려놓기
        val cursor = e.cursor

        // 숫자키 핫바 스왑은 복잡도가 커서 일단 막기
        if (e.click.name.contains("NUMBER_KEY") || e.hotbarButton != -1) {
            e.isCancelled = true
            return
        }

        // 더블클릭(같은 아이템 모으기)은 전체 GUI가 흔들릴 수 있어 막기
        if (e.click.name == "DOUBLE_CLICK") {
            e.isCancelled = true
            return
        }

        // 반환/픽업(빈 커서) 등은 허용
        val isPlacing = !cursor.type.isAir
        if (isPlacing && !ThrowGui.isYutStick(cursor)) {
            e.isCancelled = true
            return
        }

        // 여기까지 통과하면 기본 동작(배치/회수)을 허용
        // 단, 클릭 이후 확률 갱신을 위해 한 틱 뒤에 리프레시
        e.isCancelled = false
        val inv = e.inventory
        e.whoClicked.server.scheduler.runTask(ThrowGuiPlugin.instanceOrNull() ?: return, Runnable {
            ThrowGui.refreshProbabilities(inv)
        })
    }

    @EventHandler
    fun onDrag(e: InventoryDragEvent) {
        val holder = e.inventory.holder
        if (holder !is ThrowGui.Holder) return

        // 드래그로 건드리는 슬롯 중 top 영역이 하나라도 있으면 검증
        val topSize = e.view.topInventory.size
        val topSlots = e.rawSlots.filter { it in 0 until topSize }
        if (topSlots.isEmpty()) return

        // 탑 슬롯이 입력슬롯 이외면 차단
        if (topSlots.any { it !in ThrowGui.YUT_INPUT_SLOTS }) {
            e.isCancelled = true
            return
        }

        // 입력슬롯이라도 윷이 아니면 차단
        if (!ThrowGui.isYutStick(e.oldCursor)) {
            e.isCancelled = true
            return
        }

        // 허용된 드래그. 드래그 적용 뒤 한 틱 뒤 갱신
        val inv = e.inventory
        e.whoClicked.server.scheduler.runTask(ThrowGuiPlugin.instanceOrNull() ?: return, Runnable {
            ThrowGui.refreshProbabilities(inv)
        })
    }

    @EventHandler
    fun onClose(e: InventoryCloseEvent) {
        val holder = e.inventory.holder
        if (holder !is ThrowGui.Holder) return

        val player = e.player as? org.bukkit.entity.Player ?: return

        // 윷 돌려주기
        val leftovers = mutableListOf<ItemStack>()
        for (slot in ThrowGui.YUT_INPUT_SLOTS) {
            val item = e.inventory.getItem(slot)
            if (item != null && !item.type.isAir) {
                if (recentlyThrew.contains(player.uniqueId)) {
                    // 한 개씩 사용
                    item.amount = item.amount - 1
                }
                leftovers.add(item)
                e.inventory.setItem(slot, org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR))
            }
        }

        if (leftovers.isNotEmpty()) {
            val notFit = player.inventory.addItem(*leftovers.toTypedArray())
            // 인벤토리 꽉 차면 바닥에 드롭
            if (notFit.isNotEmpty()) {
                notFit.values.forEach { player.world.dropItemNaturally(player.location, it) }
            }
        }

        recentlyThrew.remove(player.uniqueId)
    }

}

/**
 * 순환 의존을 피하려고 plugin instance 접근을 작게 분리.
 */
private object ThrowGuiPlugin {
    fun instanceOrNull() = runCatching {
        com.mathrabbit1028.yutnori.YutnoriPlugin.instance
    }.getOrNull()
}
