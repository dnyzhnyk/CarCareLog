package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * RecyclerView adapter for displaying a list of maintenance tasks
 * @property onOptionsClicked Callback triggered when an action is selected from the options menu or item click
 */
class AllTasksAdapter(
    private val onOptionsClicked: (TaskResponse, MenuItemType) -> Unit
) : ListAdapter<TaskResponse, AllTasksAdapter.ViewHolder>(MaintenanceDiffCallback()) {

    enum class MenuItemType { EDIT, COMPLETE, DELETE, DETAILS }

    /** Map linking vehicle IDs to their string names */
    var vehiclesMap: Map<Int, String> = emptyMap()

    /** Map linking vehicle IDs to their current odometer readings */
    var vehicleOdometerMap: Map<Int, Int> = emptyMap()

    private val expandedTaskIds = mutableSetOf<Int>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_task, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val entry = getItem(position)
        val isExpanded = expandedTaskIds.contains(entry.id)
        holder.bind(entry, isExpanded)
    }

    /**
     * ViewHolder class for binding task data to the UI components
     */
    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val vStatusStripe: View = itemView.findViewById(R.id.vStatusStripe)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
        private val tvVehicleName: TextView = itemView.findViewById(R.id.tvVehicleName)
        private val tvDate: TextView = itemView.findViewById(R.id.tvDate)
        private val tvMileage: TextView = itemView.findViewById(R.id.tvMileage)

        private val btnOptions: ImageButton = itemView.findViewById(R.id.btnOptions)
        private val btnExpand: ImageButton = itemView.findViewById(R.id.btnExpand)
        private val llExpandedContent: LinearLayout = itemView.findViewById(R.id.llExpandedContent)

        private val tvDescription: TextView = itemView.findViewById(R.id.tvDescription)
        private val tvSubItems: TextView = itemView.findViewById(R.id.tvSubItems)
        private val tvPrice: TextView = itemView.findViewById(R.id.tvPrice)

        /**
         * Orchestrates the binding of all task data to the view
         * @param entry The task data object
         * @param isExpanded Whether the item is currently expanded to show details
         */
        fun bind(entry: TaskResponse, isExpanded: Boolean) {
            val currencySymbol = getCurrencySymbol(itemView.context)

            bindHeader(entry)
            bindUrgency(entry)
            bindExpandedContent(entry, isExpanded, currencySymbol)
            bindMenu(entry)
            bindListeners(entry)
        }

        /**
         * Extracts the currency symbol from SharedPreferences
         * @param context View context
         * @return The formatted currency symbol
         */
        private fun getCurrencySymbol(context: Context): String {
            val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            val fullCurrency = prefs.getString("selected_currency", "UAH (₴)") ?: "UAH (₴)"
            return if (fullCurrency.contains("(")) {
                fullCurrency.substringAfter("(").substringBefore(")")
            } else "₴"
        }

        /**
         * Binds primary header texts including title, vehicle name, date, and mileage
         * @param entry The task data object
         */
        private fun bindHeader(entry: TaskResponse) {
            val context = itemView.context
            tvTitle.text = entry.title

            val vehicleName = vehiclesMap[entry.vehicleId]
            if (vehicleName.isNullOrBlank()) {
                tvVehicleName.visibility = View.GONE
            } else {
                tvVehicleName.text = vehicleName
                tvVehicleName.visibility = View.VISIBLE
            }

            val dateToShow = if (entry.isCompleted) entry.date else entry.targetDate
            val mileageToShow = if (entry.isCompleted) entry.mileage else entry.targetMileage

            tvDate.text = formatIsoDate(dateToShow)

            if (mileageToShow != null && mileageToShow > 0) {
                tvMileage.text = context.getString(R.string.odometer_km, mileageToShow.toString())
                tvMileage.visibility = View.VISIBLE
            } else {
                tvMileage.visibility = View.GONE
            }
        }

        /**
         * Calculates and sets the urgency color indicator stripe based on deadlines
         * @param entry The task data object
         */
        private fun bindUrgency(entry: TaskResponse) {
            val currentMileage = vehicleOdometerMap[entry.vehicleId] ?: 0
            val status = CriticalityHelper.calculateStatus(itemView.context, entry, currentMileage)
            val colorRes = ContextCompat.getColor(itemView.context, status.level.colorRes)
            vStatusStripe.setBackgroundColor(colorRes)
        }

        /**
         * Binds the expanded view section, including description, price, and custom sub-items
         * @param entry The task data object
         * @param isExpanded Current toggle state
         * @param currencySymbol Current localized currency symbol
         */
        private fun bindExpandedContent(entry: TaskResponse, isExpanded: Boolean, currencySymbol: String) {
            val context = itemView.context

            llExpandedContent.visibility = if (isExpanded) View.VISIBLE else View.GONE
            btnExpand.rotation = if (isExpanded) 180f else 0f

            // Description
            if (entry.description.isNullOrBlank()) {
                tvDescription.visibility = View.GONE
            } else {
                tvDescription.text = context.getString(R.string.notes_format, entry.description)
                tvDescription.visibility = View.VISIBLE
            }

            // Sub-items
            if (entry.customFields.isEmpty()) {
                tvSubItems.visibility = View.GONE
            } else {
                val itemsText = entry.customFields.joinToString("\n") { field ->
                    val q = field.quantity ?: 1.0
                    val p = field.price ?: 0.0

                    val qtyStr = if (q % 1 == 0.0) q.toInt().toString() else q.toString()
                    val priceStr = if (p % 1 == 0.0) p.toInt().toString() else p.toString()

                    context.getString(R.string.subitem_format, field.name, qtyStr, priceStr, currencySymbol)
                }
                tvSubItems.text = itemsText
                tvSubItems.visibility = View.VISIBLE
            }

            // Total Price
            val price = entry.totalPrice
            if (price > 0) {
                val priceStr = if (price % 1 == 0.0) price.toInt().toString() else price.toString()
                tvPrice.text = context.getString(R.string.price_format, priceStr, currencySymbol)
                tvPrice.visibility = View.VISIBLE
            } else {
                tvPrice.visibility = View.GONE
            }
        }

        /**
         * Generates the popup menu for editing, completing, or deleting the task
         * @param entry The task data object
         */
        private fun bindMenu(entry: TaskResponse) {
            val context = itemView.context
            btnOptions.setOnClickListener { view ->
                val popup = PopupMenu(context, view)
                popup.menu.add(0, 1, 0, context.getString(R.string.edit))

                if (!entry.isCompleted) {
                    popup.menu.add(0, 2, 1, context.getString(R.string.complete_task))
                }

                popup.menu.add(0, 3, 2, context.getString(R.string.delete))

                popup.setOnMenuItemClickListener { menuItem ->
                    when (menuItem.itemId) {
                        1 -> onOptionsClicked(entry, MenuItemType.EDIT)
                        2 -> onOptionsClicked(entry, MenuItemType.COMPLETE)
                        3 -> onOptionsClicked(entry, MenuItemType.DELETE)
                    }
                    true
                }
                popup.show()
            }
        }

        /**
         * Sets up generic click listeners for expanding the card or viewing details
         * @param entry The task data object
         */
        private fun bindListeners(entry: TaskResponse) {
            btnExpand.setOnClickListener {
                if (expandedTaskIds.contains(entry.id)) {
                    expandedTaskIds.remove(entry.id)
                } else {
                    expandedTaskIds.add(entry.id)
                }
                notifyItemChanged(bindingAdapterPosition)
            }

            itemView.setOnClickListener {
                onOptionsClicked(entry, MenuItemType.DETAILS)
            }
        }

        /**
         * Formats an ISO-8601 date string to a localized display format
         * @param isoString The raw ISO date string from the backend
         * @return Formatted date string, or a fallback message if parsing fails
         */
        private fun formatIsoDate(isoString: String?): String {
            val fallbackText = itemView.context.getString(R.string.date_not_specified)
            if (isoString.isNullOrBlank()) return fallbackText

            return try {
                val dateOnly = isoString.take(10)
                val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val displayFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
                val date = isoFormat.parse(dateOnly)
                date?.let { displayFormat.format(it) } ?: isoString
            } catch (e: Exception) {
                isoString
            }
        }
    }

    /**
     * DiffUtil callback for efficiently calculating structural changes in the task list
     */
    class MaintenanceDiffCallback : DiffUtil.ItemCallback<TaskResponse>() {
        override fun areItemsTheSame(oldItem: TaskResponse, newItem: TaskResponse): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: TaskResponse, newItem: TaskResponse): Boolean {
            return oldItem == newItem
        }
    }

}