package com.example.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.TransactionRecord
import com.example.ui.AiEchoUiState
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.icons.MochiLucideIcon

@Composable
fun MemoryPostcardSheet(
    state: MochiSheetState,
    record: TransactionRecord?,
    customCategories: List<LedgerCategory>,
    aiUiState: AiEchoUiState,
    aiConfigured: Boolean,
    onGenerateEcho: (String) -> Unit,
    onRefreshQuote: (String) -> Unit,
    onSubmitFollowUp: (String, String) -> Unit,
    onOpenSettings: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(record?.id) {
        viewerIndex = null
    }

    MochiSheet(state = state, onDismiss = onDismiss) {
        MochiSheetScaffold(
            header = {
                MochiSheetHeader(
                    title = stringResource(R.string.memory_postcard_title),
                    navigationIcon = {
                        MochiBarIconButton(
                            onClick = { state.hide() },
                            modifier = Modifier.testTag("postcard_close_button"),
                        ) {
                            MochiLucideIcon(
                                name = "x",
                                optical = false,
                                contentDescription = stringResource(R.string.action_close),
                            )
                        }
                    },
                    actions = if (record != null) {
                        {
                            MochiBarButton(
                                text = "编辑",
                                onClick = { onEditTransaction(record) },
                                modifier = Modifier.testTag("postcard_edit_button"),
                            )
                        }
                    } else null,
                )
            },
        ) {
            if (record != null) {
                MemoryPostcardCard(
                    record = record,
                    customCategories = customCategories,
                    isGenerating = record.id in aiUiState.generatingIds,
                    isRefreshingQuote = record.id in aiUiState.refreshingQuoteIds,
                    isReplying = record.id in aiUiState.replyingIds,
                    errorMessage = aiUiState.errorsById[record.id],
                    aiConfigured = aiConfigured,
                    onPhotoClick = { viewerIndex = it },
                    onGenerateEcho = { onGenerateEcho(record.id) },
                    onRefreshQuote = { onRefreshQuote(record.id) },
                    onSubmitFollowUp = { reply -> onSubmitFollowUp(record.id, reply) },
                    onOpenSettings = onOpenSettings,
                    onCardClick = { onEditTransaction(record) },
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (record != null && viewerIndex != null) {
        MemoryPhotoViewerDialog(
            photoFileNames = record.photoFileNames,
            initialIndex = viewerIndex ?: 0,
            momentLabel = "${LedgerDateUtils.formatMemoryMoment(record.occurredAtMillis)} ${LedgerDateUtils.formatTime(record.occurredAtMillis)}",
            caption = record.memoryNote.ifBlank { record.aiEcho.title },
            onDismiss = { viewerIndex = null },
        )
    }
}
