package com.dnyzhnyk.carcarelog.main.presentation

/**
 * Events that should be handled by the UI exactly once
 */
sealed class MainEvent {
    object RequestPushPermission : MainEvent()
}