package com.dnyzhnyk.carcarelog.auth.data.model

import kotlinx.serialization.Serializable

@Serializable
data class PushPreferenceRequest(val pushEnabled: Boolean)