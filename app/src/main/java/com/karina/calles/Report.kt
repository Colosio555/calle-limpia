package com.karina.calles

import java.util.UUID

data class Report(
    val id: Long = 0,
    val type: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val photoPath: String,
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = UUID.randomUUID().toString(),
    val isSynced: Boolean = false,
)

object ReportType {
    const val POTHOLE = "Bache"
    const val LIGHTING = "Alumbrado"
}
