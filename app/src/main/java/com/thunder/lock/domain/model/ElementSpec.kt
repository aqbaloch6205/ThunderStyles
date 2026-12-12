package com.thunder.lock.domain.model

data class ElementSpec(
    val layer: FaceLayer,
    val size: Float,
    val front: Boolean = true
)
