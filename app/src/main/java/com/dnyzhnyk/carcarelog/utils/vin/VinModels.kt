package com.dnyzhnyk.carcarelog.utils.vin

import com.google.gson.annotations.SerializedName

data class CarsXESpecsResponse(
    val success: Boolean,
    val attributes: SpecsAttributes?,
    val deepdata: Map<String, String>?
)

data class SpecsAttributes(
    val year: String?,
    val make: String?,
    val model: String?,
    @SerializedName("fuel_type") val fuelType: String?,
    val transmission: String?,
    @SerializedName("transmission_short") val transmissionShort: String?,
    val type: String?
)

data class CarsXEIntlResponse(
    val success: Boolean,
    val attributes: IntlAttributes?
)

data class IntlAttributes(
    val year: String?,
    val make: String?,
    val model: String?,
    @SerializedName("fuel_type") val fuelType: String?,
    @SerializedName("product_type") val productType: String?,
    val body: String?,
    val gears: String?
)

data class NhtsaResponse(
    @SerializedName("Results") val results: List<NhtsaResult>?
)

data class NhtsaResult(
    @SerializedName("Make") val make: String?,
    @SerializedName("Model") val model: String?,
    @SerializedName("ModelYear") val year: String?,
    @SerializedName("FuelTypePrimary") val fuelType: String?,
    @SerializedName("TransmissionStyle") val transmission: String?,
    @SerializedName("VehicleType") val vehicleType: String?
)