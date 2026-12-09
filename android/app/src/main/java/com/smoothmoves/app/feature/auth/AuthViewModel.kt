package com.smoothmoves.app.feature.auth

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.data.session.AuthError
import com.smoothmoves.app.data.session.AuthRepository
import com.smoothmoves.app.data.session.FunctionError
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.domain.model.JoinCodeType
import com.smoothmoves.app.feature.moves.ChooseMoveViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode {
    SIGN_IN,
    CREATE_ACCOUNT,
}

enum class PasswordStrength {
    NONE,
    WEAK,
    GOOD,
    STRONG,
}

data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val displayName: String = "",
    val initials: String = "",
    val optionalMoveCode: String = "",
    val email: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isOnline: Boolean = true,
    val isSubmitting: Boolean = false,
    @param:StringRes val nameErrorRes: Int? = null,
    @param:StringRes val initialsErrorRes: Int? = null,
    @param:StringRes val optionalMoveCodeErrorRes: Int? = null,
    @param:StringRes val emailErrorRes: Int? = null,
    @param:StringRes val passwordErrorRes: Int? = null,
    @param:StringRes val bannerMessageRes: Int? = null,
    val isBannerNeutralInfo: Boolean = false,
    val showForgotPasswordDialog: Boolean = false,
) {
    val passwordStrength: PasswordStrength
        get() = computePasswordStrength(password)
}

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val functionsClient: FunctionsClient,
    networkMonitor: NetworkMonitor,
    private val onSelectMove: (suspend (String) -> Unit)? = null,
    private val onPendingJoinCode: ((String) -> Unit)? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class FormDraft(
        val mode: AuthMode,
        val displayName: String,
        val initials: String,
        val initialsManuallyEdited: Boolean,
        val optionalMoveCode: String,
        val email: String,
        val password: String = "",
        val isPasswordVisible: Boolean = false,
        val isSubmitting: Boolean = false,
        val nameErrorRes: Int? = null,
        val initialsErrorRes: Int? = null,
        val optionalMoveCodeErrorRes: Int? = null,
        val emailErrorRes: Int? = null,
        val passwordErrorRes: Int? = null,
        val bannerMessageRes: Int? = null,
        val isBannerNeutralInfo: Boolean = false,
        val showForgotPasswordDialog: Boolean = false,
    )

    private val draft = MutableStateFlow(
        FormDraft(
            mode = savedStateHandle.get<String>(KEY_MODE)?.let { runCatching { AuthMode.valueOf(it) }.getOrNull() }
                ?: AuthMode.SIGN_IN,
            displayName = savedStateHandle[KEY_NAME] ?: "",
            initials = savedStateHandle[KEY_INITIALS] ?: "",
            initialsManuallyEdited = savedStateHandle[KEY_INITIALS_MANUAL] ?: false,
            optionalMoveCode = savedStateHandle[KEY_MOVE_CODE] ?: "",
            email = savedStateHandle[KEY_EMAIL] ?: "",
        ),
    )

    val uiState: StateFlow<AuthUiState> = combine(
        draft,
        networkMonitor.isOnline,
    ) { form, online ->
        AuthUiState(
            mode = form.mode,
            displayName = form.displayName,
            initials = form.initials,
            optionalMoveCode = form.optionalMoveCode,
            email = form.email,
            password = form.password,
            isPasswordVisible = form.isPasswordVisible,
            isOnline = online,
            isSubmitting = form.isSubmitting,
            nameErrorRes = form.nameErrorRes,
            initialsErrorRes = form.initialsErrorRes,
            optionalMoveCodeErrorRes = form.optionalMoveCodeErrorRes,
            emailErrorRes = form.emailErrorRes,
            passwordErrorRes = form.passwordErrorRes,
            bannerMessageRes = form.bannerMessageRes,
            isBannerNeutralInfo = form.isBannerNeutralInfo,
            showForgotPasswordDialog = form.showForgotPasswordDialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AuthUiState(
            mode = draft.value.mode,
            displayName = draft.value.displayName,
            initials = draft.value.initials,
            optionalMoveCode = draft.value.optionalMoveCode,
            email = draft.value.email,
            isOnline = networkMonitor.isOnline.value,
        ),
    )

    fun setMode(mode: AuthMode) {
        savedStateHandle[KEY_MODE] = mode.name
        draft.update {
            it.copy(
                mode = mode,
                nameErrorRes = null,
                initialsErrorRes = null,
                optionalMoveCodeErrorRes = null,
                emailErrorRes = null,
                passwordErrorRes = null,
                bannerMessageRes = null,
                isBannerNeutralInfo = false,
            )
        }
    }

    fun onDisplayNameChange(value: String) {
        savedStateHandle[KEY_NAME] = value
        draft.update { current ->
            val updatedInitials = if (current.initialsManuallyEdited) {
                current.initials
            } else {
                Codes.deriveInitials(value).also { savedStateHandle[KEY_INITIALS] = it }
            }
            current.copy(
                displayName = value,
                initials = updatedInitials,
                nameErrorRes = null,
                initialsErrorRes = null,
                bannerMessageRes = null,
            )
        }
    }

    fun onInitialsChange(value: String) {
        val cleaned = value.uppercase().filter { it in 'A'..'Z' }.take(Codes.MAX_INITIALS_LENGTH)
        savedStateHandle[KEY_INITIALS] = cleaned
        savedStateHandle[KEY_INITIALS_MANUAL] = cleaned.isNotEmpty()
        draft.update {
            it.copy(
                initials = cleaned,
                initialsManuallyEdited = cleaned.isNotEmpty(),
                initialsErrorRes = null,
                bannerMessageRes = null,
            )
        }
    }

    fun onOptionalMoveCodeChange(raw: String) {
        val formatted = ChooseMoveViewModel.formatLiveJoinInput(raw)
        savedStateHandle[KEY_MOVE_CODE] = formatted
        draft.update {
            it.copy(
                optionalMoveCode = formatted,
                optionalMoveCodeErrorRes = null,
                bannerMessageRes = null,
            )
        }
    }

    fun onEmailChange(value: String) {
        savedStateHandle[KEY_EMAIL] = value
        draft.update { it.copy(email = value, emailErrorRes = null, bannerMessageRes = null) }
    }

    fun onPasswordChange(value: String) {
        draft.update { it.copy(password = value, passwordErrorRes = null, bannerMessageRes = null) }
    }

    fun togglePasswordVisibility() {
        draft.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun openForgotPasswordDialog() {
        draft.update { it.copy(showForgotPasswordDialog = true, emailErrorRes = null, bannerMessageRes = null) }
    }

    fun dismissForgotPasswordDialog() {
        draft.update { it.copy(showForgotPasswordDialog = false) }
    }

    fun submitEmailForm() {
        val current = draft.value
        if (current.isSubmitting) return

        val trimmedName = current.displayName.trim()
        val trimmedEmail = current.email.trim()
        val cleanInitials = Codes.normaliseInitials(
            current.initials.ifBlank { Codes.deriveInitials(trimmedName) },
        )
        val rawMoveCode = current.optionalMoveCode.trim()
        val normalisedMoveCode = if (rawMoveCode.isEmpty()) {
            null
        } else {
            Codes.normalise(rawMoveCode, Codes.JOIN_CODE_LENGTH)
        }

        val nameErr = if (current.mode == AuthMode.CREATE_ACCOUNT && trimmedName.length !in 1..MAX_NAME_LENGTH) {
            R.string.error_name_required
        } else {
            null
        }
        val initialsErr = if (current.mode == AuthMode.CREATE_ACCOUNT && cleanInitials == null) {
            R.string.error_initials_letters_only
        } else {
            null
        }
        val moveCodeErr = if (current.mode == AuthMode.CREATE_ACCOUNT && rawMoveCode.isNotEmpty() && normalisedMoveCode == null) {
            R.string.error_join_code_format
        } else {
            null
        }
        val emailErr = if (!isValidEmail(trimmedEmail)) R.string.error_email_invalid else null
        val passErr = if (current.password.length < MIN_PASSWORD_LENGTH) R.string.error_password_too_short else null

        if (nameErr != null || initialsErr != null || moveCodeErr != null || emailErr != null || passErr != null) {
            draft.update {
                it.copy(
                    nameErrorRes = nameErr,
                    initialsErrorRes = initialsErr,
                    optionalMoveCodeErrorRes = moveCodeErr,
                    emailErrorRes = emailErr,
                    passwordErrorRes = passErr,
                )
            }
            return
        }

        draft.update { it.copy(isSubmitting = true, bannerMessageRes = null, isBannerNeutralInfo = false) }
        viewModelScope.launch {
            val result = when (current.mode) {
                AuthMode.SIGN_IN -> authRepository.signInWithEmail(trimmedEmail, current.password)
                AuthMode.CREATE_ACCOUNT -> {
                    val created = authRepository.createAccountWithEmail(
                        displayName = trimmedName,
                        email = trimmedEmail,
                        password = current.password,
                    )
                    if (created is AppResult.Success) {
                        functionsClient.updateDisplayName(trimmedName, cleanInitials)
                        if (normalisedMoveCode != null) {
                            handlePostSignupJoinCode(normalisedMoveCode, cleanInitials)
                        }
                    }
                    created
                }
            }
            when (result) {
                is AppResult.Success -> {
                    savedStateHandle[KEY_MOVE_CODE] = ""
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            password = "",
                            optionalMoveCode = "",
                            bannerMessageRes = null,
                        )
                    }
                }
                is AppResult.Failure -> {
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            bannerMessageRes = mapAuthErrorToRes(result.error),
                            isBannerNeutralInfo = false,
                        )
                    }
                }
            }
        }
    }

    private suspend fun handlePostSignupJoinCode(
        normalisedMoveCode: String,
        cleanInitials: String?,
    ) {
        when (val inspected = functionsClient.inspectJoinCode(normalisedMoveCode)) {
            is AppResult.Success -> {
                val info = inspected.value
                if (info.alreadyJoinedRole != null) {
                    onSelectMove?.invoke(info.moveId)
                    return
                }
                when (info.codeType) {
                    JoinCodeType.HELPER -> {
                        val joined = functionsClient.joinMove(normalisedMoveCode)
                        if (joined is AppResult.Success) {
                            onSelectMove?.invoke(joined.value)
                        } else {
                            onPendingJoinCode?.invoke(normalisedMoveCode)
                        }
                    }
                    JoinCodeType.MEMBER_ROSTER -> {
                        val matchingSlot = info.unclaimedRoster.firstOrNull {
                            it.initials.equals(cleanInitials, ignoreCase = true)
                        }
                        if (matchingSlot != null) {
                            val joined = functionsClient.joinMove(normalisedMoveCode, matchingSlot.rosterId)
                            if (joined is AppResult.Success) {
                                onSelectMove?.invoke(joined.value)
                                return
                            }
                        }
                        onPendingJoinCode?.invoke(normalisedMoveCode)
                    }
                }
            }
            is AppResult.Failure -> {
                if (inspected.error != FunctionError.INVALID_OR_EXPIRED_CODE) {
                    onPendingJoinCode?.invoke(normalisedMoveCode)
                } else {
                    onPendingJoinCode?.invoke(normalisedMoveCode)
                }
            }
        }
    }

    fun submitGoogleIdToken(tokenResult: AppResult<String, AuthError>) {
        if (draft.value.isSubmitting) return
        when (tokenResult) {
            is AppResult.Failure -> {
                if (tokenResult.error != AuthError.GOOGLE_CANCELLED) {
                    draft.update {
                        it.copy(
                            bannerMessageRes = mapAuthErrorToRes(tokenResult.error),
                            isBannerNeutralInfo = false,
                        )
                    }
                }
            }
            is AppResult.Success -> {
                draft.update { it.copy(isSubmitting = true, bannerMessageRes = null) }
                viewModelScope.launch {
                    when (val res = authRepository.signInWithGoogleIdToken(tokenResult.value)) {
                        is AppResult.Success -> draft.update { it.copy(isSubmitting = false) }
                        is AppResult.Failure -> draft.update {
                            it.copy(
                                isSubmitting = false,
                                bannerMessageRes = mapAuthErrorToRes(res.error),
                                isBannerNeutralInfo = false,
                            )
                        }
                    }
                }
            }
        }
    }

    fun submitPasswordReset() {
        val current = draft.value
        if (current.isSubmitting) return
        val trimmedEmail = current.email.trim()
        if (!isValidEmail(trimmedEmail)) {
            draft.update { it.copy(emailErrorRes = R.string.error_email_invalid) }
            return
        }

        draft.update { it.copy(isSubmitting = true, showForgotPasswordDialog = false) }
        viewModelScope.launch {
            when (val res = authRepository.sendPasswordReset(trimmedEmail)) {
                is AppResult.Success -> {
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            bannerMessageRes = R.string.auth_reset_neutral_message,
                            isBannerNeutralInfo = true,
                        )
                    }
                }
                is AppResult.Failure -> {
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            bannerMessageRes = mapAuthErrorToRes(res.error),
                            isBannerNeutralInfo = false,
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val KEY_MODE = "auth_mode"
        private const val KEY_NAME = "auth_name"
        private const val KEY_INITIALS = "auth_initials"
        private const val KEY_INITIALS_MANUAL = "auth_initials_manual"
        private const val KEY_MOVE_CODE = "auth_move_code"
        private const val KEY_EMAIL = "auth_email"
        private const val MAX_NAME_LENGTH = 60
        private const val MIN_PASSWORD_LENGTH = 8
        private val EMAIL_REGEX = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")

        internal fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email)

        @StringRes
        internal fun mapAuthErrorToRes(error: AuthError): Int = when (error) {
            AuthError.OFFLINE -> R.string.auth_offline_banner
            AuthError.INVALID_EMAIL -> R.string.error_email_invalid
            AuthError.WEAK_PASSWORD -> R.string.error_password_too_short
            AuthError.WRONG_CREDENTIALS -> R.string.error_auth_wrong_credentials
            AuthError.EMAIL_ALREADY_IN_USE -> R.string.error_auth_email_in_use
            AuthError.TOO_MANY_REQUESTS -> R.string.error_auth_too_many_requests
            AuthError.GOOGLE_NOT_CONFIGURED -> R.string.error_auth_google_unavailable
            AuthError.GOOGLE_CANCELLED -> R.string.error_auth_generic
            AuthError.REAUTH_REQUIRED -> R.string.error_auth_reauth_required
            AuthError.NOT_CONFIGURED, AuthError.UNKNOWN -> R.string.error_auth_generic
        }

        fun factory(
            authRepository: AuthRepository,
            functionsClient: FunctionsClient,
            networkMonitor: NetworkMonitor,
            onSelectMove: (suspend (String) -> Unit)? = null,
            onPendingJoinCode: ((String) -> Unit)? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return AuthViewModel(
                    authRepository = authRepository,
                    functionsClient = functionsClient,
                    networkMonitor = networkMonitor,
                    onSelectMove = onSelectMove,
                    onPendingJoinCode = onPendingJoinCode,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}

private fun computePasswordStrength(password: String): PasswordStrength {
    if (password.isEmpty()) return PasswordStrength.NONE
    if (password.length < 8) return PasswordStrength.WEAK
    val hasDigitOrSymbol = password.any { !it.isLetter() }
    val hasUpperAndLower = password.any { it.isUpperCase() } && password.any { it.isLowerCase() }
    return if (password.length >= 12 && (hasDigitOrSymbol || hasUpperAndLower)) {
        PasswordStrength.STRONG
    } else {
        PasswordStrength.GOOD
    }
}
