package com.lastpaycheck.domain.model

enum class ShelfItem { BOLTS, GLOVES, TAPE }

data class PickingOrder(
    val id: String,
    val required: Map<ShelfItem, Int>,
    val basket: Map<ShelfItem, Int> = emptyMap(),
    val deadline: Long
) {
    fun isValid() = id.isNotBlank() && required.size in 2..3 &&
        required.values.all { it in 1..3 } && basket.values.all { it in 0..5 } && deadline >= 0
}

data class CargoFlows(
    val lanes: List<List<WarehouseBox>>,
    val selected: Int = 0,
    val priority: Set<String> = emptySet(),
    val paused: Int? = null,
    val pausedUntil: Long = 0,
    val pauseReadyAt: Long = 0
) {
    fun isValid() = lanes.size == 3 && lanes.all { it.size <= 4 } && selected in 0..2 &&
        (paused == null || paused in 0..2) && pausedUntil >= 0 && pauseReadyAt >= pausedUntil &&
        lanes.flatten().let { boxes ->
            boxes.all { it.id.isNotBlank() } && boxes.map { it.id }.distinct().size == boxes.size &&
                priority.all { id -> boxes.any { it.id == id } }
        }
}

sealed interface WorkAction {
    data class Pick(val orderId: String, val item: ShelfItem, val delta: Int) : WorkAction
    data class ConfirmOrder(val orderId: String) : WorkAction
    data class SelectFlow(val lane: Int) : WorkAction
    data class PauseFlow(val lane: Int) : WorkAction
}
