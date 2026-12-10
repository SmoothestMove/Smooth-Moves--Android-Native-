package com.smoothmoves.app.feature.auth

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.data.session.GoogleSignInHelper
import com.smoothmoves.app.feature.moves.MemberIdentityConfirmDialog
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens
import kotlinx.coroutines.launch

@Composable
fun AuthRoute(
    viewModel: AuthViewModel,
    modifier: Modifier = Modifier,
    onDevPass: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val privacyUrl = stringResource(R.string.privacy_policy_url)
    val webClientId = stringResource(R.string.default_web_client_id)

    AuthScreen(
        state = uiState,
        onModeChange = viewModel::setMode,
        onDisplayNameChange = viewModel::onDisplayNameChange,
        onInitialsChange = viewModel::onInitialsChange,
        onOptionalMoveCodeChange = viewModel::onOptionalMoveCodeChange,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onTogglePasswordVisibility = viewModel::togglePasswordVisibility,
        onSubmit = viewModel::submitEmailForm,
        onGoogleSignIn = {
            coroutineScope.launch {
                val tokenResult = GoogleSignInHelper.requestGoogleIdToken(context, webClientId)
                viewModel.submitGoogleIdToken(tokenResult)
            }
        },
        onOpenForgotPassword = viewModel::openForgotPasswordDialog,
        onDismissForgotPassword = viewModel::dismissForgotPasswordDialog,
        onConfirmForgotPassword = viewModel::submitPasswordReset,
        onClaimRosterMember = viewModel::claimSignupRosterMember,
        onClaimNewMemberNameChange = viewModel::onClaimNewMemberNameChange,
        onClaimNewMemberInitialsChange = viewModel::onClaimNewMemberInitialsChange,
        onConfirmJoinAsNewMember = viewModel::confirmSignupJoinAsNewMember,
        onDismissMemberClaim = viewModel::dismissPendingMemberClaim,
        onSkipPostSignupMoveCode = viewModel::skipPostSignupMoveCode,
        onOpenPrivacyPolicy = {
            val intent = Intent(Intent.ACTION_VIEW, privacyUrl.toUri())
            runCatching { context.startActivity(intent) }
        },
        onDevPass = onDevPass,
        modifier = modifier,
    )
}

