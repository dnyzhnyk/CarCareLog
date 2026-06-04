package com.dnyzhnyk.carcarelog.tasks_analytics.data

import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse

data class AnalyticsData(
    val totalSpent: Double,
    val averagePerMonth: Double,
    val expensesByCategory: List<CategoryExpense>,
    val expensesByMonth: List<MonthlyExpense>,
    val topEntries: List<TaskResponse>
)