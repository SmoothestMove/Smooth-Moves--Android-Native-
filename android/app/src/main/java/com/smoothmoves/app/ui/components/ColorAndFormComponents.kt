package com.smoothmoves.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.ui.theme.AvatarShape
import com.smoothmoves.app.ui.theme.PaletteSwatch
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

fun ColorKey.toPaletteSwatch(): PaletteSwatch =
    PaletteSwatch.fromStorageKey(if (isStorable) name else null)

@Composable
fun PersonColorAvatar(
    initials: String,
    colorKey: ColorKey,
    modifier: Modifier = Modifier,
) {
    val swatch = colorKey.toPaletteSwatch()
    val darkRing = isSystemInDarkTheme()
    val ringModifier = if (darkRing) {
        Modifier.border(
            width = SmoothMovesSpacing.swatchDarkRingWidth,
            color = MaterialTheme.colorScheme.outline,
            shape = AvatarShape,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(SmoothMovesTargets.avatarSize)
            .clip(AvatarShape)
            .background(swatch.fill)
            .then(ringModifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelLarge,
            color = swatch.onFill,
        )
    }
}

@Composable
fun SpaceColorBadge(
    @DrawableRes iconRes: Int,
    colorKey: ColorKey,
    modifier: Modifier = Modifier,
) {
    val swatch = colorKey.toPaletteSwatch()
    val darkRing = isSystemInDarkTheme()
    val ringModifier = if (darkRing) {
        Modifier.border(
            width = SmoothMovesSpacing.swatchDarkRingWidth,
            color = MaterialTheme.colorScheme.outline,
            shape = AvatarShape,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(SmoothMovesTargets.avatarSize)
            .clip(AvatarShape)
            .background(swatch.fill)
            .then(ringModifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = swatch.onFill,
            modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaletteColorSelector(
    selectedColor: ColorKey,
    onSelectColor: (ColorKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
    ) {
        Text(
            text = stringResource(R.string.form_field_color),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.targetGap),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.targetGap),
        ) {
            ColorKey.DEFAULT_PERSON_ORDER.forEach { key ->
                val swatch = key.toPaletteSwatch()
                val spokenName = stringResource(swatch.spokenNameRes)
                val isSelected = key == selectedColor

                Box(
                    modifier = Modifier
                        .size(SmoothMovesTargets.floor)
                        .clip(AvatarShape)
                        .background(swatch.fill)
                        .border(
                            width = if (isSelected) {
                                SmoothMovesSpacing.xs
                            } else {
                                SmoothMovesSpacing.swatchDarkRingWidth
                            },
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            shape = AvatarShape,
                        )
                        .selectable(
                            selected = isSelected,
                            onClick = { onSelectColor(key) },
                            role = Role.RadioButton,
                        )
                        .semantics {
                            contentDescription = spokenName
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(SmoothMovesIcons.CheckCircle),
                            contentDescription = null,
                            tint = swatch.onFill,
                            modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FormScaffoldDialog(
    @StringRes titleRes: Int,
    @StringRes saveLabelRes: Int,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(SmoothMovesSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineSmall,
                )

                content()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(
                                minWidth = SmoothMovesTargets.floor,
                                minHeight = SmoothMovesTargets.tier2,
                            ),
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = onSave,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = SmoothMovesTargets.tier1),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(
                            text = stringResource(saveLabelRes),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
