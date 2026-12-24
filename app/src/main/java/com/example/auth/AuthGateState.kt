package com.example.auth

import com.example.data.RemoteMe

sealed interface AuthGateState {
    data object Checking : AuthGateState
    data object SignedOut : AuthGateState
    data class Verifying(val user: AuthenticatedUser) : AuthGateState
    data class Authorized(
        val user: AuthenticatedUser,
        val remoteMe: RemoteMe,
    ) : AuthGateState
}
