package com.thunder.lock.engine

import android.graphics.RectF
import com.thunder.lock.domain.model.AppWidgetRef

data class HostedFrame(
    val layerId: String,
    val key: String,
    val appWidget: AppWidgetRef?,
    val rect: RectF,
    val alpha: Float
)