@Composable
fun AuthScreen(
    state: AuthUiState,
    onModeChange: (AuthMode) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onOpenForgotPassword: () -> Unit,
    onDismissForgotPassword: () -> Unit,
    onConfirmForgotPassword: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    modifier: Modifier = Modifier,
    onInitialsChange: (String) -> Unit = {},
    onOptionalMoveCodeChange: (String) -> Unit = {},
    onTogglePasswordVisibility: () -> Unit = {},
    onClaimRosterMember: (String) -> Unit = {},
    onClaimNewMemberNameChange: (String) -> Unit = {},
    onClaimNewMemberInitialsChange: (String) -> Unit = {},
    onConfirmJoinAsNewMember: () -> Unit = {},
    onDismissMemberClaim: () -> Unit = {},
    onSkipPostSignupMoveCode: () -> Unit = {},
    onDevPass: (() -> Unit)? = null,
) {
    val extended = SmoothMovesThemeTokens.extendedColors

    CenteredScreenPane(modifier = modifier) {
        Text(
            text = stringResource(R.string.auth_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!state.isOnline) {
            SemanticBanner(
                iconRes = SmoothMovesIcons.CloudOff,
                messageRes = R.string.auth_offline_banner,
                containerColor = extended.warningContainer,
                contentColor = extended.onWarningContainer,
            )
        }

        state.bannerMessageRes?.let { bannerRes ->
            SemanticBanner(
                iconRes = if (state.isBannerNeutralInfo) SmoothMovesIcons.CheckCircle else SmoothMovesIcons.Error,
                messageRes = bannerRes,
                containerColor = if (state.isBannerNeutralInfo) {
                    extended.successContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                contentColor = if (state.isBannerNeutralInfo) {
                    extended.onSuccessContainer
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                },
            )
        }

        if (!state.accountCreatedAwaitingJoin) {
            AuthModeToggle(
                selectedMode = state.mode,
                onModeChange = onModeChange,
                enabled = !state.isSubmitting,
            )
        } else {
            Text(
                text = stringResource(R.string.auth_join_code_retry_heading),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        SectionCard {
            AuthFieldsSection(
                state = state,
                onDisplayNameChange = onDisplayNameChange,
                onInitialsChange = onInitialsChange,
                onOptionalMoveCodeChange = onOptionalMoveCodeChange,
                onEmailChange = onEmailChange,
                onPasswordChange = onPasswordChange,
                onTogglePasswordVisibility = onTogglePasswordVisibility,
            )

            if (state.mode == AuthMode.SIGN_IN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onOpenForgotPassword,
                        enabled = !state.isSubmitting,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                    ) {
                        Text(text = stringResource(R.string.auth_forgot_password))
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md)) {
            Button(
                onClick = onSubmit,
                enabled = !state.isSubmitting && state.isOnline,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier1),
                shape = MaterialTheme.shapes.medium,
            ) {
                val submitLabel = when {
                    state.accountCreatedAwaitingJoin -> R.string.auth_join_code_retry_submit
                    state.mode == AuthMode.SIGN_IN -> R.string.auth_submit_sign_in
                    else -> R.string.auth_submit_create
                }
                Text(
                    text = stringResource(submitLabel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (state.accountCreatedAwaitingJoin) {
                OutlinedButton(
                    onClick = onSkipPostSignupMoveCode,
                    enabled = !state.isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SmoothMovesTargets.tier2),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        text = stringResource(R.string.auth_skip_move_code_action),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onGoogleSignIn,
                    enabled = !state.isSubmitting && state.isOnline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SmoothMovesTargets.tier2),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(
                        painter = painterResource(SmoothMovesIcons.GoogleLogo),
                        contentDescription = null,
                        tint = Color.Unspecified,
                    )
                    Spacer(modifier = Modifier.width(SmoothMovesSpacing.sm))
                    Text(
                        text = stringResource(R.string.auth_google_sign_in),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                if (onDevPass != null) {
                    OutlinedButton(
                        onClick = onDevPass,
                        enabled = !state.isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier2),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(
                            text = stringResource(R.string.action_dev_pass),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            TextButton(
                onClick = onOpenPrivacyPolicy,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
            ) {
                Text(text = stringResource(R.string.auth_privacy_policy))
            }
        }
    }

    if (state.showForgotPasswordDialog) {
        ForgotPasswordDialog(
            email = state.email,
            emailErrorRes = state.emailErrorRes,
            onEmailChange = onEmailChange,
            onDismiss = onDismissForgotPassword,
            onConfirm = onConfirmForgotPassword,
        )
    }

    state.pendingMemberClaim?.let { claim ->
        MemberIdentityConfirmDialog(
            claim = claim,
            isSubmitting = state.isSubmitting,
            onClaimRosterMember = onClaimRosterMember,
            onNewMemberNameChange = onClaimNewMemberNameChange,
            onNewMemberInitialsChange = onClaimNewMemberInitialsChange,
            onConfirmJoinAsNewMember = onConfirmJoinAsNewMember,
            onDismiss = onDismissMemberClaim,
        )
    }
}

@Composable
private fun AuthModeToggle(
    selectedMode: AuthMode,
    onModeChange: (AuthMode) -> Unit,
    enabled: Boolean,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        AuthMode.entries.forEachIndexed { index, mode ->
            val labelRes = if (mode == AuthMode.SIGN_IN) {
                R.string.auth_mode_sign_in
            } else {
                R.string.auth_mode_create_account
            }
            SegmentedButton(
                selected = selectedMode == mode,
                onClick = { onModeChange(mode) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = AuthMode.entries.size),
                modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(labelRes)) },
            )
        }
    }
}

@Composable
private fun AuthFieldsSection(
    state: AuthUiState,
    onDisplayNameChange: (String) -> Unit,
    onInitialsChange: (String) -> Unit,
    onOptionalMoveCodeChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
) {
    if (state.accountCreatedAwaitingJoin) {
        OutlinedTextField(
            value = state.optionalMoveCode,
            onValueChange = onOptionalMoveCodeChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.auth_field_optional_move_code)) },
            singleLine = true,
            isError = state.optionalMoveCodeErrorRes != null,
            supportingText = {
                val err = state.optionalMoveCodeErrorRes
                if (err != null) {
                    Text(text = stringResource(err))
                } else {
                    Text(text = stringResource(R.string.auth_optional_move_code_helper))
                }
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done,
            ),
        )
        return
    }
    if (state.mode == AuthMode.CREATE_ACCOUNT) {
        OutlinedTextField(
            value = state.displayName,
            onValueChange = onDisplayNameChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.auth_field_display_name)) },
            singleLine = true,
            isError = state.nameErrorRes != null,
            supportingText = state.nameErrorRes?.let { err -> { Text(text = stringResource(err)) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )

        OutlinedTextField(
            value = state.initials,
            onValueChange = onInitialsChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.auth_field_initials)) },
            singleLine = true,
            isError = state.initialsErrorRes != null,
            supportingText = {
                val err = state.initialsErrorRes
                if (err != null) {
                    Text(text = stringResource(err))
                } else {
                    Text(text = stringResource(R.string.auth_initials_helper))
                }
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Next,
            ),
        )
    }

    OutlinedTextField(
        value = state.email,
        onValueChange = onEmailChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2),
        label = { Text(text = stringResource(R.string.auth_field_email)) },
        singleLine = true,
        isError = state.emailErrorRes != null,
        supportingText = state.emailErrorRes?.let { err -> { Text(text = stringResource(err)) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        ),
    )

    OutlinedTextField(
        value = state.password,
        onValueChange = onPasswordChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2),
        label = { Text(text = stringResource(R.string.auth_field_password)) },
        singleLine = true,
        visualTransformation = if (state.isPasswordVisible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingIcon = {
            val toggleLabel = if (state.isPasswordVisible) {
                stringResource(R.string.action_hide_password)
            } else {
                stringResource(R.string.action_show_password)
            }
            val toggleIcon = if (state.isPasswordVisible) {
                SmoothMovesIcons.VisibilityOff
            } else {
                SmoothMovesIcons.Visibility
            }
            IconButton(
                onClick = onTogglePasswordVisibility,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Icon(
                    painter = painterResource(toggleIcon),
                    contentDescription = toggleLabel,
                )
            }
        },
        isError = state.passwordErrorRes != null,
        supportingText = {
            val errorRes = state.passwordErrorRes
            if (errorRes != null) {
                Text(text = stringResource(errorRes))
            } else if (state.mode == AuthMode.CREATE_ACCOUNT) {
                val hintRes = when (state.passwordStrength) {
                    PasswordStrength.NONE -> R.string.auth_password_hint
                    PasswordStrength.WEAK -> R.string.auth_strength_weak
                    PasswordStrength.GOOD -> R.string.auth_strength_good
                    PasswordStrength.STRONG -> R.string.auth_strength_strong
                }
                Text(text = stringResource(hintRes))
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = if (state.mode == AuthMode.CREATE_ACCOUNT) ImeAction.Next else ImeAction.Done,
        ),
    )

    if (state.mode == AuthMode.CREATE_ACCOUNT) {
        OutlinedTextField(
            value = state.optionalMoveCode,
            onValueChange = onOptionalMoveCodeChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.auth_field_optional_move_code)) },
            singleLine = true,
            isError = state.optionalMoveCodeErrorRes != null,
            supportingText = {
                val err = state.optionalMoveCodeErrorRes
                if (err != null) {
                    Text(text = stringResource(err))
                } else {
                    Text(text = stringResource(R.string.auth_optional_move_code_helper))
                }
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done,
            ),
        )
    }
}

@Composable
private fun ForgotPasswordDialog(
    email: String,
    emailErrorRes: Int?,
    onEmailChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.auth_forgot_password_title)) },
        text = {
            OutlinedTextField(
                value = email,
                onValueChange = onEmailChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(text = stringResource(R.string.auth_field_email)) },
                singleLine = true,
                isError = emailErrorRes != null,
                supportingText = emailErrorRes?.let { err -> { Text(text = stringResource(err)) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.auth_forgot_password_send))
            }
        },
    )
}
