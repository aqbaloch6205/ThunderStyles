package com.thunder.lock.domain.editor

import com.thunder.lock.domain.model.ClockFace
import com.thunder.lock.domain.model.FacePlacement
import com.thunder.lock.domain.model.ItemState

data class GroupMember(
    val source: Int,
    val face: ClockFace,
    val large: FacePlacement,
    val small: FacePlacement,
    val aodLarge: FacePlacement? = null,
    val aodSmall: FacePlacement? = null,
    val hidden: Set<ItemState>
)
