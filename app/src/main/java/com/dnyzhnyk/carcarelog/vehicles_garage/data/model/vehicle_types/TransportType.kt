package com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types

import androidx.annotation.StringRes
import com.dnyzhnyk.carcarelog.R

enum class TransportType(val id: Int, @StringRes val nameResId: Int) {
    CAR(1, R.string.transport_car),
    MOTORCYCLE(2, R.string.transport_motorcycle),
    TRUCK(3, R.string.transport_truck),
    BUS(4, R.string.transport_bus),
    BICYCLE(5, R.string.transport_bicycle),
    ATV(6, R.string.transport_atv);

    companion object {
        fun fromId(id: Int): TransportType? = entries.find { it.id == id }
    }
}