package com.dnyzhnyk.carcarelog.tasks_analytics.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dnyzhnyk.carcarelog.tasks_analytics.data.AnalyticsData
import com.dnyzhnyk.carcarelog.tasks_analytics.data.AnalyticsFilter
import com.dnyzhnyk.carcarelog.tasks_analytics.data.CategoryExpense
import com.dnyzhnyk.carcarelog.tasks_analytics.data.MonthlyExpense
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.repository.TasksRepository
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * ViewModel responsible for calculating and preparing analytical data for user's maintenance expenses
 */
class AnalyticsViewModel(
    private val maintenanceRepository: TasksRepository,
    private val vehicleRepository: VehicleRepository
) : ViewModel() {

    private var allEntries: List<TaskResponse> = emptyList()
    var allCategories: List<CategoryResponse> = emptyList()
    var allVehicles: List<VehicleResponse> = emptyList()

    private val _currentFilter = MutableStateFlow(AnalyticsFilter())
    val currentFilter = _currentFilter.asStateFlow()

    private val _analyticsData = MutableStateFlow<AnalyticsData?>(null)
    val analyticsData = _analyticsData.asStateFlow()

    val isLoading = MutableStateFlow(false)

    /**
     * Fetches all necessary data from the backend
     */
    fun loadInitialData() {
        isLoading.value = true
        viewModelScope.launch {
            val entriesResult = maintenanceRepository.getAllEntries()
            val vehiclesResult = vehicleRepository.getVehicles()
            val categoriesResult = maintenanceRepository.getCategories()

            if (entriesResult is NetworkResult.Success) {
                allEntries = entriesResult.data?.filter { it.isCompleted && it.totalPrice > 0 } ?: emptyList()
            }

            if (vehiclesResult is NetworkResult.Success) {
                allVehicles = vehiclesResult.data
            }

            if (categoriesResult is NetworkResult.Success) {
                allCategories = categoriesResult.data
            }

            calculateAnalytics()
            isLoading.value = false
        }
    }

    /**
     * Updates the current analytics filter criteria and triggers a recalculation of the data
     * @param filter The new [AnalyticsFilter] containing selected dates, categories, and vehicle IDs
     */
    fun updateFilter(filter: AnalyticsFilter) {
        _currentFilter.value = filter
        calculateAnalytics()
    }

    /**
     * Orchestrates the analytics calculation process
     */
    private fun calculateAnalytics() {
        val filteredEntries = getFilteredEntries()

        if (filteredEntries.isEmpty()) {
            _analyticsData.value = AnalyticsData(0.0, 0.0, emptyList(), emptyList(), emptyList())
            return
        }

        val totalSpent = filteredEntries.sumOf { it.totalPrice }
        val categoryExpenses = calculateCategoryExpenses(filteredEntries, totalSpent)
        val monthlyExpenses = calculateMonthlyExpenses(filteredEntries)

        val averagePerMonth = if (monthlyExpenses.isNotEmpty()) {
            totalSpent / monthlyExpenses.size
        } else {
            totalSpent
        }

        val topEntries = filteredEntries
            .sortedByDescending { it.totalPrice }
            .take(5)

        _analyticsData.value = AnalyticsData(
            totalSpent = totalSpent,
            averagePerMonth = averagePerMonth,
            expensesByCategory = categoryExpenses,
            expensesByMonth = monthlyExpenses,
            topEntries = topEntries
        )
    }

    /**
     * Filters the global list of maintenance entries based on the user's selected criteria
     * @return A list of [TaskResponse] that match the current filter
     */
    private fun getFilteredEntries(): List<TaskResponse> {
        val filter = _currentFilter.value
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        return allEntries.filter { entry ->
            val matchVehicle = filter.vehicleId == null || entry.vehicleId == filter.vehicleId
            val matchCategory = filter.selectedCategoryIds == null || filter.selectedCategoryIds.contains(entry.categoryId)
            val matchDate = isDateInRange(entry.date, filter, isoFormat)

            matchVehicle && matchCategory && matchDate
        }
    }

    /**
     * Checks if a given entry date falls within the selected filter time range
     */
    private fun isDateInRange(
        dateString: String?,
        filter: AnalyticsFilter,
        dateFormat: SimpleDateFormat
    ): Boolean {
        if (filter.dateFromMillis == null && filter.dateToMillis == null) return true
        if (dateString == null) return false

        return try {
            val entryDateStr = dateString.take(10)
            val entryMillis = dateFormat.parse(entryDateStr)?.time ?: 0L

            val afterFrom = filter.dateFromMillis == null || entryMillis >= filter.dateFromMillis
            val beforeTo = filter.dateToMillis == null || entryMillis <= filter.dateToMillis

            afterFrom && beforeTo
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Groups filtered entries by category and calculates the total and percentage spent for each
     * @return A list of [CategoryExpense] sorted by amount in descending order
     */
    private fun calculateCategoryExpenses(
        entries: List<TaskResponse>,
        totalSpent: Double
    ): List<CategoryExpense> {
        return entries.groupBy { it.categoryId }.map { (catId, groupedEntries) ->
            val catName = allCategories.find { it.id == catId }?.name ?: "Uncategorized"
            val amount = groupedEntries.sumOf { it.totalPrice }
            val percentage = if (totalSpent > 0) ((amount / totalSpent) * 100).toFloat() else 0f

            CategoryExpense(catName, amount, percentage)
        }.sortedByDescending { it.amount }
    }

    /**
     * Groups filtered entries by month and calculates the total spent per month
     * @return A chronologically sorted list of [MonthlyExpense]
     */
    private fun calculateMonthlyExpenses(entries: List<TaskResponse>): List<MonthlyExpense> {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val monthFormat = SimpleDateFormat("MMM yyyy", Locale.getDefault())

        val groupedByMonth = entries.groupBy { entry ->
            try {
                val dateStr = entry.date?.take(10) ?: return@groupBy 0L
                val date = isoFormat.parse(dateStr) ?: return@groupBy 0L

                Calendar.getInstance().apply {
                    time = date
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            } catch (e: Exception) {
                0L
            }
        }.filterKeys { it != 0L }

        return groupedByMonth.map { (timestamp, monthlyEntries) ->
            MonthlyExpense(
                monthYear = monthFormat.format(timestamp),
                timestamp = timestamp,
                amount = monthlyEntries.sumOf { it.totalPrice }
            )
        }.sortedBy { it.timestamp }
    }

}