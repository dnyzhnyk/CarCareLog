package com.dnyzhnyk.carcarelog.vehicles_garage.ui

import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse

/**
 * Represents the various UI states for the Garage screen
 */
sealed class GarageState {

    /**
     * Indicates that the vehicle data is currently being fetched or processed
     */
    data object Loading : GarageState()

    /**
     * Indicates a successful data load
     * @property vehicles The list of user vehicles to display
     */
    data class Success(val vehicles: List<VehicleResponse>) : GarageState()

    /**
     * Indicates that an error occurred while fetching or processing the data
     * @property message A human-readable description of the error
     */
    data class Error(val message: String) : GarageState()

}