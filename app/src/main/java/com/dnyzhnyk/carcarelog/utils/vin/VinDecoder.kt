package com.dnyzhnyk.carcarelog.utils.vin

import android.util.Log
import com.dnyzhnyk.carcarelog.BuildConfig

/**
 * Utility class responsible for decoding Vehicle Identification Numbers
 * @property api The [VinApiService] used to perform network requests.
 */
class VinDecoder(private val api: VinApiService) {

    /**
     * Decodes a VIN string by sequentially querying available API providers.
     * @param vin The 17-character vehicle identification number
     * @return A [Map] containing decoded attributes, or null if decoding failed across all providers.
     */
    suspend fun decode(vin: String): Map<String, String>? {
        try {
            val specsResponse = api.getSpecs(BuildConfig.CARSXE_API_KEY, vin)
            if (specsResponse.isSuccessful && specsResponse.body()?.success == true) {
                val data = specsResponse.body()!!
                val attrs = data.attributes
                val deep = data.deepdata

                if (!attrs?.make.isNullOrBlank()) {
                    return buildResultMap(
                        make = attrs.make,
                        model = attrs.model ?: deep?.get("Model"),
                        year = attrs.year ?: deep?.get("Model Year"),
                        fuel = attrs.fuelType ?: deep?.get("Fuel Type - Primary"),
                        transmission = attrs.transmission ?: attrs.transmissionShort,
                        vehicleType = attrs.type ?: deep?.get("Vehicle Type") ?: deep?.get("Body Class")
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("VinDecoder", "Specs API failed", e)
        }

        try {
            val intlResponse = api.getInternational(BuildConfig.CARSXE_API_KEY, vin)
            if (intlResponse.isSuccessful && intlResponse.body()?.success == true) {
                val attrs = intlResponse.body()?.attributes
                if (!attrs?.make.isNullOrBlank()) {
                    return buildResultMap(
                        make = attrs.make,
                        model = attrs.model,
                        year = attrs.year,
                        fuel = attrs.fuelType,
                        transmission = attrs.gears,
                        vehicleType = attrs.productType ?: attrs.body
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("VinDecoder", "Intl API failed", e)
        }

        try {
            val nhtsaResponse = api.getNhtsa(vin)
            if (nhtsaResponse.isSuccessful) {
                val result = nhtsaResponse.body()?.results?.firstOrNull()
                if (result != null && !result.make.isNullOrBlank()) {
                    return buildResultMap(
                        make = result.make,
                        model = result.model,
                        year = result.year,
                        fuel = result.fuelType,
                        transmission = result.transmission,
                        vehicleType = result.vehicleType
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("VinDecoder", "NHTSA API failed", e)
        }

        return null
    }

    /**
     * Assembles raw string data into a structured map with internal type mappings
     * @return A map of formatted vehicle attributes and category IDs
     */
    private fun buildResultMap(
        make: String?, model: String?, year: String?,
        fuel: String?, transmission: String?, vehicleType: String?
    ): Map<String, String> {
        val result = mutableMapOf<String, String>()

        make?.takeIf { it.isNotBlank() }?.let { result["make"] = formatName(it) }
        model?.takeIf { it.isNotBlank() }?.let { result["model"] = formatName(it) }
        year?.takeIf { it.isNotBlank() }?.let { result["year"] = it }

        val fuelId = mapFuelType(fuel)
        val transportId = mapTransportType(vehicleType)
        val transmissionId = mapTransmission(transmission, fuelId)

        transportId?.let { result["transportTypeId"] = it }
        fuelId?.let { result["fuelTypeId"] = it }
        transmissionId?.let { result["transmissionTypeId"] = it }

        return result
    }

    /**
     * Standardizes text by capitalizing the first letter of each word
     */
    private fun formatName(text: String): String {
        return text.lowercase().split(" ").joinToString(" ") {
            it.replaceFirstChar { char -> char.uppercase() }
        }
    }

    /**
     * Extracts engine displacement in liters from a raw description string
     */
    private fun extractEngineLiters(raw: String?): String? {
        if (raw == null) return null
        val regex = Regex("(\\d+\\.\\d+)L?")
        val match = regex.find(raw)
        return match?.groupValues?.get(1)
    }

    /**
     * Maps raw vehicle type strings to internal Transport Type IDs
     */
    private fun mapTransportType(raw: String?): String? {
        if (raw == null) return null
        val lower = raw.lowercase()
        return when {
            "motorcycle" in lower || "moto" in lower -> "2"
            "truck" in lower || "pickup" in lower -> "3"
            "bus" in lower || "omnibus" in lower -> "4"
            "bicycle" in lower || "bike" in lower -> "5"
            "atv" in lower || "utv" in lower || "terrain" in lower -> "6"
            else -> "1"
        }
    }

    /**
     * Maps raw fuel description strings to internal Fuel Type IDs
     */
    private fun mapFuelType(raw: String?): String? {
        val input = raw?.lowercase() ?: return null

        return when {
            input.containsAny("hybrid", "hev", "phev", "plug-in", "mhev", "mild hybrid") -> "4"
            input.containsAny("electric", "battery", "bev", " ev", "zcev") -> "3"
            input.containsAny("diesel", "biodiesel", "hvo") -> "2"
            input.containsAny("gasoline", "petrol", "gas", "flex", "e85", "unleaded") -> "1"
            input.containsAny("lpg", "propane", "butane", "liquid petroleum") -> "5"
            input.containsAny("cng", "natural gas", "methane", "ngv") -> "6"
            input.containsAny("hydrogen", "fuel cell", "fcev") -> "7"
            input.containsAny("none", "n/a", "not applicable") -> "8"

            else -> null
        }
    }

    /**
     * Maps raw transmission description strings to internal Transmission Type IDs
     */
    private fun mapTransmission(raw: String?, mappedFuelId: String?): String? {
        val input = raw?.lowercase() ?: ""

        if (mappedFuelId == "3" && (input.isBlank() || input.containsAny("1-speed", "single", "direct"))) {
            return "5"
        }

        if (input.isBlank()) return null

        return when {
            input.containsAny("dct", "dual clutch", "automated manual", "dsg", "pdk", "s-tronic", "powershift", "robot", "edc") -> "4"
            input.containsAny("cvt", "continuously variable", "e-cvt", "multitronic", "variable speed") -> "3"
            input.containsAny("1-speed", "single speed", "direct drive", "fixed gear", "reducer") -> "5"
            input.containsAny("auto", "a/t", "tiptronic", "steptronic", "torque converter", "zf", "hydramatic") -> "2"
            input.containsAny("manual", "m/t", "stick shift", "hand shift") -> "1"
            input.containsAny("derailleur", "internal gear") -> "6"
            input.containsAny("none", "n/a") -> "7"

            else -> null
        }
    }

    /**
     * Extension function to check if a string contains any of the provided keywords
     */
    private fun String.containsAny(vararg keywords: String): Boolean {
        return keywords.any { this.contains(it) }
    }

}