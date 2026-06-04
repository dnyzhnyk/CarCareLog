package com.dnyzhnyk.carcarelog.vehicles_garage.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dnyzhnyk.carcarelog.R

/**
 * Adapter for displaying a list of [CarouselItem] in a horizontal carousel-style RecyclerView
 * Utilizes [ListAdapter] for efficient background difference calculation and smooth UI updates
 * @param onItemClicked Callback triggered when an item is clicked, providing the selected item's index
 */
class CarouselAdapter(
    private val onItemClicked: (Int) -> Unit
) : ListAdapter<CarouselItem, CarouselAdapter.CarouselViewHolder>(DiffCallback()) {

    /**
     * Creates and returns a new [CarouselViewHolder] by inflating the item layout
     * @param parent The ViewGroup into which the new View will be added
     * @param viewType The view type of the new View
     * @return A new initialized [CarouselViewHolder] instance
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CarouselViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_carousel, parent, false)
        return CarouselViewHolder(view)
    }

    /**
     * Binds the data of a [CarouselItem] at the specified position to the provided [CarouselViewHolder]
     * @param holder The ViewHolder which should be updated to represent the contents of the item
     * @param position The position of the item within the adapter's data set
     */
    override fun onBindViewHolder(holder: CarouselViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    /**
     * ViewHolder class for a single carousel item
     * Caches references to the icon and title views to prevent repeated layout traversals
     * @param itemView The root view of the inflated item layout
     */
    inner class CarouselViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)

        fun bind(item: CarouselItem) {
            ivIcon.setImageResource(item.iconResId)
            tvTitle.setText(item.titleResId)
            itemView.setOnClickListener { onItemClicked(bindingAdapterPosition) }
        }
    }

    /**
     * Utility class for [ListAdapter] to calculate the difference between two lists of [CarouselItem]
     * Optimizes RecyclerView updates by only redrawing items that have actually changed
     */
    class DiffCallback : DiffUtil.ItemCallback<CarouselItem>() {
        override fun areItemsTheSame(oldItem: CarouselItem, newItem: CarouselItem) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: CarouselItem, newItem: CarouselItem) = oldItem == newItem
    }

}