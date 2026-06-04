package com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types

import androidx.annotation.StringRes
import com.dnyzhnyk.carcarelog.R

enum class FuelType(val id: Int, @StringRes val nameResId: Int) {
    GASOLINE(1, R.string.fuel_gasoline),
    DIESEL(2, R.string.fuel_diesel),
    ELECTRIC(3, R.string.fuel_electric),
    HYBRID(4, R.string.fuel_hybrid),
    LPG(5, R.string.fuel_lpg),
    CNG(6, R.string.fuel_cng),
    HYDROGEN(7, R.string.fuel_hydrogen),
    NONE(8, R.string.none);

    companion object {
        fun fromId(id: Int): FuelType? {
            if (id == 9) return null
            return entries.find { it.id == id }
        }
    }
}