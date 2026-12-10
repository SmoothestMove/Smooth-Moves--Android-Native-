package com.smoothmoves.app.feature.labels

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.PersonPicker
import com.smoothmoves.app.ui.components.PrimaryActionButton
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.components.SpacePicker
import com.smoothmoves.app.ui.theme.PaletteSwatch
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

@Composable
fun LabelsRoute(
    viewModel: LabelsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LabelsScreen(
        state = state,
        onSelectMode = viewModel::setMode,
        onSelectPresetCount = viewModel::selectPresetCount,
        onCountInputChange = viewModel::onCountInputChange,
        onQuickAddNameChange = viewModel::onQuickAddNameChange,
        onSelectPerson = viewModel::selectPerson,
        onSelectSpace = viewModel::selectSpace,
        onCreatePersonInline = viewModel::createPersonInline,
        onCreateSpaceInline = viewModel::createSpaceInline,
        onSubmitQuickAdd = viewModel::submitQuickAddBox,
        onSubmitGeneratePdf = { viewModel.submitGenerateLabelsAndPdf() },
        onOpenPdf = { uriString -> openPdfUri(context, Uri.parse(uriString)) },
        onSharePdf = { uriString -> sharePdfUri(context, Uri.parse(uriString)) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelsScreen(
    state: LabelsUiState,
    onSelectMode: (LabelsMode) -> Unit,
    onSelectPresetCount: (Int) -> Unit,
    onCountInputChange: (String) -> Unit,
    onQuickAddNameChange: (String) -> Unit,
    onSelectPerson: (String?) -> Unit,
    onSelectSpace: (String?) -> Unit,
    onCreatePersonInline: (String, String, ColorKey, Boolean) -> String,
    onCreateSpaceInline: (String, SpaceKind, ColorKey, String) -> String,
    onSubmitQuickAdd: () -> Unit,
    onSubmitGeneratePdf: () -> Unit,
    onOpenPdf: (String) -> Unit,
    onSharePdf: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    CenteredScreenPane(modifier = modifier) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            LabelsMode.entries.forEachIndexed { index, mode ->
                val labelRes = if (mode == LabelsMode.MAKE_SHEET) {
                    R.string.labels_tab_make_sheet
                } else {
                    R.string.labels_tab_quick_add
                }
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { onSelectMode(mode) },
                    enabled = !state.isGeneratingPdf,
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = LabelsMode.entries.size),
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                    label = { Text(text = stringResource(labelRes)) },
                )
            }
        }

        state.pdfErrorRes?.let { errRes ->
            SemanticBanner(
                iconRes = SmoothMovesIcons.Error,
                messageRes = errRes,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }

        if (state.mode == LabelsMode.MAKE_SHEET) {
            SectionCard {
                Text(
                    text = stringResource(R.string.labels_count_heading),
                    style = MaterialTheme.typography.titleLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                ) {
                    listOf(
                        9 to R.string.labels_count_9,
                        18 to R.string.labels_count_18,
                        27 to R.string.labels_count_27,
                    ).forEach { (preset, labelRes) ->
                        FilterChip(
                            selected = state.parsedCount == preset,
                            onClick = { onSelectPresetCount(preset) },
                            modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                            label = { Text(text = stringResource(labelRes)) },
                        )
                    }
                }

                OutlinedTextField(
                    value = state.labelCountInput,
                    onValueChange = onCountInputChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SmoothMovesTargets.tier2),
                    label = { Text(text = stringResource(R.string.labels_custom_count_label)) },
                    singleLine = true,
                    isError = state.countErrorRes != null,
                    supportingText = {
                        val err = state.countErrorRes
                        if (err != null) {
                            Text(text = stringResource(err))
                        } else if (state.pagePreviewCount > 0) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.labels_pages_preview,
                                    state.pagePreviewCount,
                                    state.pagePreviewCount,
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )

                PersonPicker(
                    people = state.people,
                    selectedPersonId = state.selectedPersonId,
                    onSelectPersonId = onSelectPerson,
                    onCreatePersonInline = onCreatePersonInline,
                    labelRes = R.string.labels_member_picker_label,
                )

                val memberSwatch = PaletteSwatch.fromStorageKey(
                    if (state.resolvedMemberColor.isStorable) state.resolvedMemberColor.name else ColorKey.BLUE.name,
                )
                Text(
                    text = stringResource(R.string.labels_next_code_preview_format, state.nextCodePreview),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(
                        R.string.labels_member_color_preview_format,
                        stringResource(memberSwatch.spokenNameRes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SpacePicker(
                    spaces = state.spaces,
                    selectedSpaceId = state.selectedSpaceId,
                    onSelectSpaceId = onSelectSpace,
                    onCreateSpaceInline = onCreateSpaceInline,
                )
            }

            if (state.isGeneratingPdf) {
                SectionCard {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.labels_generating_progress),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }

            state.generatedSheet?.let { sheet ->
                SectionCard {
                    Text(
                        text = stringResource(R.string.labels_ready_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(
                            R.string.labels_ready_body,
                            sheet.labelCount,
                            sheet.pageCount,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    ) {
                        Button(
                            onClick = { onOpenPdf(sheet.shareUriString) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = SmoothMovesTargets.tier2),
                        ) {
                            Text(text = stringResource(R.string.action_open_pdf))
                        }
                        OutlinedButton(
                            onClick = { onSharePdf(sheet.shareUriString) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = SmoothMovesTargets.tier2),
                        ) {
                            Text(text = stringResource(R.string.action_share_pdf))
                        }
                    }
                }
            }

            PrimaryActionButton(
                labelRes = R.string.labels_generate_pdf,
                onClick = onSubmitGeneratePdf,
            )
        } else {
            SectionCard {
                OutlinedTextField(
                    value = state.quickAddName,
                    onValueChange = onQuickAddNameChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SmoothMovesTargets.tier2),
                    label = { Text(text = stringResource(R.string.labels_quick_add_name_optional)) },
                    singleLine = true,
                )

                PersonPicker(
                    people = state.people,
                    selectedPersonId = state.selectedPersonId,
                    onSelectPersonId = onSelectPerson,
                    onCreatePersonInline = onCreatePersonInline,
                    labelRes = R.string.labels_member_picker_label,
                )

                val memberSwatch = PaletteSwatch.fromStorageKey(
                    if (state.resolvedMemberColor.isStorable) state.resolvedMemberColor.name else ColorKey.BLUE.name,
                )
                Text(
                    text = stringResource(R.string.labels_next_code_preview_format, state.nextCodePreview),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(
                        R.string.labels_member_color_preview_format,
                        stringResource(memberSwatch.spokenNameRes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SpacePicker(
                    spaces = state.spaces,
                    selectedSpaceId = state.selectedSpaceId,
                    onSelectSpaceId = onSelectSpace,
                    onCreateSpaceInline = onCreateSpaceInline,
                )
            }

            PrimaryActionButton(
                labelRes = R.string.labels_quick_add_submit,
                onClick = onSubmitQuickAdd,
            )
        }
    }
}

private fun openPdfUri(context: android.content.Context, uri: Uri) {
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(viewIntent, null))
    }
}

private fun sharePdfUri(context: android.content.Context, uri: Uri) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(shareIntent, null))
    }
}
