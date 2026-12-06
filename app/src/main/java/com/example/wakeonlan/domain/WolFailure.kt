package com.example.wakeonlan.domain

sealed class WolFailure(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NoNetwork(message: String) : WolFailure(message)
    class InvalidTarget(message: String) : WolFailure(message)
    class PermissionDenied(message: String, cause: Throwable? = null) : WolFailure(message, cause)
    class NetworkError(message: String, cause: Throwable? = null) : WolFailure(message, cause)
}
