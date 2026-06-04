package com.dnyzhnyk.carcarelog.vehicles_tasks.data.network

import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.TaskRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.UploadUrlResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/**
 * Retrofit API interface for managing vehicle maintenance data
 */
interface MaintenanceApi {

    @GET("maintenance/vehicle/{vehicleId}")
    suspend fun getMaintenanceEntries(@Path("vehicleId") vehicleId: Int): Response<List<TaskResponse>>

    @POST("maintenance")
    suspend fun addMaintenanceEntry(@Body request: TaskRequest): Response<Unit>

    @GET("maintenance/categories")
    suspend fun getCategories(): Response<List<CategoryResponse>>

    @PUT("maintenance/{id}")
    suspend fun updateEntry(@Path("id") id: Int, @Body request: TaskRequest): Response<Unit>

    @DELETE("maintenance/{id}")
    suspend fun deleteEntry(@Path("id") id: Int): Response<Unit>

    @POST("maintenance/categories")
    suspend fun createCategory(@Body request: Map<String, String>): Response<CategoryResponse>

    @GET("templates")
    suspend fun getTemplates(): Response<List<TemplateResponse>>

    @POST("templates")
    suspend fun createTemplate(@Body request: TemplateRequest): Response<Unit>

    @PUT("templates/{id}")
    suspend fun updateTemplate(@Path("id") id: Int, @Body request: TemplateRequest): Response<Unit>

    @GET("maintenance/all")
    suspend fun getAllEntries(): Response<List<TaskResponse>>

    @GET("/maintenance/upload-url")
    suspend fun getUploadUrl(): Response<UploadUrlResponse>

    @DELETE("maintenance/categories/{id}")
    suspend fun deleteCategory(@Path("id") id: Int): Response<Unit>

}