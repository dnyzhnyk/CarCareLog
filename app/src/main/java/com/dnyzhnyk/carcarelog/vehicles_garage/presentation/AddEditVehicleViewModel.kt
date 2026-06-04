package com.dnyzhnyk.carcarelog.vehicles_garage.presentation

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.FuelType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransmissionType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransportType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleRequest
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.dnyzhnyk.carcarelog.utils.image.uploadPhotoToS3
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.utils.vin.VinDecoder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * ViewModel for managing the state and logic of adding or editing a vehicle
 * @property repository The repository for vehicle-related data operations
 * @property vinDecoder Utility to decode VIN strings
 */
class AddEditVehicleViewModel(
    private val repository: VehicleRepository,
    private val vinDecoder: VinDecoder
) : ViewModel() {

    var currentVehicleId: Int? = null
    var currentOdometer: Int = 0
    var currentImageUrl: String? = null
    val selectedTransportType = MutableStateFlow(TransportType.CAR.id)
    val selectedFuelType = MutableStateFlow(FuelType.GASOLINE.id)
    val selectedTransmissionType = MutableStateFlow(TransmissionType.AUTOMATIC.id)

    /** Map of transport IDs to lists of allowed transmission IDs */
    private val transmissionAvailability = mapOf(
        1 to listOf(2, 1, 3, 4, 5),
        2 to listOf(2, 1, 3, 5),
        3 to listOf(2, 1, 3, 4),
        4 to listOf(2, 1, 3),
        5 to listOf(6, 5),
        6 to listOf(2, 1, 3)
    )

    /** Map of transport IDs to lists of allowed fuel IDs */
    private val fuelAvailability = mapOf(
        1 to listOf(1, 2, 3, 4, 5, 6, 7),
        2 to listOf(1, 3),
        3 to listOf(1, 2, 3, 4, 5, 6),
        4 to listOf(1, 2, 3, 4, 6),
        5 to listOf(8, 3),
        6 to listOf(1, 3)
    )

    private val _saveEvent = MutableSharedFlow<SaveEvent>()
    val saveEvent = _saveEvent.asSharedFlow()

    /** Returns available transmissions for a given transport type */
    fun getAvailableTransmissions(transportId: Int): List<TransmissionType> {
        val allowedIds = transmissionAvailability[transportId] ?: emptyList()
        return allowedIds.mapNotNull { id -> TransmissionType.fromId(id) }
    }

    /** Returns available fuel types for a given transport type */
    fun getAvailableFuels(transportId: Int): List<FuelType> {
        val allowedIds = fuelAvailability[transportId] ?: emptyList()
        return allowedIds.mapNotNull { id -> FuelType.fromId(id) }
    }

    /**
     * Logic for showing/hiding engine fields
     */
    fun shouldShowEngine(transportId: Int, fuelId: Int): Boolean {
        return transportId != 5 && fuelId != 3 && fuelId != 9
    }

    /**
     * Decodes vehicle information from VIN
     */
    suspend fun decodeVin(vin: String): Map<String, String>? = vinDecoder.decode(vin)

    /**
     * Collects all vehicle data and sends it to the repository
     */
    fun saveVehicle(
        name: String?,
        make: String,
        model: String,
        year: Int,
        vin: String?
    ) {
        viewModelScope.launch {
            _saveEvent.emit(SaveEvent.Loading)

            val fuelId = selectedFuelType.value

            val request = VehicleRequest(
                transportTypeId = selectedTransportType.value,
                transmissionTypeId = selectedTransmissionType.value,
                fuelTypeId = fuelId,
                name = name,
                make = make,
                model = model,
                yearProduced = year,
                vin = vin,
                odometer = currentOdometer,
                imageUrl = currentImageUrl
            )

            val result = if (currentVehicleId == null) {
                repository.addVehicle(request)
            } else {
                repository.updateVehicle(currentVehicleId!!, request)
            }

            handleSaveResult(result)
        }
    }

    /**
     * Uploads the selected image to S3
     * @param context Used by the top-level uploadPhotoToS3 function for caching and resolving the URI
     * @param uri The URI of the image chosen by the user
     */
    fun uploadRealImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            _saveEvent.emit(SaveEvent.Loading)

            val urlResult = repository.getUploadUrl()

            if (urlResult is NetworkResult.Success) {
                val uploadData = urlResult.data

                val isSuccess = uploadPhotoToS3(context, uri, uploadData.uploadUrl)

                if (isSuccess) {
                    currentImageUrl = uploadData.imageKey
                    _saveEvent.emit(SaveEvent.PhotoUploaded(uri.toString()))
                } else {
                    _saveEvent.emit(SaveEvent.Error("S3 upload failed"))
                }
            } else if (urlResult is NetworkResult.Error) {
                _saveEvent.emit(SaveEvent.Error(urlResult.message))
            }
        }
    }

    /**
     * Helper to emit success or error events from network results
     */
    private suspend fun handleSaveResult(result: NetworkResult<Unit>) {
        when (result) {
            is NetworkResult.Success -> _saveEvent.emit(SaveEvent.Success)
            is NetworkResult.Error -> _saveEvent.emit(SaveEvent.Error(result.message))
        }
    }

    /**
     * Sealed class for UI state events
     */
    sealed class SaveEvent {
        object Loading : SaveEvent()
        object Success : SaveEvent()
        data class PhotoUploaded(val imageUrl: String) : SaveEvent()
        data class Error(val message: String) : SaveEvent()
    }

}