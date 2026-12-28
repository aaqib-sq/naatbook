package com.aistudio.mynaatnotebook.data.drive

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-process bridge for Google consent intents emitted by [DriveSyncWorker].
 * Android [Intent] objects cannot be stored in WorkManager output data, so
 * the worker publishes any recoverable consent intent here for the active UI.
 */
@Singleton
class DriveSyncAuthBridge @Inject constructor() {
    private val _consentIntent = MutableStateFlow<Intent?>(null)
    val consentIntent: StateFlow<Intent?> = _consentIntent.asStateFlow()

    fun publishConsentIntent(intent: Intent) {
        _consentIntent.value = intent
    }

    fun consumeConsentIntent() {
        _consentIntent.value = null
    }
}
