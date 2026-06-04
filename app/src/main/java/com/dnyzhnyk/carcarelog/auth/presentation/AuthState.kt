package com.dnyzhnyk.carcarelog.auth.presentation

/**
 * Defines the lifecycle states of the authentication process
 * Used by the ViewModel to provide UI updates based on operation progress
 */
sealed class AuthState {

    /**
     * The default state before any authentication operation is initiated
     */
    object Idle : AuthState()
    /**
     * Signals that an asynchronous authentication request is currently pending
     */
    object Loading : AuthState()
    /**
     * Indicates that the user has successfully established an active session
     */
    object Authenticated : AuthState()
    /**
     * Represents a failed operation
     * @property error A message detailing the reason for the failure
     */
    data class Error(val error: String) : AuthState()
    /**
     * Indicates a successful intermediate action that requires UI confirmation
     * @property message A confirmation message to be displayed to the user
     */
    data class Success(val message: String) : AuthState()

}