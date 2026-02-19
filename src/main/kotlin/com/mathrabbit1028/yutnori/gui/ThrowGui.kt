package com.mathrabbit1028.yutnori.gui

import com.mathrabbit1028.yutnori.YutnoriPlugin
import com.mathrabbit1028.yutnori.state.YutResult
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import kotlin.math.pow
import kotlin.math.log

object ThrowGui {
    private val title = "윷 선택하기"

    val YUT_INPUT_SLOTS: Set<Int> = setOf(10, 12, 13, 14)

    // 버튼/표시 슬롯 (현재 레이아웃 기준)
    private const val THROW_BUTTON_SLOT = 16

    private val KEY_IS_YUT = NamespacedKey(YutnoriPlugin.instance, "is_yut")
    private val KEY_BACK_PROB = NamespacedKey(YutnoriPlugin.instance, "back_prob")

    private val KEY_GUI_ACTION = NamespacedKey(YutnoriPlugin.instance, "throw_gui_action")
    private const val ACTION_THROW = "throw"

    class Holder : InventoryHolder {
        private var inv: Inventory? = null
        override fun getInventory(): Inventory = inv
            ?: error("Inventory not initialized. Use ThrowGui.create()")
        fun bind(inventory: Inventory) {
            this.inv = inventory
        }
    }

    /**
     * - - - - - - - - -
     * - | - | | | - 던지기 -
     * - - - - - - - - -
     * - 뒷도 - 도 개 걸 윷 모 -
     * - 확률표시~~~~~~~~~~~ -
     * - - - - - - - - -
     */
    fun create(
        // nothing
    ): Inventory {
        val holder = Holder()
        val inv = Bukkit.createInventory(holder, 54, title)
        holder.bind(inv)

        val border = ItemStack(Material.GRAY_STAINED_GLASS_PANE).apply {
            itemMeta = itemMeta?.also { it.setDisplayName(" ") }
        }
        for (slot in 0..53) inv.setItem(slot, border)

        for (slot in YUT_INPUT_SLOTS) inv.setItem(slot, ItemStack(Material.AIR))

        inv.setItem(THROW_BUTTON_SLOT, actionItem(Material.SNOWBALL, "던지기", ACTION_THROW))

        val results = listOf(
            "뒷도" to 1,
            "도" to 3,
            "개" to 4,
            "걸" to 5,
            "윷" to 6,
            "모" to 7
        )
        results.forEach { (label, pos) ->
            inv.setItem(27 + pos, textItem(Material.OAK_SIGN, label))
            inv.setItem(36 + pos, probabilityItem(label, null))
        }
        refreshProbabilities(inv)
        return inv
    }

    fun open(
        player: Player
    ) {
        player.openInventory(create())
    }

    private fun textItem(
        material: Material, 
        name: String, 
        lore: List<String> = emptyList(),
    ): ItemStack {
        val item = ItemStack(material)
        item.itemMeta = item.itemMeta?.also {
            it.setDisplayName(name)
            if (lore.isNotEmpty()) it.lore = lore
        }
        return item
    }

    private fun probabilityItem(
        label: String, 
        probability: Double?
    ): ItemStack {
        val line = if (probability == null) "(윷 4개 필요)" else formatPercent(probability)
        return textItem(
            Material.PAPER,
            "${label} 나올 확률: $line",
        )
    }

    private fun actionItem(
        material: Material, 
        name: String, 
        action: String,
    ): ItemStack {
        val item = ItemStack(material)
        val meta = item.itemMeta
        meta?.setDisplayName(name)
        meta?.persistentDataContainer?.set(KEY_GUI_ACTION, PersistentDataType.STRING, action)
        item.itemMeta = meta
        return item
    }

    fun isThrowButton(
        item: ItemStack?,
    ): Boolean {
        if (item == null || item.type.isAir) return false
        val meta = item.itemMeta ?: return false
        return meta.persistentDataContainer.get(KEY_GUI_ACTION, PersistentDataType.STRING) == ACTION_THROW
    }

    fun isYutStick(
        item: ItemStack?,
    ): Boolean {
        if (item == null || item.type.isAir) return false
        val meta = item.itemMeta ?: return false
        return meta.persistentDataContainer.has(KEY_IS_YUT, PersistentDataType.BYTE)
    }

