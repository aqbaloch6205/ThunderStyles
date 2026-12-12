package com.thunder.lock.domain.model

data class NodeTransform(
    val alpha: Float = 1f,
    val rotation: Float = 0f,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f
) {
    val isIdentity: Boolean
        get() = alpha == 1f && rotation == 0f && tiltX == 0f && tiltY == 0f

    val moves: Boolean
        get() = rotation != 0f || tiltX != 0f || tiltY != 0f
}
