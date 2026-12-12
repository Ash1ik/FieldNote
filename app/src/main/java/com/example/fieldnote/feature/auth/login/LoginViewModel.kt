package com.example.fieldnote.feature.auth.login

import android.util.Patterns
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fieldnote.R
import com.example.fieldnote.feature.auth.data.FakeAuthRepository
import kotlinx.coroutines.launch

class LoginViewModel: ViewModel() {

    private val repository = FakeAuthRepository()
    private val _uiState = MutableLiveData(LoginUiState())
    val uiState: MutableLiveData<LoginUiState> = _uiState

    fun signIn(rawEmail: String, password: String) {
        val current = _uiState.value

        if (current?.isLoading == true) return

        val email = rawEmail.trim()
        val emailError = when {
            email.isBlank() -> R.string.login_error_email_required
            !Patterns.EMAIL_ADDRESS.matcher(email).matches() ->
                R.string.login_error_email_invalid
            else -> null
        }

        val passwordError = if (password.isBlank()) {
            R.string.login_error_password_required
        } else null

        if (emailError != null || passwordError != null) {
            _uiState.value = LoginUiState(
                emailError = emailError,
                passwordError = passwordError,
            )
            return
        }

        _uiState.value = LoginUiState(isLoading = true)

        viewModelScope.launch {
            val success = repository.signIn(email, password)
            _uiState.value = LoginUiState(
                isSignedIn = success,
                message = if (success) R.string.login_success
                else R.string.login_error_credentials,
            )
        }
    }

}