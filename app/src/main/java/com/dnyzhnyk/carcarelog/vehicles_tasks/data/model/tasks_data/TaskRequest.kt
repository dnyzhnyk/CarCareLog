package com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data

data class TaskRequest(
    val vehicleId: Int,
    val categoryId: Int? = null,
    val title: String,
    val description: String? = null,
    val totalPrice: Double = 0.0,
    val isCompleted: Boolean = false,
    val date: String? = null,
    val mileage: Int? = null,
    val targetDate: String? = null,
    val targetMileage: Int? = null,
    val repeatIntervalDistance: Int? = null,
    val repeatIntervalTime: Int? = null,
    val customFields: List<AdditionalField> = emptyList(),
    val images: List<String> = emptyList()
)