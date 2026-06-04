package com.dnyzhnyk.carcarelog.tasks_analytics.data

data class MonthlyExpense(
    val monthYear: String,
    val timestamp: Long,
    val amount: Double
)