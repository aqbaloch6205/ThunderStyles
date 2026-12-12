package com.thunder.lock.domain.model

data class StackNode(
    val children: List<FaceNode>,
    val width: Float? = null,
    val height: Float? = null,
    val transform: NodeTransform = NodeTransform(),
    override val placement: FacePlacement = FacePlacement()
) : FaceNode
