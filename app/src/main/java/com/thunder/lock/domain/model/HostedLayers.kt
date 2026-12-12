package com.thunder.lock.domain.model

object HostedLayers {

    fun keyOf(layer: FaceLayer): String? = when {
        layer.isAppWidget -> AppWidgetRef.parse(layer.format)?.key
        layer.isSmartspace -> layer.format.takeIf { it.isNotEmpty() }
        else -> null
    }

    fun keysOf(faces: Iterable<ClockFace>): Set<String> =
        faces.flatMapTo(HashSet()) { face -> face.layers.mapNotNull(::keyOf) }
}
