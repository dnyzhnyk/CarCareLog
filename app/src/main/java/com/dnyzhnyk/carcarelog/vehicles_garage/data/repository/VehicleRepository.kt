package com.dnyzhnyk.carcarelog.vehicles_garage.data.repository

import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.ImageUploadResponse
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.OdometerUpdate
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleRequest
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse
import com.dnyzhnyk.carcarelog.vehicles_garage.data.network.VehicleApi
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository responsible for managing vehicle data and coordinating network operations
 * @property api The Retrofit service interface for vehicle-related endpoints
 */
class VehicleRepository(private val api: VehicleApi) {

    /**
     * Retrieves the list of all vehicles associated with the user
     * @return A [NetworkResult] containing a list of [VehicleResponse] on success
     */
    suspend fun getVehicles(): NetworkResult<List<VehicleResponse>> = safeApiCall {
        api.getVehicles()
    }

    /**
     * Registers a new vehicle in the system
     * @param request The vehicle details to be added
     * @return A [NetworkResult] indicating the success or failure of the operation
     */
    suspend fun addVehicle(request: VehicleRequest): NetworkResult<Unit> = safeApiCall {
        api.addVehicle(request)
    }

    /**
     * Updates an existing vehicle's information
     * @param id The unique identifier of the vehicle to update
     * @param request The new vehicle data
     * @return A [NetworkResult] indicating the success or failure of the operation
     */
    suspend fun updateVehicle(id: Int, request: VehicleRequest): NetworkResult<Unit> = safeApiCall {
        api.updateVehicle(id, request)
    }

    /**
     * Updates the current odometer reading for a specific vehicle
     * @param id The unique identifier of the vehicle
     * @param odometer The new odometer value in kilometers/miles
     * @return A [NetworkResult] indicating the success or failure of the operation
     */
    suspend fun updateOdometer(id: Int, odometer: Int): NetworkResult<Unit> = safeApiCall {
        api.updateOdometer(id, OdometerUpdate(odometer))
    }

    /**
     * Removes a vehicle from the system
     * @param id The unique identifier of the vehicle to be deleted
     * @return A [NetworkResult] indicating the success or failure of the operation
     */
    suspend fun deleteVehicle(id: Int): NetworkResult<Unit> = safeApiCall {
        api.deleteVehicle(id)
    }

    /**
     * Requests a pre-signed URL from the server for uploading a vehicle image
     * @return A [NetworkResult] containing the [ImageUploadResponse] with the URL
     */
    suspend fun getUploadUrl(): NetworkResult<ImageUploadResponse> = safeApiCall {
        api.getImageUploadUrl()
    }

    /**
     * Executes a network call in the [Dispatchers.IO] context and handles response parsing and exceptions
     * @param T The type of the expected response body
     * @param apiCall A suspend function that returns a Retrofit [retrofit2.Response]
     * @return A [NetworkResult] wrapping the success data or an error message
     */
    private suspend fun <T> safeApiCall(apiCall: suspend () -> retrofit2.Response<T>): NetworkResult<T> {
        return withContext(Dispatchers.IO) {
            try {
                val response = apiCall()
                if (response.isSuccessful) {
                    val body = response.body()
                    if (body != null) {
                        NetworkResult.Success(body)
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        NetworkResult.Success(Unit as T)
                    }
                } else {
                    NetworkResult.Error("HTTP Error: ${response.code()} ${response.message()}")
                }
            } catch (e: Exception) {
                NetworkResult.Error("Network error: ${e.localizedMessage ?: "Unknown error"}", e)
            }
        }
    }

}