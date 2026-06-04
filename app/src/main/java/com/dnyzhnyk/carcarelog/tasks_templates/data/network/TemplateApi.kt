package com.dnyzhnyk.carcarelog.tasks_templates.data.network

import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateRequest
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_data.CategoryResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/**
 * Retrofit API interface for managing task templates and maintenance categories
 */
interface TemplateApi {

    @GET("templates")
    suspend fun getTemplates(): Response<List<TemplateResponse>>

    @POST("templates")
    suspend fun saveTemplate(@Body request: TemplateRequest): Response<Unit>

    @PUT("templates/{id}")
    suspend fun updateTemplate(@Path("id") id: Int, @Body request: TemplateRequest): Response<Unit>

    @DELETE("templates/{id}")
    suspend fun deleteTemplate(@Path("id") id: Int): Response<Unit>

    @GET("maintenance/categories")
    suspend fun getCategories(): Response<List<CategoryResponse>>

    @POST("maintenance/categories")
    suspend fun createCategory(@Body request: Map<String, String>): Response<CategoryResponse>

    @DELETE("maintenance/categories/{id}")
    suspend fun deleteCategory(@Path("id") id: Int): Response<Unit>

}