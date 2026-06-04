package com.dnyzhnyk.carcarelog.vehicles_tasks.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskPhoto

class TaskPhotosAdapter(
    private val onAddClicked: () -> Unit,
    private val onPhotoClicked: (TaskPhoto, Int) -> Unit
) : RecyclerView.Adapter<TaskPhotosAdapter.PhotoViewHolder>() {

    val photos = mutableListOf<TaskPhoto>()
    private val MAX_PHOTOS = 10

    class PhotoViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivPhoto: ImageView = view.findViewById(R.id.ivPhoto)
        val ivAdd: ImageView = view.findViewById(R.id.ivAdd)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PhotoViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_task_photo, parent, false)
        return PhotoViewHolder(view)
    }

    override fun onBindViewHolder(holder: PhotoViewHolder, position: Int) {
        if (position == 0 && photos.size < MAX_PHOTOS) {
            holder.ivPhoto.setImageDrawable(null)
            holder.ivAdd.visibility = View.VISIBLE
            holder.itemView.setOnClickListener { onAddClicked() }
        } else {
            holder.ivAdd.visibility = View.GONE
            val photoIndex = if (photos.size < MAX_PHOTOS) position - 1 else position
            val photo = photos[photoIndex]

            if (photo.localUri != null) {
                Glide.with(holder.itemView.context)
                    .load(photo.localUri)
                    .centerCrop()
                    .into(holder.ivPhoto)
            } else if (photo.remoteUrl != null) {
                Glide.with(holder.itemView.context)
                    .load(photo.remoteUrl)
                    .centerCrop()
                    .into(holder.ivPhoto)
            }

            holder.itemView.setOnClickListener { onPhotoClicked(photo, photoIndex) }
        }
    }

    override fun getItemCount(): Int {
        return if (photos.size < MAX_PHOTOS) photos.size + 1 else MAX_PHOTOS
    }

    fun addPhoto(uri: android.net.Uri) {
        if (photos.size < MAX_PHOTOS) {
            photos.add(TaskPhoto(localUri = uri))
            notifyDataSetChanged()
        }
    }

    fun removePhoto(index: Int) {
        photos.removeAt(index)
        notifyDataSetChanged()
    }

}