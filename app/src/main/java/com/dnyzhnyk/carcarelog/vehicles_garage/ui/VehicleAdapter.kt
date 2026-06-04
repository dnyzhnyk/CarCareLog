package com.dnyzhnyk.carcarelog.vehicles_garage.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat.getString
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.FuelType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransmissionType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_types.TransportType
import com.dnyzhnyk.carcarelog.vehicles_garage.data.model.vehicle_data.VehicleResponse
import com.google.android.material.color.MaterialColors

/**
 * Adapter for displaying a list of vehicles in the garage
 * @property onOptionsClicked Callback triggered when the options button is clicked
 * @property onVehicleClicked Callback triggered when the vehicle item is clicked
 */
class VehicleAdapter(
    private val onOptionsClicked: (VehicleResponse) -> Unit,
    private val onVehicleClicked: (VehicleResponse) -> Unit
) : ListAdapter<VehicleResponse, VehicleAdapter.VehicleViewHolder>(VehicleDiffCallback()) {

    private val expandedVehicleIds = mutableSetOf<Int>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VehicleViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_vehicle, parent, false)
        return VehicleViewHolder(view)
    }

    override fun onBindViewHolder(holder: VehicleViewHolder, position: Int) {
        val vehicle = getItem(position)
        val isExpanded = expandedVehicleIds.contains(vehicle.id)
        holder.bind(vehicle, isExpanded)
    }

    /**
     * Resolves the appropriate vector icon ID based on the transport type
     * @param transportId The ID of the currently selected transport type
     * @return Drawable resource ID of the icon
     */
    @DrawableRes
    private fun getPlaceholderIconForTransport(transportId: Int): Int {
        return when (transportId) {
            1 -> R.drawable.ic_car
            2 -> R.drawable.ic_motorcycle
            3 -> R.drawable.ic_truck
            4 -> R.drawable.ic_bus
            5 -> R.drawable.ic_bicycle
            6 -> R.drawable.ic_atv
            else -> R.drawable.ic_car
        }
    }

    /**
     * ViewHolder class for a single vehicle card
     */
    inner class VehicleViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivCarImage: ImageView = itemView.findViewById(R.id.ivCarImage)
        private val tvCarName: TextView = itemView.findViewById(R.id.tvCarName)
        private val tvOdometer: TextView = itemView.findViewById(R.id.tvOdometer)
        private val tvYearShort: TextView = itemView.findViewById(R.id.tvYearShort)
        private val tvMake: TextView = itemView.findViewById(R.id.tvMake)
        private val tvModel: TextView = itemView.findViewById(R.id.tvModel)
        private val tvTransportType: TextView = itemView.findViewById(R.id.tvTransportType)
        private val tvTransmission: TextView = itemView.findViewById(R.id.tvTransmission)
        private val tvFuel: TextView = itemView.findViewById(R.id.tvFuel)
        private val btnOptions: ImageButton = itemView.findViewById(R.id.btnCarOptions)
        private val btnExpand: ImageButton = itemView.findViewById(R.id.btnExpand)
        private val llExpandedContent: LinearLayout = itemView.findViewById(R.id.llExpandedContent)
        private val rowTransportType: LinearLayout = itemView.findViewById(R.id.rowTransportType)
        private val rowTransmission: LinearLayout = itemView.findViewById(R.id.rowTransmission)
        private val rowFuel: LinearLayout = itemView.findViewById(R.id.rowFuel)

        /**
         * Binds vehicle data to the UI components
         * @param vehicle The vehicle data object
         * @param isExpanded Indicates whether the detailed view is currently expanded
         */
        fun bind(vehicle: VehicleResponse, isExpanded: Boolean) {
            bindTexts(vehicle)
            bindTypes(vehicle)
            bindImage(vehicle)
            bindExpandedState(isExpanded)
            bindListeners(vehicle)
        }

        private fun bindTexts(vehicle: VehicleResponse) {
            val context = itemView.context

            tvCarName.text = vehicle.name ?: "${vehicle.make} ${vehicle.model}"
            tvOdometer.text = context.getString(R.string.odometer_km, vehicle.odometer.toString())
            tvMake.text = vehicle.make
            tvModel.text = vehicle.model

            tvYearShort.visibility = if (vehicle.yearProduced != 0) View.VISIBLE else View.GONE
            tvYearShort.text = vehicle.yearProduced.toString()
        }

        private fun bindTypes(vehicle: VehicleResponse) {
            val context = itemView.context
            val transportType = TransportType.fromId(vehicle.transportTypeId)
            val transmissionType = TransmissionType.fromId(vehicle.transmissionTypeId)
            val fuelType = FuelType.fromId(vehicle.fuelTypeId)

            tvTransportType.text = transportType?.let { context.getString(it.nameResId) }
            tvTransmission.text = transmissionType?.let { context.getString(it.nameResId) }
            tvFuel.text = fuelType?.let { context.getString(it.nameResId) }

            rowTransportType.visibility = if (transportType != null) View.VISIBLE else View.GONE
            rowTransmission.visibility = if (transmissionType != null) View.VISIBLE else View.GONE
            rowFuel.visibility = if (fuelType != null) View.VISIBLE else View.GONE
        }

        private fun bindImage(vehicle: VehicleResponse) {
            val placeholderIcon = getPlaceholderIconForTransport(vehicle.transportTypeId)

            if (vehicle.imageUrl.isNullOrEmpty()) {
                ivCarImage.dispose()
                ivCarImage.scaleType = ImageView.ScaleType.FIT_CENTER
                ivCarImage.setImageResource(placeholderIcon)

                val color = MaterialColors.getColor(itemView, R.attr.contrastTextColor)
                ivCarImage.imageTintList = ColorStateList.valueOf(color)
            } else {
                ivCarImage.imageTintList = null

                val stableCacheKey = vehicle.imageUrl.substringBefore("?")

                ivCarImage.load(vehicle.imageUrl) {
                    crossfade(true)
                    placeholder(placeholderIcon)
                    error(placeholderIcon)

                    memoryCacheKey(stableCacheKey)
                    diskCacheKey(stableCacheKey)

                    listener(
                        onStart = {
                            ivCarImage.scaleType = ImageView.ScaleType.FIT_CENTER
                        },
                        onSuccess = { _, _ ->
                            ivCarImage.setPadding(0, 0, 0, 0)
                            ivCarImage.scaleType = ImageView.ScaleType.CENTER_CROP
                        },
                        onError = { _, _ ->
                            ivCarImage.scaleType = ImageView.ScaleType.FIT_CENTER
                        }
                    )
                }
            }
        }

        private fun bindExpandedState(isExpanded: Boolean) {
            llExpandedContent.visibility = if (isExpanded) View.VISIBLE else View.GONE
            btnExpand.rotation = if (isExpanded) 180f else 0f
        }

        private fun bindListeners(vehicle: VehicleResponse) {
            btnExpand.setOnClickListener {
                if (expandedVehicleIds.contains(vehicle.id)) {
                    expandedVehicleIds.remove(vehicle.id)
                } else {
                    expandedVehicleIds.add(vehicle.id)
                }
                notifyItemChanged(bindingAdapterPosition)
            }

            btnOptions.setOnClickListener { onOptionsClicked(vehicle) }
            itemView.setOnClickListener { onVehicleClicked(vehicle) }
        }
    }

    /**
     * Utility class for calculating the difference between two lists of vehicles
     */
    class VehicleDiffCallback : DiffUtil.ItemCallback<VehicleResponse>() {
        override fun areItemsTheSame(oldItem: VehicleResponse, newItem: VehicleResponse): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: VehicleResponse, newItem: VehicleResponse): Boolean {
            return oldItem == newItem
        }
    }

}