package com.dnyzhnyk.carcarelog.main.presentation

/**
 * Represents the UI state of the main screen based on network connectivity
 */
sealed class MainState {

    /**
     * The initial state while the network connection is being checked
     */
    object Loading : MainState()
    /**
     * The state indicating that the device currently has no internet connection
     */
    object Offline : MainState()
    /**
     * The state indicating that the device is successfully connected to the internet
     */
    object Online : MainState()
    /**
     * The state indicating that the user is not authenticated
     */
    object Unauthenticated : MainState()

}