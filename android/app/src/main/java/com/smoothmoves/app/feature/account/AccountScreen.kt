package com.smoothmoves.app.feature.account

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.BuildConfig
import com.smoothmoves.app.R
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens

private const val RELEASE_VARIANT = "release"

@Composable
fun AccountRoute(
    viewModel: AccountViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val privacyUrl = stringResource(R.string.privacy_policy_url)

    AccountScreen(
        state = state,
        onDisplayNameChange = viewModel::onDisplayNameChange,
        onInitialsChange = viewModel::onInitialsChange,
        onSaveDisplayName = viewModel::saveDisplayName,
        onSignOut = viewModel::signOut,
        onOpenDeleteAccount = viewModel::openDeleteAccountDialog,
        onDismissDeleteAccount = viewModel::dismissDeleteAccountDialog,
        onReauthPasswordChange = viewModel::onReauthPasswordChange,
        onToggleReauthPasswordVisibility = viewModel::toggleReauthPasswordVisibility,
        onConfirmDeleteAccount = viewModel::confirmDeleteAccount,
        onOpenPrivacyPolicy = {
            val intent = Intent(Intent.ACTION_VIEW, privacyUrl.toUri())
            runCatching { context.startActivity(intent) }
        },
        modifier = modifier,
    )
}

@Composable
fun AccountScreen(
    state: AccountUiState,
    onDisplayNameChange: (String) -> Unit,
    onSaveDisplayName: () -> Unit,
    onSignOut: () -> Unit,
    onOpenDeleteAccount: () -> Unit,
    onDismissDeleteAccount: () -> Unit,
    onReauthPasswordChange: (String) -> Unit,
    onConfirmDeleteAccount: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    modifier: Modifier = Modifier,
    onInitialsChange: (String) -> Unit = {},
    onToggleReauthPasswordVisibility: () -> Unit = {},
) {
    val extended = SmoothMovesThemeTokens.extendedColors

    CenteredScreenPane(modifier = modifier) {
        state.messageRes?.let { msgRes ->
            SemanticBanner(
                iconRes = if (state.isErrorMessage) SmoothMovesIcons.Error else SmoothMovesIcons.CheckCircle,
                messageRes = msgRes,
                containerColor = if (state.isErrorMessage) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    extended.successContainer
                },
                contentColor = if (state.isErrorMessage) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    extended.onSuccessContainer
                },
            )
        }

        SectionCard {
            Text(
                text = stringResource(R.string.account_profile_section),
                style = MaterialTheme.typography.titleLarge,
            )
            state.email?.let { email ->
                Text(
                    text = stringResource(R.string.account_email_format, email),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = state.editedDisplayName,
                onValueChange = onDisplayNameChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(R.string.auth_field_display_name)) },
                singleLine = true,
                isError = state.nameErrorRes != null,
                supportingText = state.nameErrorRes?.let { err -> { Text(text = stringResource(err)) } },
            )
            OutlinedTextField(
                value = state.editedInitials,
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
                ),
            )
            Button(
                onClick = onSaveDisplayName,
                enabled = state.isOnline && !state.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.account_save_name))
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            enabled = !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier1),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(text = stringResource(R.string.moves_sign_out))
        }

        SectionCard {
            Text(
                text = stringResource(R.string.account_delete_section),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.account_delete_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onOpenDeleteAccount,
                enabled = !state.isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_delete_account))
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

        if (BuildConfig.BUILD_TYPE != RELEASE_VARIANT) {
            Text(
                text = stringResource(
                    R.string.account_version_format,
                    BuildConfig.VERSION_NAME,
                    BuildConfig.BUILD_TYPE,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (state.showDeleteDialog) {
        AlertDialog(
            onDismissRequest = onDismissDeleteAccount,
            title = { Text(text = stringResource(R.string.confirm_delete_account_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm)) {
                    Text(text = stringResource(R.string.account_delete_explanation))
                    if (state.usesPasswordProvider) {
                        Text(text = stringResource(R.string.confirm_delete_account_reauth_prompt))
                        OutlinedTextField(
                            value = state.reauthPassword,
                            onValueChange = onReauthPasswordChange,
                            singleLine = true,
                            visualTransformation = if (state.isReauthPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                val toggleLabel = if (state.isReauthPasswordVisible) {
                                    stringResource(R.string.action_hide_password)
                                } else {
                                    stringResource(R.string.action_show_password)
                                }
                                val toggleIcon = if (state.isReauthPasswordVisible) {
                                    SmoothMovesIcons.VisibilityOff
                                } else {
                                    SmoothMovesIcons.Visibility
                                }
                                IconButton(
                                    onClick = onToggleReauthPasswordVisibility,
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
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(text = stringResource(R.string.auth_field_password)) },
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDeleteAccount,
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
                    onClick = onConfirmDeleteAccount,
                    enabled = !state.usesPasswordProvider || state.reauthPassword.isNotBlank(),
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_delete_account))
                }
            },
        )
    }
}
