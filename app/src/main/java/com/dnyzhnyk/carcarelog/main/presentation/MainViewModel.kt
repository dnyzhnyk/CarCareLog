package com.dnyzhnyk.carcarelog.main.presentation

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.auth0.android.result.UserProfile
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.auth.data.model.FcmTokenRequest
import com.dnyzhnyk.carcarelog.auth.data.model.PushPreferenceRequest
import com.dnyzhnyk.carcarelog.auth.data.network.UserApiService
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.utils.network.NetworkChecker
import com.dnyzhnyk.carcarelog.vehicles_garage.data.repository.VehicleRepository
import com.google.firebase.messaging.FirebaseMessaging
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit

/**
 * ViewModel responsible for managing the global UI state of the main screen,
 * including network connectivity, authentication status, and push notification preferences
 */
class MainViewModel(
    private val networkChecker: NetworkChecker,
    private val authRepository: AuthRepository,
    val vehicleRepository: VehicleRepository,
    private val sharedPreferences: SharedPreferences
) : ViewModel() {

    companion object {
        private const val KEY_PUSH_ENABLED = "push_enabled"
    }

    private val _state = MutableStateFlow<MainState>(MainState.Loading)
    val state: StateFlow<MainState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MainEvent>()
    val events: SharedFlow<MainEvent> = _events.asSharedFlow()

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.BASE_URL)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private val userApiService = retrofit.create(UserApiService::class.java)

    init {
        checkConnection()
    }

    /**
     * Verifies the current network availability and user authentication status
     * Updates the [_state] accordingly to drive the UI
     */
    fun checkConnection() {
        _state.value = MainState.Loading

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
     * Checks push notification preferences. Triggers a UI permission request if needed, otherwise syncs the token if push is enabled
     */
    fun checkPushPermissions(requiresRuntimePermission: Boolean) {
        if (!sharedPreferences.contains(KEY_PUSH_ENABLED)) {
            if (requiresRuntimePermission) {
                viewModelScope.launch { _events.emit(MainEvent.RequestPushPermission) }
            } else {
                onPushPermissionResult(isGranted = true)
            }
        } else {
            if (sharedPreferences.getBoolean(KEY_PUSH_ENABLED, true)) {
                syncFcmToken()
            }
        }
    }

    /**
     * Handles the result of the push notification permission request
     * @param isGranted Boolean indicating if the user granted the permission
     */
    fun onPushPermissionResult(isGranted: Boolean) {
        sharedPreferences.edit { putBoolean(KEY_PUSH_ENABLED, isGranted) }
        updatePushPreference(isGranted)
        if (isGranted) {
            syncFcmToken()
        }
    }

    /**
     * Updates the user's push notification preference on the remote server
     * @param isEnabled Boolean flag indicating whether notifications should be enabled
     */
    private fun updatePushPreference(isEnabled: Boolean) {
        val token = authRepository.getAccessToken() ?: return

        viewModelScope.launch {
            try {
                userApiService.updatePushPreference(
                    "Bearer $token",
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
    private fun syncFcmToken() {
        val token = authRepository.getAccessToken() ?: return

        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) return@addOnCompleteListener

            val fcmToken = task.result ?: return@addOnCompleteListener
            sendTokenToServer(token, fcmToken)
        }
    }

    /**
     * Helper method to execute the network request for FCM token synchronization
     */
    private fun sendTokenToServer(bearerToken: String, fcmToken: String) {
        viewModelScope.launch {
            try {
                userApiService.syncFcmToken("Bearer $bearerToken", FcmTokenRequest(fcmToken))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

}