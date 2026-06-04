package com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data

import com.google.gson.annotations.SerializedName

data class VehicleResponse(
    @SerializedName("id") val id: Int,
    @SerializedName("transportTypeId") val transportTypeId: Int,
    @SerializedName("transmissionTypeId") val transmissionTypeId: Int,
    @SerializedName("fuelTypeId") val fuelTypeId: Int,
    @SerializedName("name") val name: String?,
    @SerializedName("make") val make: String,
    @SerializedName("model") val model: String,
    @SerializedName("yearProduced") val yearProduced: Int,
    @SerializedName("odometer") val odometer: Int,
    @SerializedName("vin") val vin: String?,
    @SerializedName(value = "imageUrl", alternate = ["image_url"]) val imageUrl: String?,
    @SerializedName(value = "createdAt", alternate = ["created_at"]) val createdAt: String
)