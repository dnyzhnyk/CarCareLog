package com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data

import com.google.gson.annotations.SerializedName

data class ImageUploadResponse(
    @SerializedName("uploadUrl") val uploadUrl: String,
    @SerializedName("imageKey") val imageKey: String
)