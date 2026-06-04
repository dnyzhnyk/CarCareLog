package com.dnyzhnyk.carcarelog.auth.data.model

import kotlinx.serialization.Serializable

@Serializable
data class UpdateUsernameRequest(
    val username: String
)