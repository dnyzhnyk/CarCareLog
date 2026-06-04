package com.dnyzhnyk.carcarelog.vehicles_garage.data.network

import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.ImageUploadResponse
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.OdometerUpdate
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleRequest
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/**
 * Retrofit API interface for managing vehicle-related network operations
 */
interface VehicleApi {

    @GET("vehicles")
    suspend fun getVehicles(): Response<List<VehicleResponse>>

    @POST("vehicles")
    suspend fun addVehicle(@Body request: VehicleRequest): Response<Unit>

    @PUT("vehicles/{id}")
    suspend fun updateVehicle(
        @Path("id") id: Int,
        @Body request: VehicleRequest
    ): Response<Unit>

    @PATCH("vehicles/{id}/odometer")
    suspend fun updateOdometer(
        @Path("id") id: Int,
        @Body update: OdometerUpdate
    ): Response<Unit>

    @DELETE("vehicles/{id}")
    suspend fun deleteVehicle(@Path("id") id: Int): Response<Unit>

    @GET("vehicles/image-upload-url")
    suspend fun getImageUploadUrl(): Response<ImageUploadResponse>

}