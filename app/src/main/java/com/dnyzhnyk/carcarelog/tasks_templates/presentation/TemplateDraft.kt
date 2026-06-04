package com.dnyzhnyk.carcarelog.tasks_templates.presentation

data class TemplateDraft(
    val id: Int?,
    val title: String,
    val description: String?,
    val categoryId: Int?,
    val isCompleted: Boolean,
    val repeatDistance: Int?,
    val repeatTime: Int?,
    val isTimeUnitMonths: Boolean,
    val customFieldsNames: List<String>,
    val transports: List<Int>,
    val fuels: List<Int>,
    val transmissions: List<Int>
)