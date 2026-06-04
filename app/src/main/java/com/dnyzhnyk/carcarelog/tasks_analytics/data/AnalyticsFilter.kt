package com.dnyzhnyk.carcarelog.tasks_analytics.data

data class AnalyticsFilter(
    val vehicleId: Int? = null,
    val dateFromMillis: Long? = null,
    val dateToMillis: Long? = null,
    val selectedCategoryIds: List<Int>? = null
)