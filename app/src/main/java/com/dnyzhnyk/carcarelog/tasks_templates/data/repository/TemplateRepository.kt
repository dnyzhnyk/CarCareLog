package com.dnyzhnyk.carcarelog.tasks_templates.data.repository

import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.dnyzhnyk.carcarelog.tasks_templates.data.network.TemplateApi
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse

/**
 * Repository responsible for managing data operations related to task templates and maintenance categories.
 * @property api The [TemplateApi] interface used to make network requests
 */
class TemplateRepository(private val api: TemplateApi) {

    /**
     * Fetches the list of all available task templates from the server
     * @return A [NetworkResult] containing a list of [TemplateResponse]
     */
    suspend fun getTemplates(): NetworkResult<List<TemplateResponse>> {
        return try {
            val response = api.getTemplates()
            if (response.isSuccessful) {
                NetworkResult.Success(response.body() ?: emptyList())
            } else {
                NetworkResult.Error("Server error: ${response.code()}")
            }
        } catch (e: Exception) {
            NetworkResult.Error("Network error", e)
        }
    }

    /**
     * Creates and saves a new task template to the server
     * @param request The [TemplateRequest] containing the data for the new template
     * @return A [NetworkResult] of [Unit] indicating success, or an error message on failure
     */
    suspend fun saveTemplate(request: TemplateRequest): NetworkResult<Unit> {
        return try {
            val response = api.saveTemplate(request)
            if (response.isSuccessful) NetworkResult.Success(Unit)
            else NetworkResult.Error("Failed to save template")
        } catch (e: Exception) {
            NetworkResult.Error("Network error", e)
        }
    }

    /**
     * Updates an existing task template on the server
     * @param id The unique identifier of the template to update
     * @param request The [TemplateRequest] containing the updated template data
     * @return A [NetworkResult] of [Unit] indicating success, or an error message on failure
     */
    suspend fun updateTemplate(id: Int, request: TemplateRequest): NetworkResult<Unit> {
        return try {
            val response = api.updateTemplate(id, request)
            if (response.isSuccessful) NetworkResult.Success(Unit)
            else NetworkResult.Error("Failed to update template")
        } catch (e: Exception) {
            NetworkResult.Error("Network error", e)
        }
    }

    /**
     * Deletes a specific task template from the server
     * @param id The unique identifier of the template to delete
     * @return A [NetworkResult] of [Unit] indicating success, or an error message on failure
     */
    suspend fun deleteTemplate(id: Int): NetworkResult<Unit> {
        return try {
            val response = api.deleteTemplate(id)
            if (response.isSuccessful) NetworkResult.Success(Unit)
            else NetworkResult.Error("Failed to delete template")
        } catch (e: Exception) {
            NetworkResult.Error("Network error", e)
        }
    }

    /**
     * Fetches the list of all maintenance categories from the server
     * @return A [NetworkResult] containing a list of [CategoryResponse]
     */
    suspend fun getCategories(): NetworkResult<List<CategoryResponse>> {
        return try {
            val response = api.getCategories()
            if (response.isSuccessful) NetworkResult.Success(response.body() ?: emptyList())
            else NetworkResult.Error("Failed to load categories")
        } catch (e: Exception) {
            NetworkResult.Error("Network error", e)
        }
    }

    /**
     * Creates a new maintenance category on the server
     * @param name The name of the category to be created
     * @return A [NetworkResult] containing the created [CategoryResponse]
     */
    suspend fun createCategory(name: String): NetworkResult<CategoryResponse> {
        return try {
            val response = api.createCategory(mapOf("name" to name))
            if (response.isSuccessful && response.body() != null) {
                NetworkResult.Success(response.body()!!)
            } else NetworkResult.Error("Failed to create category")
        } catch (e: Exception) {
            NetworkResult.Error("Network error", e)
        }
    }

    /**
     * Deletes a specific maintenance category from the server
     * @param id The unique identifier of the category to delete
     * @return A [NetworkResult] indicating success, or an error message on failure
     */
    suspend fun deleteCategory(id: Int): NetworkResult<Unit> {
        return try {
            val response = api.deleteCategory(id)
            if (response.isSuccessful) NetworkResult.Success(Unit)
            else NetworkResult.Error("Failed to delete category")
        } catch (e: Exception) {
            NetworkResult.Error("Network error", e)
        }
    }

}