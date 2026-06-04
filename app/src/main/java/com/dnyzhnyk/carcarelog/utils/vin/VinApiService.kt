package com.dnyzhnyk.carcarelog.utils.vin

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Interface for vehicle identification number (VIN) decoding services
 */
interface VinApiService {

    @GET("https://api.carsxe.com/specs")
    suspend fun getSpecs(
        @Query("key") key: String,
        @Query("vin") vin: String
    ): Response<CarsXESpecsResponse>

    @GET("https://api.carsxe.com/v1/international-vin-decoder")
    suspend fun getInternational(
        @Query("key") key: String,
        @Query("vin") vin: String
    ): Response<CarsXEIntlResponse>

    @GET("https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVinValues/{vin}?format=json")
    suspend fun getNhtsa(
        @Path("vin") vin: String
    ): Response<NhtsaResponse>

}