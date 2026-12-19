package com.smartlpg.monitor.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartlpg.monitor.core.util.ValidationUtils
import com.smartlpg.monitor.data.repository.AuthenticationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

class AuthViewModel(
    private val authRepository: AuthenticationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun onFullNameChange(value: String) {
        _uiState.update { it.copy(fullName = value, errorMessage = null) }
    }

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, errorMessage = null, infoMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update { it.copy(confirmPassword = value, errorMessage = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun login() {
        val state = _uiState.value
        val emailErr = ValidationUtils.validateEmail(state.email)
        if (emailErr != null) {
            _uiState.update { it.copy(errorMessage = emailErr) }
            return
        }
        val passErr = ValidationUtils.validatePassword(state.password)
        if (passErr != null) {
            _uiState.update { it.copy(errorMessage = passErr) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            authRepository.login(state.email, state.password)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = mapAuthError(err.message),
                        )
                    }
                }
        }
    }

    fun register() {
        val state = _uiState.value
        val nameErr = ValidationUtils.validateFullName(state.fullName)
        if (nameErr != null) {
            _uiState.update { it.copy(errorMessage = nameErr) }
            return
        }
        val emailErr = ValidationUtils.validateEmail(state.email)
        if (emailErr != null) {
            _uiState.update { it.copy(errorMessage = emailErr) }
            return
        }
        val passErr = ValidationUtils.validatePassword(state.password)
        if (passErr != null) {
            _uiState.update { it.copy(errorMessage = passErr) }
            return
        }
        if (state.password != state.confirmPassword) {
            _uiState.update { it.copy(errorMessage = "Passwords do not match.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            authRepository.register(state.fullName, state.email, state.password)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = "Account created successfully.",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = mapAuthError(err.message),
                        )
                    }
                }
        }
    }

    fun sendForgotPassword(emailInput: String) {
        val emailErr = ValidationUtils.validateEmail(emailInput)
        if (emailErr != null) {
            _uiState.update { it.copy(errorMessage = emailErr) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            authRepository.sendPasswordResetEmail(emailInput)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = "Password reset link sent to ${emailInput.trim()}.",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = mapAuthError(err.message),
                        )
                    }
                }
        }
    }

    private fun mapAuthError(raw: String?): String {
        val msg = raw.orEmpty()
        return when {
            msg.contains("Invalid login credentials", ignoreCase = true) ->
                "Incorrect email or password. Please check your credentials."
            msg.contains("User already registered", ignoreCase = true) ->
                "An account with this email already exists. Please sign in."
            msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("YOUR_PROJECT_REF", ignoreCase = true) ->
                "Cannot reach Supabase server. Check your internet connection and Supabase configuration."
            else -> msg.ifBlank { "Authentication failed. Please try again." }
        }
    }

    class Factory(
        private val authRepository: AuthenticationRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AuthViewModel(authRepository) as T
        }
    }
}
