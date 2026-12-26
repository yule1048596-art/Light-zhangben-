package com.example.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiTheme

/**
 * Standard create/edit bottom sheet built on MochiSheet + MochiSheetScaffold + MochiSheetHeader.
 * Save action sits in the top bar per Mochi's Settings & Forms guidance; optional destructive delete
 * sits in its own trailing MochiListSection.
 */
@Composable
fun LedgerFormSheet(
    state: MochiSheetState,
    title: String,
    onDismiss: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    primaryTestTag: String? = null,
    errorMessage: String? = null,
    deleteLabel: String? = null,
    onDelete: (() -> Unit)? = null,
    deleteTestTag: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    MochiSheet(state = state, onDismiss = onDismiss) {
        MochiSheetScaffold(
            header = {
                MochiSheetHeader(
                    title = title,
                    navigationIcon = {
                        MochiBarIconButton(
                            onClick = { state.hide() },
                            modifier = Modifier.testTag("sheet_leading_button"),
                        ) {
                            MochiLucideIcon(
                                name = "x",
                                optical = false,
                                contentDescription = stringResource(R.string.action_close),
                            )
                        }
                    },
                    actions = {
                        MochiBarButton(
                            text = primaryLabel,
                            onClick = onPrimary,
                            modifier = if (primaryTestTag != null) Modifier.testTag(primaryTestTag) else Modifier,
                        )
                    },
                )
            },
        ) {
            content()
            MochiBlurVisibility(visible = errorMessage != null) {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            if (onDelete != null && deleteLabel != null) {
                MochiListSection {
                    MochiListButton(
                        text = deleteLabel,
                        onClick = onDelete,
                        destructive = true,
                        centered = true,
                        modifier = if (deleteTestTag != null) Modifier.testTag(deleteTestTag) else Modifier,
                    )
                }
            }
        }
    }
}

/** Centered confirmation dialog powered directly by MochiDialog. */
@Composable
fun LedgerConfirmDialog(
    visible: Boolean,
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
    iconName: String? = null,
) {
    val cs = MochiTheme.colorScheme
    MochiDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = body,
        icon = iconName?.let { name ->
            {
                MochiLucideIcon(
                    name = name,
                    tint = if (destructive) cs.error else cs.primary,
                    size = 44.dp,
                )
            }
        },
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.action_cancel),
                role = MochiDialogActionRole.Cancel,
            ),
            MochiDialogAction(
                label = confirmLabel,
                role = if (destructive) MochiDialogActionRole.Destructive else MochiDialogActionRole.Primary,
                onClick = onConfirm,
            ),
        ),
    )
}
