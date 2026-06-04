package com.dnyzhnyk.carcarelog.vehicles_tasks.data.repository

import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.UploadUrlResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.network.MaintenanceApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

/**
 * Repository responsible for managing vehicle maintenance data
 * @property api The Retrofit API service for maintenance operations
 */
class TasksRepository(private val api: MaintenanceApi) {

    /**
     * Fetches all maintenance entries for a specific vehicle
     */
    suspend fun getEntries(vehicleId: Int): NetworkResult<List<TaskResponse>> = safeApiCall {
        api.getMaintenanceEntries(vehicleId)
    }

    /**
     * Fetches all maintenance entries across all vehicles
     */
    suspend fun getAllEntries(): NetworkResult<List<TaskResponse>> = safeApiCall {
        api.getAllEntries()
    }

    /**
     * Adds a new maintenance record
     */
    suspend fun addEntry(request: TaskRequest): NetworkResult<Unit> = safeApiCall {
        api.addMaintenanceEntry(request)
    }

    /**
     * Updates an existing maintenance record by its ID
     */
    suspend fun updateEntry(id: Int, request: TaskRequest): NetworkResult<Unit> = safeApiCall {
        api.updateEntry(id, request)
    }

    /**
     * Deletes a maintenance record by its ID
     */
    suspend fun deleteEntry(id: Int): NetworkResult<Unit> = safeApiCall {
        api.deleteEntry(id)
    }

    /**
     * Retrieves the list of available maintenance categories
     */
    suspend fun getCategories(): NetworkResult<List<CategoryResponse>> = safeApiCall {
        api.getCategories()
    }

    /**
     * Creates a new custom category
     * @param request A map containing category details
     */
    suspend fun createCategory(request: Map<String, String>): NetworkResult<CategoryResponse> = safeApiCall {
        api.createCategory(request)
    }

    /**
     * Retrieves all maintenance task templates
     */
    suspend fun getTemplates(): NetworkResult<List<TemplateResponse>> = safeApiCall {
        api.getTemplates()
    }

    /**
     * Creates a new task template for future use
     */
    suspend fun createTemplate(request: TemplateRequest): NetworkResult<Unit> = safeApiCall {
        api.createTemplate(request)
    }

    /**
     * Updates an existing task template
     */
    suspend fun updateTemplate(id: Int, request: TemplateRequest): NetworkResult<Unit> = safeApiCall {
        api.updateTemplate(id, request)
    }

    /**
     * Requests a pre-signed URL for uploading attachments
     */
    suspend fun getUploadUrl(): NetworkResult<UploadUrlResponse> = safeApiCall {
        api.getUploadUrl()
    }

    /**
     * A helper function to execute API calls safely on the IO dispatcher
     * Handles exceptions and transforms [Response] into [NetworkResult]
     */
    private suspend fun <T> safeApiCall(apiCall: suspend () -> Response<T>): NetworkResult<T> {
        return withContext(Dispatchers.IO) {
            try {
                val response = apiCall()
                if (response.isSuccessful) {
                    val body = response.body()
                    @Suppress("UNCHECKED_CAST")
                    if (body != null) NetworkResult.Success(body) else NetworkResult.Success(Unit as T)
                } else {
                    NetworkResult.Error("Server Error: ${response.code()} ${response.message()}")
                }
            } catch (e: Exception) {
                NetworkResult.Error("Network failure: ${e.localizedMessage ?: "Unknown error"}", e)
            }
        }
    }

    /**
     * Deletes a maintenance category by its ID
     */
    suspend fun deleteCategory(id: Int): NetworkResult<Unit> {
        return try {
            val response = api.deleteCategory(id)
            if (response.isSuccessful) {
                NetworkResult.Success(Unit)
            } else {
                NetworkResult.Error("Failed to delete category")
            }
        } catch (e: Exception) {
            NetworkResult.Error("Network error", e)
        }
    }

}