package com.smoothmoves.app.feature.account

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.data.session.AuthRepository
import com.smoothmoves.app.data.session.AuthState
import com.smoothmoves.app.data.session.FunctionError
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.feature.auth.AuthViewModel
import com.smoothmoves.app.feature.moves.ChooseMoveViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
    val email: String? = null,
    val editedDisplayName: String = "",
    val usesPasswordProvider: Boolean = true,
    val isOnline: Boolean = true,
    val isSubmitting: Boolean = false,
    val showDeleteDialog: Boolean = false,
    val reauthPassword: String = "",
    @param:StringRes val nameErrorRes: Int? = null,
    @param:StringRes val messageRes: Int? = null,
    val isErrorMessage: Boolean = false,
)

class AccountViewModel(
    private val authRepository: AuthRepository,
    private val functionsClient: FunctionsClient,
    networkMonitor: NetworkMonitor,
    private val onSignOutCleanup: suspend () -> Unit,
    private val onAccountDeletedCleanup: suspend () -> Unit,
) : ViewModel() {

    private data class Draft(
        val editedName: String? = null,
        val isSubmitting: Boolean = false,
        val showDeleteDialog: Boolean = false,
        val reauthPassword: String = "",
        val nameErrorRes: Int? = null,
        val messageRes: Int? = null,
        val isErrorMessage: Boolean = false,
    )

    private val draft = MutableStateFlow(Draft())

    val uiState: StateFlow<AccountUiState> = combine(
        authRepository.authState,
        networkMonitor.isOnline,
        draft,
    ) { authState, online, form ->
        val user = (authState as? AuthState.SignedIn)?.user
        AccountUiState(
            email = user?.email,
            editedDisplayName = form.editedName ?: user?.displayName.orEmpty(),
            usesPasswordProvider = user?.usesPasswordProvider ?: false,
            isOnline = online,
            isSubmitting = form.isSubmitting,
            showDeleteDialog = form.showDeleteDialog,
            reauthPassword = form.reauthPassword,
            nameErrorRes = form.nameErrorRes,
            messageRes = form.messageRes,
            isErrorMessage = form.isErrorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AccountUiState(isOnline = networkMonitor.isOnline.value),
    )

    fun onDisplayNameChange(value: String) {
        draft.update { it.copy(editedName = value, nameErrorRes = null, messageRes = null) }
    }

    fun saveDisplayName() {
        val current = uiState.value
        if (current.isSubmitting) return
        val trimmed = current.editedDisplayName.trim()
        if (trimmed.length !in 1..60) {
            draft.update { it.copy(nameErrorRes = R.string.error_name_required) }
            return
        }
        draft.update { it.copy(isSubmitting = true, messageRes = null) }
        viewModelScope.launch {
            when (val res = functionsClient.updateDisplayName(trimmed)) {
                is AppResult.Success -> {
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            editedName = trimmed,
                            messageRes = R.string.account_name_saved,
                            isErrorMessage = false,
                        )
                    }
                }
                is AppResult.Failure -> {
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            messageRes = ChooseMoveViewModel.mapFunctionErrorToRes(res.error),
                            isErrorMessage = true,
                        )
                    }
                }
            }
        }
    }

    fun signOut() {
        if (draft.value.isSubmitting) return
        draft.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            onSignOutCleanup()
            draft.update { it.copy(isSubmitting = false) }
        }
    }

    fun openDeleteAccountDialog() {
        if (!uiState.value.isOnline) {
            draft.update {
                it.copy(
                    messageRes = R.string.error_network_required,
                    isErrorMessage = true,
                )
            }
            return
        }
        draft.update { it.copy(showDeleteDialog = true, reauthPassword = "", messageRes = null) }
    }

    fun dismissDeleteAccountDialog() {
        draft.update { it.copy(showDeleteDialog = false, reauthPassword = "") }
    }

    fun onReauthPasswordChange(value: String) {
        draft.update { it.copy(reauthPassword = value) }
    }

    fun confirmDeleteAccount() {
        val current = uiState.value
        if (current.isSubmitting) return
        if (!current.isOnline) {
            draft.update {
                it.copy(
                    showDeleteDialog = false,
                    reauthPassword = "",
                    messageRes = R.string.error_network_required,
                    isErrorMessage = true,
                )
            }
            return
        }
        if (current.usesPasswordProvider && current.reauthPassword.isBlank()) {
            draft.update {
                it.copy(
                    messageRes = R.string.error_auth_reauth_required,
                    isErrorMessage = true,
                )
            }
            return
        }
        draft.update { it.copy(isSubmitting = true, showDeleteDialog = false) }
        viewModelScope.launch {
            if (current.usesPasswordProvider) {
                val reauth = authRepository.reauthenticateWithPassword(current.reauthPassword)
                if (reauth is AppResult.Failure) {
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            reauthPassword = "",
                            messageRes = AuthViewModel.mapAuthErrorToRes(reauth.error),
                            isErrorMessage = true,
                        )
                    }
                    return@launch
                }
            }

            when (val res = functionsClient.deleteAccount()) {
                is AppResult.Success -> {
                    draft.update { it.copy(isSubmitting = false, reauthPassword = "") }
                    onAccountDeletedCleanup()
                }
                is AppResult.Failure -> {
                    val errorRes = if (res.error == FunctionError.REAUTH_REQUIRED) {
                        R.string.error_auth_reauth_required
                    } else {
                        ChooseMoveViewModel.mapFunctionErrorToRes(res.error)
                    }
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            reauthPassword = "",
                            messageRes = errorRes,
                            isErrorMessage = true,
                        )
                    }
                }
            }
        }
    }

    companion object {
        fun factory(
            authRepository: AuthRepository,
            functionsClient: FunctionsClient,
            networkMonitor: NetworkMonitor,
            onSignOutCleanup: suspend () -> Unit,
            onAccountDeletedCleanup: suspend () -> Unit,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AccountViewModel(
                    authRepository = authRepository,
                    functionsClient = functionsClient,
                    networkMonitor = networkMonitor,
                    onSignOutCleanup = onSignOutCleanup,
                    onAccountDeletedCleanup = onAccountDeletedCleanup,
                ) as T
            }
        }
    }
}
