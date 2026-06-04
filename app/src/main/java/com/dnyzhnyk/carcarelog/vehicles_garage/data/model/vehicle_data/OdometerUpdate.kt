package com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data

import com.google.gson.annotations.SerializedName

data class OdometerUpdate(
    @SerializedName("odometer") val odometer: Int
)