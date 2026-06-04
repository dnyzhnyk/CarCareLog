package com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates

import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.AdditionalField

data class TemplateResponse(
    val id: Int,
    val title: String,
    val description: String?,
    val categoryId: Int?,
    val repeatIntervalDistance: Int?,
    val repeatIntervalTime: Int?,
    val isCompleted: Boolean = false,
    val customFields: List<AdditionalField> = emptyList(),
    val compatibleTransports: List<Int> = emptyList(),
    val compatibleFuels: List<Int> = emptyList(),
    val compatibleTransmissions: List<Int> = emptyList()
)