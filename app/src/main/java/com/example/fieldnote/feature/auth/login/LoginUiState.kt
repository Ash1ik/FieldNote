package com.example.fieldnote.feature.auth.login

data class LoginUiState(
    val isLoading: Boolean = false,
    val emailError: Int? = null,
    val passwordError: Int? = null,
    val message: Int? = null,
    val isSignedIn: Boolean = false,
)