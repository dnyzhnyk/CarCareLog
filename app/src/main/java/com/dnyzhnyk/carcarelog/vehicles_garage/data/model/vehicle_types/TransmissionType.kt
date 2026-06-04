package com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types

import androidx.annotation.StringRes
import com.dnyzhnyk.carcarelog.R

enum class TransmissionType(val id: Int, @StringRes val nameResId: Int) {
    MANUAL(1, R.string.transmission_manual),
    AUTOMATIC(2, R.string.transmission_automatic),
    CVT(3, R.string.transmission_cvt),
    DCT(4, R.string.transmission_dct),
    SINGLE_SPEED(5, R.string.transmission_single_speed),
    DERAILLEUR(6, R.string.transmission_derailleur),
    NONE(7, R.string.transmission_none);

    companion object {
        fun fromId(id: Int): TransmissionType? {
            if (id == 7) return null
            return entries.find { it.id == id }
        }
    }
}