    fun getBackProbability(
        item: ItemStack?,
    ): Int {
        if (!isYutStick(item)) return 50
        val meta = item?.itemMeta ?: return 50

        meta.persistentDataContainer.get(KEY_BACK_PROB, PersistentDataType.INTEGER)?.let { stored ->
            return stored.coerceIn(0, 100)
        }
        return 50
    }

    fun refreshProbabilities(
        inv: Inventory,
    ) {
        getDistributionIfReady(inv)?.let { dist ->
            setProbabilities(inv,
                dist.pBackDo,
                dist.pDo,
                dist.pGae,
                dist.pGeol,
                dist.pYut,
                dist.pMo
            )
        } ?: run {
            // 준비 안됨
            setProbabilities(inv, null, null, null, null, null, null)
        }
    }

    private fun setProbabilities(
        inv: Inventory,
        pBackDo: Double?,
        pDo: Double?,
        pGae: Double?,
        pGeol: Double?,
        pYut: Double?,
        pMo: Double?,
    ) {
        inv.setItem(36 + 1, probabilityItem("뒷도", pBackDo))
        inv.setItem(36 + 3, probabilityItem("도", pDo))
        inv.setItem(36 + 4, probabilityItem("개", pGae))
        inv.setItem(36 + 5, probabilityItem("걸", pGeol))
        inv.setItem(36 + 6, probabilityItem("윷", pYut))
        inv.setItem(36 + 7, probabilityItem("모", pMo))
    }

    private fun formatPercent(
        p: Double,
    ): String {
        val v = (p * 100.0).coerceIn(0.0, 100.0)
        return String.format("%.2f%%", v)
    }

    /** 던지기 결과 확률 (윷 4개가 다 있을 때만 유효) */
    data class ThrowDistribution(
        val pBackDo: Double,
        val pDo: Double,
        val pGae: Double,
        val pGeol: Double,
        val pYut: Double,
        val pMo: Double,
    )

    fun getDistributionIfReady(
        inv: Inventory,
    ): ThrowDistribution? {
        val hasAll = YUT_INPUT_SLOTS.all { slot -> isYutStick(inv.getItem(slot)) }
        if (!hasAll) return null

        val ps: List<Double> = YUT_INPUT_SLOTS.map { slot -> getBackProbability(inv.getItem(slot)) / 100.0 }

        var pBackDo = 0.0
        var pDo = 0.0
        var pGae = 0.0
        var pGeol = 0.0
        var pYut = 0.0
        var pMo = 0.0

        val n = ps.size
        for (mask in 0 until (1 shl n)) {
            var k = 0
            var prob = 1.0
            for (i in 0 until n) {
                val back = ((mask shr i) and 1) == 1
                val p = ps[i]
                if (back) {
                    k += 1
                    prob *= p
                } else {
                    prob *= (1.0 - p)
                }
            }
            if (k == 1) {
                if (mask == 1) pBackDo += prob
                else pDo += prob
            } else if (k == 2) {
                pGae += prob
            } else if (k == 3) {
                pGeol += prob
            } else if (k == 4) {
                pYut += prob
            } else if (k == 0) {
                pMo += prob
            }
        }

        return ThrowDistribution(
            pBackDo = pBackDo,
            pDo = pDo,
            pGae = pGae,
            pGeol = pGeol,
            pYut = pYut,
            pMo = pMo,
        )
    }

    fun sampleThrow(
        dist: ThrowDistribution, 
        rng: java.util.Random = java.util.Random(),
    ): YutResult {
        val r = rng.nextDouble()
        var acc = 0.0
        fun hit(p: Double): Boolean {
            acc += p
            return r < acc
        }
        return when {
            hit(dist.pBackDo) -> YutResult.BACK_DO
            hit(dist.pDo) -> YutResult.DO
            hit(dist.pGae) -> YutResult.GAE
            hit(dist.pGeol) -> YutResult.GEOL
            hit(dist.pYut) -> YutResult.YUT
            else -> YutResult.MO
        }
    }
}
