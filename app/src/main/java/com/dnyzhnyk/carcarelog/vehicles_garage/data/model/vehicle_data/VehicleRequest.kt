package com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data

import com.google.gson.annotations.SerializedName

data class VehicleRequest(
    @SerializedName("transportTypeId") val transportTypeId: Int,
    @SerializedName("transmissionTypeId") val transmissionTypeId: Int,
    @SerializedName("fuelTypeId") val fuelTypeId: Int,
    @SerializedName("name") val name: String? = null,
    @SerializedName("make") val make: String,
    @SerializedName("model") val model: String,
    @SerializedName("yearProduced") val yearProduced: Int,
    @SerializedName("odometer") val odometer: Int = 0,
    @SerializedName("vin") val vin: String? = null,
    @SerializedName(value = "imageUrl", alternate = ["image_url"]) val imageUrl: String?
)