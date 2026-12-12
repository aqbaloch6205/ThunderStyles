package com.thunder.lock.domain.model

data class LauncherReport(
    val packageName: String,
    val version: String,
    val timestamp: Long,
    val hooked: Boolean,
    val mode: String,
    val widgets: Int,
    val showing: Int,
    val error: String? = null
)
