package com.dnyzhnyk.carcarelog.tasks_templates.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse

/**
 * Adapter for displaying a list of Task Templates in a RecyclerView
 * Utilizes [ListAdapter] and [DiffUtil] for efficient list updates
 * @property onTemplateClick Callback triggered when a template item is tapped
 */
class TemplatesAdapter(
    private val onTemplateClick: (TemplateResponse) -> Unit
) : ListAdapter<TemplateResponse, TemplatesAdapter.ViewHolder>(TemplateDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_template, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    /**
     * ViewHolder for binding individual [TemplateResponse] data to the UI
     */
    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTitle: TextView = itemView.findViewById(R.id.tvTemplateTitle)
        private val tvDesc: TextView = itemView.findViewById(R.id.tvTemplateDesc)

        init {
            itemView.setOnClickListener {
                if (adapterPosition != RecyclerView.NO_POSITION) {
                    onTemplateClick(getItem(adapterPosition))
                }
            }
        }

        fun bind(template: TemplateResponse) {
            tvTitle.text = template.title

            if (template.description.isNullOrBlank()) {
                tvDesc.visibility = View.GONE
            } else {
                tvDesc.text = template.description
                tvDesc.visibility = View.VISIBLE
            }
        }
    }

    /**
     * DiffUtil callback for calculating structural changes between old and new template lists
     */
    class TemplateDiffCallback : DiffUtil.ItemCallback<TemplateResponse>() {
        override fun areItemsTheSame(oldItem: TemplateResponse, newItem: TemplateResponse): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: TemplateResponse, newItem: TemplateResponse): Boolean {
            return oldItem == newItem
        }
    }

}