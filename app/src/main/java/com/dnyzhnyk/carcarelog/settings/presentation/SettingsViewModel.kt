package com.dnyzhnyk.carcarelog.settings.presentation

import android.net.Uri
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.auth.data.model.FcmTokenRequest
import com.dnyzhnyk.carcarelog.auth.data.model.PushPreferenceRequest
import com.dnyzhnyk.carcarelog.auth.data.model.UpdateAvatarRequest
import com.dnyzhnyk.carcarelog.auth.data.model.UpdateUsernameRequest
import com.dnyzhnyk.carcarelog.auth.data.model.UserProfileResponse
import com.dnyzhnyk.carcarelog.auth.data.network.UserApiService
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.utils.image.ImageManager
import com.dnyzhnyk.carcarelog.utils.network.NetworkChecker
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.dnyzhnyk.carcarelog.main.presentation.MainState
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.model.tasks_templates.TemplateResponse
import com.dnyzhnyk.carcarelog.vehicles_tasks.data.network.MaintenanceApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import retrofit2.converter.gson.GsonConverterFactory

/**
 * ViewModel for managing user settings
 */
class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val imageManager: ImageManager,
    private val networkChecker: NetworkChecker
) : ViewModel() {

    private val _state = MutableStateFlow<MainState>(MainState.Loading)
    val state: StateFlow<MainState> = _state.asStateFlow()

    val profileData = MutableLiveData<UserProfileResponse?>()
    val isUpdating = MutableLiveData(false)

    private val _actionResult = MutableSharedFlow<NetworkResult<Unit>>()
    val actionResult = _actionResult.asSharedFlow()

    private val _templatesEvent = MutableSharedFlow<NetworkResult<List<TemplateResponse>>>()
    val templatesEvent = _templatesEvent.asSharedFlow()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.BASE_URL)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    /**
     * Retrofit API service instance for user-related network operations
     */
    private val userApiService = retrofit.create(UserApiService::class.java)

    /**
     * Retrofit API service instance for maintenance-related network operations
     * Initialized with a custom [OkHttpClient] interceptor that automatically
     * attaches the user's current Bearer access token to the headers of every request
     */
    private val maintenanceApiService: MaintenanceApi by lazy {
        val okHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val token = authRepository.getAccessToken()
            val req = chain.request().newBuilder()
            if (!token.isNullOrEmpty()) req.header("Authorization", "Bearer $token")
            chain.proceed(req.build())
        }.build()

        Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MaintenanceApi::class.java)
    }

    /**
     * Verifies the current network availability and user authentication status
     */
    fun checkConnection() {
        viewModelScope.launch {
            val hasInternet = networkChecker.isNetworkAvailable()
            if (hasInternet) {
                if (authRepository.isLoggedIn()) {
                    _state.value = MainState.Online
                } else {
                    _state.value = MainState.Unauthenticated
                }
            } else {
                _state.value = MainState.Offline
            }
        }
    }

    /**
     * Loads the user profile from the server
     * @param forceRefresh If true, bypasses local cache and fetches from network.
     */
    fun loadProfile(forceRefresh: Boolean = false) {
        if (!forceRefresh && profileData.value != null) return

        val token = authRepository.getAccessToken() ?: return
        viewModelScope.launch {
            try {
                val profile = userApiService.getProfile("Bearer $token")
                profileData.postValue(profile)
            } catch (e: Exception) {
                _actionResult.emit(NetworkResult.Error("Failed to load profile", e))
            }
        }
    }

    /**
     * Updates the user's display name
     * @param newUsername The new username to be set
     */
    fun updateUsername(newUsername: String) {
        val token = authRepository.getAccessToken() ?: return
        isUpdating.postValue(true)

        viewModelScope.launch {
            try {
                val response = userApiService.updateUsername(
                    "Bearer $token",
                    UpdateUsernameRequest(newUsername)
                )
                if (response.isSuccessful) {
                    val current = profileData.value
                    profileData.postValue(current?.copy(username = newUsername))
                    _actionResult.emit(NetworkResult.Success(Unit))
                } else {
                    _actionResult.emit(NetworkResult.Error("Failed to update username"))
                }
            } catch (e: Exception) {
                _actionResult.emit(NetworkResult.Error("Network error", e))
            } finally {
                isUpdating.postValue(false)
            }
        }
    }

    /**
     * Compresses and uploads a new avatar image to S3
     * @param uri The local URI of the selected image
     */
    fun uploadAvatar(uri: Uri) {
        val token = authRepository.getAccessToken() ?: return
        isUpdating.postValue(true)

        viewModelScope.launch {
            try {
                val bytes = imageManager.resizeAndCompress(uri)
                    ?: throw Exception("Image processing failed")

                val uploadData = userApiService.getAvatarUploadUrl("Bearer $token")
                val uploadUrl = uploadData["uploadUrl"] ?: throw Exception("Invalid upload URL")
                val imageKey = uploadData["imageKey"] ?: throw Exception("Invalid image key")

                val requestBody = bytes.toRequestBody("image/jpeg".toMediaType())
                val s3Response = userApiService.uploadToS3(uploadUrl, requestBody)

                if (s3Response.isSuccessful) {
                    val updateResponse = userApiService.updateAvatarKey(
                        "Bearer $token",
                        UpdateAvatarRequest(imageKey)
                    )

                    if (updateResponse.isSuccessful) {
                        loadProfile(forceRefresh = true)
                        _actionResult.emit(NetworkResult.Success(Unit))
                    } else {
                        _actionResult.emit(NetworkResult.Error("Error saving avatar on server"))
                    }
                } else {
                    _actionResult.emit(NetworkResult.Error("Error uploading photos to S3"))
                }
            } catch (e: Exception) {
                _actionResult.emit(NetworkResult.Error(e.message ?: "Upload failed", e))
            } finally {
                isUpdating.postValue(false)
            }
        }
    }

    /**
     * Loads the user's maintenance templates from the server
     * Emits the result to [templatesEvent]
     */
    fun loadTemplates() {
        isUpdating.postValue(true)

        viewModelScope.launch {
            try {
                val response = maintenanceApiService.getTemplates()
                if (response.isSuccessful && response.body() != null) {
                    _templatesEvent.emit(NetworkResult.Success(response.body()!!))
                } else {
                    _templatesEvent.emit(NetworkResult.Error("Failed to load templates"))
                }
            } catch (e: Exception) {
                _templatesEvent.emit(NetworkResult.Error("Network error", e))
            } finally {
                isUpdating.postValue(false)
            }
        }
    }

    /**
     * Updates the user's push notification preferences on the remote server
     * @param isEnabled Boolean flag indicating whether push notifications should be enabled or disabled
     */
    fun updatePushPreference(isEnabled: Boolean) {
        val token = authRepository.getAccessToken() ?: return
        viewModelScope.launch {
            try {
                userApiService.updatePushPreference("Bearer $token",
                    PushPreferenceRequest(isEnabled)
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Retrieves the current Firebase Cloud Messaging token from the device and synchronizes it with the backend server
     */
    fun syncFcmToken() {
        val token = authRepository.getAccessToken() ?: return

        com.google.firebase.messaging.FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                return@addOnCompleteListener
            }

            val fcmToken = task.result ?: return@addOnCompleteListener

            viewModelScope.launch {
                try {
                    userApiService.syncFcmToken("Bearer $token", FcmTokenRequest(fcmToken))
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    init {
        checkConnection()
    }

}