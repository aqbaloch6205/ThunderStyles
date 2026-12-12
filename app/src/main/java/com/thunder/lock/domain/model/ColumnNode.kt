package com.thunder.lock.domain.model

data class ColumnNode(
    val children: List<FaceNode>,
    val gap: Float = 0f,
    val align: FaceAlign = FaceAlign.CENTER,
    val transform: NodeTransform = NodeTransform(),
    override val placement: FacePlacement = FacePlacement()
) : FaceNode
