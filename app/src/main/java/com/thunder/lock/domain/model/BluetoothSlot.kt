package com.thunder.lock.domain.model

data class BluetoothSlot(val index: Int, val part: BluetoothPart) {

    val spec: String
        get() = "${index + 1}${part.key}"

    fun deviceIn(devices: List<BluetoothBattery>): BluetoothBattery? {
        val pool = if (part == BluetoothPart.MAIN) {
            devices
        } else {
            devices.filter { it.hasParts } + devices.filter { !it.hasParts && it.kind in AUDIO }
        }
        return pool.getOrNull(index)
    }

    fun levelIn(devices: List<BluetoothBattery>): Int? {
        val device = deviceIn(devices) ?: return null
        return when (part) {
            BluetoothPart.MAIN -> device.main
            BluetoothPart.LEFT -> if (device.hasParts) device.left else device.level
            BluetoothPart.RIGHT -> if (device.hasParts) device.right else device.level
            BluetoothPart.CASE -> device.case
        }
    }

    companion object {
        const val MAX = 3
        private val AUDIO = setOf(BluetoothKind.EARBUDS, BluetoothKind.HEADPHONES)

        fun parse(spec: String): BluetoothSlot {
            val text = spec.substringAfter(':', spec).trim()
            val number = text.takeWhile { it.isDigit() }.toIntOrNull() ?: 1
            val suffix = text.dropWhile { it.isDigit() }.uppercase()
            val part = BluetoothPart.entries.firstOrNull { it.key.isNotEmpty() && it.key == suffix } ?: BluetoothPart.MAIN
            return BluetoothSlot((number - 1).coerceIn(0, MAX - 1), part)
        }
    }
}
