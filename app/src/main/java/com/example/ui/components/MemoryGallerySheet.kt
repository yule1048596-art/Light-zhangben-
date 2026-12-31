package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.TransactionRecord
import com.example.ui.AiEchoUiState
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

enum class MemoryGalleryScope { MONTHLY, ANNUAL, ALL }

private val MiniStackShape = MochiRoundedRectangle(7.dp)

@Composable
fun MemoryEntryCard(
    title: String,
    memories: List<TransactionRecord>,
    emptyHint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val previewPhotos = remember(memories) { memories.flatMap { it.photoFileNames }.take(3) }
    val photoCount = remember(memories) { memories.sumOf { it.photoFileNames.size } }
    val subtitle = when {
        memories.isEmpty() -> emptyHint
        photoCount > 0 -> "已留存 ${memories.size} 段经历 含 $photoCount 张照片"
        else -> "已留存 ${memories.size} 段文字手记"
    }
    MochiListCard(modifier = modifier) {
        MochiListRow(
            title = title,
            subtitle = subtitle,
            leading = { MochiLucideIcon(name = "book-open", tint = if (memories.isNotEmpty()) cs.primary else cs.onSurfaceVariant) },
            trailing = if (previewPhotos.isNotEmpty()) {
                {
                    Box(modifier = Modifier.width((26 + (previewPhotos.size - 1) * 14).dp).height(28.dp)) {
                        previewPhotos.forEachIndexed { idx, name ->
                            MemoryPhotoThumbnail(
                                fileName = name,
                                maxDimPx = 120,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .offset(x = (idx * 14).dp)
                                    .size(26.dp)
                                    .clip(MiniStackShape)
                                    .border(1.5.dp, cs.surfaceContainerLowest, MiniStackShape),
                            )
                        }
                    }
                }
            } else null,
            chevron = true,
            onClick = onClick,
        )
    }
}

@Composable
fun MemoryGallerySheet(
    state: MochiSheetState,
    initialScope: MemoryGalleryScope,
    selectedMonth: String,
    selectedYear: Int,
    monthlyMemories: List<TransactionRecord>,
    annualMemories: List<TransactionRecord>,
    allMemories: List<TransactionRecord>,
    customCategories: List<LedgerCategory>,
    aiUiState: AiEchoUiState,
    aiConfigured: Boolean,
    onGenerateEcho: (String) -> Unit,
    onRefreshQuote: (String) -> Unit,
    onSubmitFollowUp: (String, String) -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenTransaction: (TransactionRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    var activeScope by remember(initialScope) { mutableStateOf(initialScope) }
    var viewerRecord by remember { mutableStateOf<TransactionRecord?>(null) }
    var viewerIndex by remember { mutableStateOf(0) }
    val scopeLabels = remember(selectedYear) { persistentListOf("本月", "${selectedYear}年", "全部") }
    val visibleMemories = when (activeScope) {
        MemoryGalleryScope.MONTHLY -> monthlyMemories
        MemoryGalleryScope.ANNUAL -> annualMemories
        MemoryGalleryScope.ALL -> allMemories
    }
    val scopeTitle = when (activeScope) {
        MemoryGalleryScope.MONTHLY -> LedgerDateUtils.formatChineseYearMonth(selectedMonth)
        MemoryGalleryScope.ANNUAL -> "${selectedYear}年"
        MemoryGalleryScope.ALL -> "全部时间"
    }

    MochiSheet(state = state, onDismiss = onDismiss) {
        MochiSheetScaffold(
            header = {
                MochiSheetHeader(
                    title = stringResource(R.string.memory_gallery_title),
                    navigationIcon = {
                        MochiBarIconButton(onClick = { state.hide() }, modifier = Modifier.testTag("memory_gallery_close")) {
                            MochiLucideIcon(name = "x", optical = false, contentDescription = stringResource(R.string.action_close))
                        }
                    },
                )
            },
        ) {
            MochiSegmentedControl(
                selectedIndex = activeScope.ordinal,
                onSelect = { idx -> activeScope = MemoryGalleryScope.entries[idx] },
                items = scopeLabels,
                modifier = Modifier.fillMaxWidth().testTag("memory_gallery_scope_segment"),
            )
            if (!aiConfigured) {
                MochiListCard(modifier = Modifier.fillMaxWidth().testTag("memory_gallery_ai_prompt")) {
                    MochiListRow(
                        title = "开启 AI 时光回响",
                        subtitle = "看图写温暖回响，配诗句、歌词与热梗彩蛋",
                        leading = { MochiLucideIcon("sparkles", tint = MochiTheme.colorScheme.primary) },
                        chevron = true,
                        onClick = onOpenAiSettings,
                    )
                }
            }
            if (visibleMemories.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp), contentAlignment = Alignment.Center) {
                    MochiEmptyState(
                        title = "${scopeTitle}还没有留存的时光印记",
                        message = "在记账或点开历史账单时，可附上照片或一句碎碎念，留住当时的画面与回响",
                        icon = { MochiLucideIcon("book-open", size = 44.dp) },
                        action = if (activeScope != MemoryGalleryScope.ALL && allMemories.isNotEmpty()) {
                            {
                                MochiButton(onClick = { activeScope = MemoryGalleryScope.ALL }, style = MochiButtonStyle.Tonal) {
                                    Text("查看全部 ${allMemories.size} 段")
                                }
                            }
                        } else null,
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    visibleMemories.forEach { record ->
                        MemoryPostcardCard(
                            record = record,
                            customCategories = customCategories,
                            isGenerating = record.id in aiUiState.generatingIds,
                            isRefreshingQuote = record.id in aiUiState.refreshingQuoteIds,
                            isReplying = record.id in aiUiState.replyingIds,
                            errorMessage = aiUiState.errorsById[record.id],
                            aiConfigured = aiConfigured,
                            onPhotoClick = { idx -> viewerRecord = record; viewerIndex = idx },
                            onGenerateEcho = { onGenerateEcho(record.id) },
                            onRefreshQuote = { onRefreshQuote(record.id) },
                            onSubmitFollowUp = { reply -> onSubmitFollowUp(record.id, reply) },
                            onOpenSettings = onOpenAiSettings,
                            onCardClick = { onOpenTransaction(record) },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    viewerRecord?.let { rec ->
        MemoryPhotoViewerDialog(
            photoFileNames = rec.photoFileNames,
            initialIndex = viewerIndex,
            momentLabel = "${LedgerDateUtils.formatMemoryMoment(rec.occurredAtMillis)} ${LedgerDateUtils.formatTime(rec.occurredAtMillis)}",
            caption = rec.memoryNote.ifBlank { rec.aiEcho.title },
            onDismiss = { viewerRecord = null },
        )
    }
}
