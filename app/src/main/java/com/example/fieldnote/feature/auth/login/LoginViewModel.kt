package com.example.fieldnote.feature.auth.login

import android.util.Patterns
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fieldnote.R
import com.example.fieldnote.feature.auth.data.FakeAuthRepository
import com.parse.ParseException
import com.parse.ParseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LoginViewModel: ViewModel() {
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
            try {
                withContext(Dispatchers.IO) {
                    ParseUser.logIn(email, password)
                }
                _uiState.value = LoginUiState(isSignedIn = true)
            } catch (e: ParseException) {
                _uiState.value = LoginUiState(
                    message = if (e.code == ParseException.OBJECT_NOT_FOUND) {
                        R.string.login_error_credentials
                    } else {
                        R.string.login_error_unavailable
                    }
                )
            }
        }
    }

}