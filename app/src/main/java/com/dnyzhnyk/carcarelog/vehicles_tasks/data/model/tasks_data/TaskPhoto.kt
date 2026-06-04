package com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data

import android.net.Uri

data class TaskPhoto(
    val localUri: Uri? = null,
    val remoteKey: String? = null,
    val remoteUrl: String? = null
)