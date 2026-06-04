package com.dnyzhnyk.carcarelog.auth.data.model

import kotlinx.serialization.Serializable

@Serializable
data class UserProfileResponse(val id: Int, val username: String?, val avatarUrl: String?)