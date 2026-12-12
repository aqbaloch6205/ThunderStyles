package com.thunder.lock.domain.model

data class BluetoothBattery(
    val address: String,
    val name: String,
    val kind: BluetoothKind,
    val level: Int?,
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null
) {
    val hasParts: Boolean
        get() = left != null || right != null || case != null

    val main: Int?
        get() = level ?: listOfNotNull(left, right).minOrNull()
}
