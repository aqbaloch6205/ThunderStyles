package com.thunder.lock.engine.render

internal class LayerMetrics(
    val capRatio: Float,
    val advances: FloatArray,
    val widthRatio: Float,
    val drop: Float = 0f,
    val lines: Int = 1
)
