package com.dnyzhnyk.carcarelog.auth.data.network

import com.dnyzhnyk.carcarelog.auth.data.model.FcmTokenRequest
import com.dnyzhnyk.carcarelog.auth.data.model.PushPreferenceRequest
import com.dnyzhnyk.carcarelog.auth.data.model.SyncUserRequest
import com.dnyzhnyk.carcarelog.auth.data.model.UpdateAvatarRequest
import com.dnyzhnyk.carcarelog.auth.data.model.UpdateUsernameRequest
import com.dnyzhnyk.carcarelog.auth.data.model.UserProfileResponse
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Url

/**
 * Interface defining API endpoints for user profile management
 */
interface UserApiService {

    @GET("profile")
    suspend fun getProfile(@Header("Authorization") token: String): UserProfileResponse

    @PUT("profile/username")
    suspend fun updateUsername(
        @Header("Authorization") token: String,
        @Body request: UpdateUsernameRequest
    ): Response<Unit>

    @GET("profile/avatar-upload-url")
    suspend fun getAvatarUploadUrl(@Header("Authorization") token: String): Map<String, String>

    @PUT("profile/avatar")
    suspend fun updateAvatarKey(
        @Header("Authorization") token: String,
        @Body request: UpdateAvatarRequest
    ): Response<Unit>

    @PUT
    suspend fun uploadToS3(
        @Url url: String,
        @Body image: RequestBody
    ): Response<Unit>

    @POST("profile/sync")
    suspend fun syncUser(
        @Header("Authorization") token: String,
        @Body request: SyncUserRequest
    ): Response<Unit>

    @PUT("profile/push-preference")
    suspend fun updatePushPreference(
        @Header("Authorization") token: String,
        @Body request: PushPreferenceRequest
    ): Response<Unit>

    @POST("profile/fcm-token")
    suspend fun syncFcmToken(
        @Header("Authorization") token: String,
        @Body request: FcmTokenRequest
    ): Response<Unit>

}