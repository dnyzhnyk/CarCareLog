package com.dnyzhnyk.carcarelog.vehicles_garage.presentation

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.vehicles_garage.ui.GarageState
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_sort.SortDirection
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_sort.SortField
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel responsible for managing the state of the Garage screen
 * @property repository The repository for vehicle data operations
 * @property sharedPreferences Storage for persisting user sorting preferences
 */
class GarageViewModel(
    private val repository: VehicleRepository,
    private val sharedPreferences: SharedPreferences
) : ViewModel() {

    private val _state = MutableStateFlow<GarageState>(GarageState.Loading)
    val state: StateFlow<GarageState> = _state.asStateFlow()

    private var originalVehicles: List<VehicleResponse> = emptyList()

    var currentSortField = SortField.valueOf(
        sharedPreferences.getString("sort_field", SortField.NAME.name) ?: SortField.NAME.name)
        private set

    var currentSortDirection = SortDirection.valueOf(
        sharedPreferences.getString("sort_direction", SortDirection.ASC.name) ?: SortDirection.ASC.name)
        private set

    var currentTransportFilter: Int? = null
        private set

    var currentFuelFilter: Int? = null
        private set

    init {
        fetchVehicles()
    }

    /**
     * Updates sorting configuration and persists it in [SharedPreferences]
     * @param field The field to sort by
     * @param direction The sorting order
     */
    fun setSortConfig(field: SortField, direction: SortDirection) {
        currentSortField = field
        currentSortDirection = direction

        sharedPreferences.edit {
            putString("sort_field", field.name)
            putString("sort_direction", direction.name)
        }

        applyFiltersAndSort()
    }

    /**
     * Updates active filters and refreshes the displayed list
     * @param transportTypeId The ID of the transport type to filter by, or null to clear
     * @param fuelTypeId The ID of the fuel type to filter by, or null to clear
     */
    fun setFilters(transportTypeId: Int?, fuelTypeId: Int?) {
        currentTransportFilter = transportTypeId
        currentFuelFilter = fuelTypeId
        applyFiltersAndSort()
    }

    /**
     * Orchestrates the data processing pipeline: Filtering -> Sorting -> UI State Update
     */
    private fun applyFiltersAndSort() {
        val filteredList = filterVehicles(originalVehicles)
        val sortedList = sortVehicles(filteredList)
        _state.value = GarageState.Success(sortedList)
    }

    /**
     * Filters the provided list based on current transport and fuel settings
     * @param list The source list of vehicles
     * @return A list containing only vehicles that match the active filters
     */
    private fun filterVehicles(list: List<VehicleResponse>): List<VehicleResponse> {
        return list.filter { vehicle ->
            val matchesTransport = currentTransportFilter == null || vehicle.transportTypeId == currentTransportFilter
            val matchesFuel = currentFuelFilter == null || vehicle.fuelTypeId == currentFuelFilter
            matchesTransport && matchesFuel
        }
    }

    /**
     * Sorts the provided list based on [currentSortField] and [currentSortDirection]
     * @param list The filtered list of vehicles
     * @return A sorted list of vehicles
     */
    private fun sortVehicles(list: List<VehicleResponse>): List<VehicleResponse> {
        return when (currentSortField) {
            SortField.NAME -> list.sortByOrder(currentSortDirection) { it.name ?: "${it.make} ${it.model}" }
            SortField.YEAR -> list.sortByOrder(currentSortDirection) { it.yearProduced }
            SortField.ODOMETER -> list.sortByOrder(currentSortDirection) { it.odometer }
            SortField.TRANSPORT_TYPE -> list.sortByOrder(currentSortDirection) { it.transportTypeId }
            SortField.CREATED_AT -> list.sortByOrder(currentSortDirection) { it.createdAt }
        }
    }

    /**
     * Helper extension to sort a list in ascending or descending order
     */
    private fun <T, R : Comparable<R>> List<T>.sortByOrder(direction: SortDirection, selector: (T) -> R?): List<T> {
        return if (direction == SortDirection.ASC) this.sortedBy(selector)
        else this.sortedByDescending(selector)
    }

    /**
     * Fetches the latest vehicle list from the server
     */
    fun fetchVehicles() {
        _state.value = GarageState.Loading
        viewModelScope.launch {
            when (val result = repository.getVehicles()) {
                is NetworkResult.Success -> {
                    originalVehicles = result.data
                    applyFiltersAndSort()
                }
                is NetworkResult.Error -> {
                    _state.value = GarageState.Error(result.message)
                }
            }
        }
    }

    /**
     * Removes a vehicle from the garage
     * @param id Vehicle ID
     */
    fun deleteVehicle(id: Int) {
        viewModelScope.launch {
            _state.value = GarageState.Loading
            when (val result = repository.deleteVehicle(id)) {
                is NetworkResult.Success -> fetchVehicles()
                is NetworkResult.Error -> _state.value = GarageState.Error(result.message)
            }
        }
    }

}