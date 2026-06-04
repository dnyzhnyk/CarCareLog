package com.dnyzhnyk.carcarelog.auth.data.model

import kotlinx.serialization.Serializable

@Serializable
data class FcmTokenRequest(val fcmToken: String)