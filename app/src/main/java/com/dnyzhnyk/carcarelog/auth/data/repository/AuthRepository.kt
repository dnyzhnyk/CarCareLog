package com.dnyzhnyk.carcarelog.auth.data.repository

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import com.auth0.android.Auth0
import com.auth0.android.authentication.AuthenticationAPIClient
import com.auth0.android.authentication.AuthenticationException
import com.auth0.android.authentication.PasswordlessType
import com.auth0.android.callback.Callback
import com.auth0.android.provider.WebAuthProvider
import com.auth0.android.result.Credentials
import com.dnyzhnyk.carcarelog.BuildConfig
import com.dnyzhnyk.carcarelog.R
import com.dnyzhnyk.carcarelog.auth.data.model.SyncUserRequest
import com.dnyzhnyk.carcarelog.auth.data.network.UserApiService
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import java.util.Locale
import com.auth0.android.jwt.JWT

/**
 * Repository managing Auth0 authentication flows, including Email OTP and Social login
 * @property context The context used to initialize Auth0 and access shared preferences
 */
class AuthRepository(context: Context) {

    private var account = Auth0.getInstance(
        context.getString(R.string.com_auth0_client_id),
        context.getString(R.string.com_auth0_domain)
    )
    private val client = AuthenticationAPIClient(account)

    companion object { private const val KEY_ACCESS_TOKEN = "access_token" }

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("auth_prefs", Context.MODE_PRIVATE)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.BASE_URL)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
    private val apiService = retrofit.create(UserApiService::class.java)

    /**
     * Synchronizes the authenticated user with the backend database
     * @param token The Auth0 access token
     * @param languageCode The current app language
     */
    suspend fun syncUserWithBackend(token: String, languageCode: String): NetworkResult<Unit> {
        return try {
            val request = SyncUserRequest(languageCode)
            val response = apiService.syncUser("Bearer $token", request)
            if (response.isSuccessful) {
                NetworkResult.Success(Unit)
            } else {
                NetworkResult.Error("Failed to sync user: ${response.code()}")
            }
        } catch (e: Exception) {
            NetworkResult.Error("Network synchronization failed", e)
        }
    }

    /**
     * Persists or removes the access token in local storage.
     * @param token The JWT access token to save, or null to clear it
     */
    fun saveAccessToken(token: String?, immediate: Boolean = false) {
        prefs.edit(commit = immediate) {
            putString(KEY_ACCESS_TOKEN, token)
        }
    }

    /**
     * Retrieves and validates the persisted access token
     * @return The stored token string if it exists and is not expired, or null otherwise
     */
    fun getAccessToken(): String? {
        val token = prefs.getString(KEY_ACCESS_TOKEN, null)

        if (token.isNullOrEmpty()) {
            return null
        }

        return try {
            val jwt = JWT(token)
            if (jwt.isExpired(0)) {
                saveAccessToken(null, immediate = true)
                null
            } else {
                token
            }
        } catch (e: Exception) {
            saveAccessToken(null, immediate = true)
            null
        }
    }

    /**
     * Checks the existence of an access token to determine the local login state
     * @return True if a token is present, false otherwise
     */
    fun isLoggedIn(): Boolean {
        return !getAccessToken().isNullOrEmpty()
    }

    /**
     * Triggers the delivery of a 6-digit OTP code to the user's email
     * @param email The recipient address
     * @param callback Result handler for the delivery request
     */
    fun sendOtpCode(email: String, callback: Callback<Void?, AuthenticationException>) {
        client.passwordlessWithEmail(email, PasswordlessType.CODE, "email")
            .start(callback)
    }

    /**
     * Validates the email and OTP code to obtain user credentials
     * @param email The user's email address
     * @param code The 6-digit code received by the user
     * @param callback Asynchronous handler returning [com.auth0.android.result.Credentials] upon successful verification
     */
    fun loginWithOtp(email: String, code: String, callback: Callback<Credentials, AuthenticationException>) {
        client.loginWithEmail(email, code, "email")
            .setRealm("email")
            .setScope("openid profile email")
            .addParameter("audience", "https://dev-dnyzhnyk.eu.auth0.com/api/v2/")
            .start(callback)
    }

    /**
     * Initiates an external browser-based login flow for social identity providers
     * @param activity The host activity for the browser intent
     * @param connection The Auth0 connection name
     * @param callback Result handler returning [Credentials] on successful login
     */
    fun loginWithSocial(activity: Activity, connection: String, callback: Callback<Credentials, AuthenticationException>) {
        WebAuthProvider.login(account)
            .withConnection(connection)
            .withScheme(appContext.getString(R.string.com_auth0_scheme))
            .withAudience("https://dev-dnyzhnyk.eu.auth0.com/api/v2/")
            .withScope("openid profile email")
            .start(activity, callback)
    }

    /**
     * Clears the local session and terminates the remote Auth0 SSO session via the browser
     * @param activity The host activity for the browser intent
     */
    fun logout(activity: Activity) {
        saveAccessToken(null, immediate = true)
        WebAuthProvider.logout(account)
            .withScheme(appContext.getString(R.string.com_auth0_scheme))
            .start(activity, object : Callback<Void?, AuthenticationException> {
                override fun onSuccess(result: Void?) {}
                override fun onFailure(error: AuthenticationException) {}
            })
    }

    /**
     * Retrieves the current application language from SharedPreferences
     * Falls back to the device's default language or "en"
     */
    fun getAppLanguage(): String {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        return if (!appLocales.isEmpty) {
            appLocales[0]!!.language
        } else {
            Locale.getDefault().language
        }
    }

}