package com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data

data class TaskResponse(
    val id: Int,
    val vehicleId: Int,
    val categoryId: Int?,
    val title: String,
    val description: String?,
    val totalPrice: Double,
    val isCompleted: Boolean,
    val date: String?,
    val mileage: Int?,
    val targetDate: String?,
    val targetMileage: Int?,
    val repeatIntervalDistance: Int?,
    val repeatIntervalTime: Int?,
    val customFields: List<AdditionalField> = emptyList(),
    val images: List<TaskImageResponse> = emptyList()
)