package com.cartune.player.cast

import android.content.Context
import androidx.core.content.ContextCompat
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CastUiState(
    val isAvailable: Boolean = false,
    val isConnected: Boolean = false,
    val deviceName: String? = null
)

class CastManager(
    private val context: Context,
    private val localCastHttpServer: LocalCastHttpServer
) {
    private val _castState = MutableStateFlow(CastUiState())
    val castState: StateFlow<CastUiState> = _castState.asStateFlow()

    @Volatile
    private var initialized = false

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            localCastHttpServer.ensureStarted()
            updateFromSession(session, connected = false)
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            localCastHttpServer.ensureStarted()
            updateFromSession(session, connected = true)
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            localCastHttpServer.stop()
            _castState.value = CastUiState(isAvailable = true, isConnected = false, deviceName = null)
        }

        override fun onSessionEnding(session: CastSession) {
            // Keep HTTP server alive briefly until teardown completes.
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            localCastHttpServer.stop()
            _castState.value = CastUiState(isAvailable = true, isConnected = false, deviceName = null)
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            localCastHttpServer.ensureStarted()
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            localCastHttpServer.ensureStarted()
            updateFromSession(session, connected = true)
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            localCastHttpServer.stop()
            _castState.value = CastUiState(isAvailable = true, isConnected = false, deviceName = null)
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {
            _castState.value = _castState.value.copy(isConnected = false)
        }
    }

    fun initialize() {
        if (initialized) return
        initialized = true
        try {
            val executor = ContextCompat.getMainExecutor(context)
            CastContext.getSharedInstance(context, executor)
                .addOnSuccessListener { castContext ->
                    val sessionManager = castContext.sessionManager
                    sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
                    val current = sessionManager.currentCastSession
                    if (current != null && current.isConnected) {
                        localCastHttpServer.ensureStarted()
                        updateFromSession(current, connected = true)
                    } else {
                        _castState.value = CastUiState(isAvailable = true, isConnected = false, deviceName = null)
                    }
                }
                .addOnFailureListener {
                    _castState.value = CastUiState(isAvailable = false)
                }
        } catch (_: Exception) {
            _castState.value = CastUiState(isAvailable = false)
        }
    }

    private fun updateFromSession(session: CastSession, connected: Boolean) {
        val name = try {
            session.castDevice?.friendlyName
        } catch (_: Exception) {
            null
        }
        _castState.value = CastUiState(
            isAvailable = true,
            isConnected = connected,
            deviceName = name
        )
    }
}
