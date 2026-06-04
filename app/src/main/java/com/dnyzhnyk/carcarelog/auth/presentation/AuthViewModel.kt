package com.dnyzhnyk.carcarelog.auth.presentation

import android.app.Activity
import android.os.CountDownTimer
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.auth0.android.authentication.AuthenticationException
import com.auth0.android.callback.Callback
import com.auth0.android.result.Credentials
import com.dnyzhnyk.carcarelog.auth.data.repository.AuthRepository
import com.dnyzhnyk.carcarelog.utils.network.NetworkResult
import kotlinx.coroutines.launch

/**
 * ViewModel managing authentication UI logic and state transitions
 * Coordinates between the UI and [AuthRepository] to handle login flows and timers
 */
class AuthViewModel(private val repository: AuthRepository) : ViewModel() {

    val authState = MutableLiveData<AuthState>(AuthState.Idle)

    private val _userEmail = MutableLiveData("")
    val userEmail: LiveData<String> = _userEmail

    private val _resendTimerSeconds = MutableLiveData(0)
    val resendTimerSeconds: LiveData<Int> = _resendTimerSeconds

    private val _isResendAllowed = MutableLiveData(true)
    val isResendAllowed: LiveData<Boolean> = _isResendAllowed

    private var countDownTimer: CountDownTimer? = null

    /**
     * Initiates a 60-second cooldown timer and disables the resend action
     */
    fun startResendTimer() {
        if (_isResendAllowed.value == false) return

        _isResendAllowed.value = false
        countDownTimer?.cancel()

        countDownTimer = object : CountDownTimer(60000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                _resendTimerSeconds.value = (millisUntilFinished / 1000).toInt()
            }

            override fun onFinish() {
                _isResendAllowed.value = true
                _resendTimerSeconds.value = 0
            }
        }.start()
    }

    /**
     * Terminates the active timer and immediately enables the resend action
     */
    private fun resetTimer() {
        countDownTimer?.cancel()
        _isResendAllowed.value = true
        _resendTimerSeconds.value = 0
    }

    /**
     * Cleans up resources and cancels active timers when the ViewModel is cleared
     */
    override fun onCleared() {
        super.onCleared()
        countDownTimer?.cancel()
    }

    /**
     * Updates the stored email address
     * @param email The email string to persist in the current session
     */
    fun setUserEmail(email: String) {
        _userEmail.value = email
    }

    /**
     * Requests an OTP code delivery. Resets the timer if the email changes
     * @param email The target email address for the OTP
     */
    fun requestOtp(email: String) {
        val lastEmail = _userEmail.value

        if (email != lastEmail) {
            resetTimer()
            setUserEmail(email)
        }

        if (_isResendAllowed.value == false) {
            authState.postValue(AuthState.Success("OTP sent to $email"))
            return
        }

        authState.value = AuthState.Loading
        repository.sendOtpCode(email, object : Callback<Void?, AuthenticationException> {
            override fun onSuccess(result: Void?) {
                startResendTimer()
                authState.postValue(AuthState.Success("OTP sent to $email"))
            }
            override fun onFailure(error: AuthenticationException) {
                authState.postValue(AuthState.Error(error.getDescription()))
            }
        })
    }

    /**
     * Validates the OTP and establishes a session upon success.
     * @param email The user's email
     * @param code The 6-digit verification code
     */
    fun verifyOtp(email: String, code: String) {
        authState.value = AuthState.Loading
        repository.loginWithOtp(email, code, object : Callback<Credentials, AuthenticationException> {
            override fun onSuccess(result: Credentials) {
                handleSuccessfulLogin(result.accessToken)
            }
            override fun onFailure(error: AuthenticationException) {
                authState.postValue(AuthState.Error(error.getDescription()))
            }
        })
    }

    /**
     * Orchestrates the social login flow using an external browser.
     * @param activity The calling Activity context
     * @param connection The Auth0 connection name
     */
    fun performSocialLogin(activity: Activity, connection: String) {
        authState.value = AuthState.Loading
        repository.loginWithSocial(activity, connection, object : Callback<Credentials, AuthenticationException> {
            override fun onSuccess(result: Credentials) {
                handleSuccessfulLogin(result.accessToken)
            }
            override fun onFailure(error: AuthenticationException) {
                if (error.isCanceled) {
                    authState.postValue(AuthState.Idle)
                } else {
                    authState.postValue(AuthState.Error(error.getDescription()))
                }
            }
        })
    }

    /**
     * Internal helper to sync user data with backend before finalizing authentication
     * @param token The access token obtained from the successful authentication provider
     */
    private fun handleSuccessfulLogin(token: String) {
        repository.saveAccessToken(token)
        viewModelScope.launch {

            val languageCode = repository.getAppLanguage()

            val syncResult = repository.syncUserWithBackend(token, languageCode)

            when (syncResult) {
                is NetworkResult.Success -> authState.postValue(AuthState.Authenticated)
                is NetworkResult.Error -> {
                    authState.postValue(AuthState.Authenticated)
                }
            }
        }
    }

}