package com.dnyzhnyk.carcarelog.utils.network

/**
 * A generic sealed class that represents the result of a network operation
 * @param T The type of data expected in a successful response
 */
sealed class NetworkResult<out T> {

    /**
     * Represents a successful network operation
     */
    data class Success<out T>(val data: T) : NetworkResult<T>()

    /**
     * Represents a failed network operation
     */
    data class Error(
        val message: String,
        val exception: Exception? = null
    ) : NetworkResult<Nothing>()

}