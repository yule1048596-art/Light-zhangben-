package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiQuoteKind
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.theme.tabular
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import ui.feice.mochi.theme.prominent

private val PostcardPhotoShape = MochiRoundedRectangle(16.dp)
private val PostcardBlockShape = MochiRoundedRectangle(14.dp)
private val PostcardBadgeShape = MochiRoundedRectangle(8.dp)

@Composable
fun MemoryPostcardCard(
    record: TransactionRecord,
    customCategories: List<LedgerCategory>,
    isGenerating: Boolean,
    isRefreshingQuote: Boolean,
    isReplying: Boolean,
    errorMessage: String?,
    aiConfigured: Boolean,
    onPhotoClick: (Int) -> Unit,
    onGenerateEcho: () -> Unit,
    onRefreshQuote: () -> Unit,
    onSubmitFollowUp: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = record.resolvedType()
    val category = remember(record.categoryId, type, customCategories) {
        LedgerCatalog.findCategory(record.categoryId, type, customCategories)
    }
    val momentFull = remember(record.occurredAtMillis) { LedgerDateUtils.formatMemoryMoment(record.occurredAtMillis) }
    val momentShort = remember(momentFull) { momentFull.substringAfter("年") }
    val timeText = remember(record.occurredAtMillis) { LedgerDateUtils.formatTime(record.occurredAtMillis) }
    val momentIcon = remember(record.occurredAtMillis) { LedgerDateUtils.timeOfDayIconName(record.occurredAtMillis) }
    val echo = record.aiEcho
    val amountText = when (type) {
        TransactionType.EXPENSE -> LedgerFormatters.formatYuan(record.netAmountCents)
        TransactionType.INCOME -> "+${LedgerFormatters.formatYuan(record.amountCents)}"
        TransactionType.TRANSFER -> LedgerFormatters.formatYuan(record.amountCents)
    }
    val cornerLabel = if (type == TransactionType.TRANSFER) {
        "${record.accountName} 转至 ${record.toAccountName.orEmpty().ifBlank { "目标账户" }}"
    } else if (record.note.isNotBlank()) {
        "${category.name} ${record.note}"
    } else category.name

    MochiListCard(modifier = modifier.fillMaxWidth().testTag("memory_card_${record.id}")) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (record.photoFileNames.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    PostcardPhotoCollage(photoFileNames = record.photoFileNames, onPhotoClick = onPhotoClick)
                    PostcardGlassStamp(momentIcon, momentShort, Modifier.align(Alignment.TopEnd).padding(10.dp))
                }
            } else {
                PostcardTextStampHeader(momentFull, timeText, momentIcon)
            }
            PostcardTitleAndStory(record, onCardClick)
            if (isGenerating || errorMessage != null || echo.reply.isNotBlank() || echo.followUpClosing.isNotBlank()) {
                PostcardAiEchoBlock(echo.reply, echo.followUpClosing, isGenerating, errorMessage, onGenerateEcho)
            }
            if (echo.quote.isNotBlank()) {
                PostcardQuoteTicket(echo.quote, echo.quoteSource, echo.resolvedQuoteKind(), isRefreshingQuote, aiConfigured, onRefreshQuote)
            }
            if (echo.hasPendingFollowUp) {
                PostcardFollowUpBar(echo.followUpQuestion, isReplying, onSubmitFollowUp)
            }
            PostcardFooterWatermark(
                categoryIcon = category.iconName,
                cornerLabel = cornerLabel,
                amountText = amountText,
                showWakeEcho = (!echo.hasEcho || echo.generatedAtMillis == 0L) && !isGenerating && errorMessage == null,
                aiConfigured = aiConfigured,
                onWakeEcho = if (aiConfigured) onGenerateEcho else onOpenSettings,
                onFooterClick = onCardClick,
            )
        }
    }
}

@Composable
private fun PostcardGlassStamp(momentIcon: String, label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(MochiCapsule)
            .background(Color(0x9412141A))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MochiLucideIcon(name = momentIcon, tint = Color.White, size = 12.dp)
        Text(label, style = MochiTheme.textStyles.footnote.emphasized(), color = Color.White, maxLines = 1)
    }
}

@Composable
private fun PostcardTextStampHeader(momentFull: String, timeText: String, momentIcon: String) {
    val cs = MochiTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(MochiCapsule)
                .background(MochiDefaults.fill())
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MochiLucideIcon(name = momentIcon, tint = cs.primary, size = 13.dp)
            Text(momentFull, style = MochiTheme.textStyles.footnote.emphasized(), color = cs.onSurface)
        }
        Text(timeText, style = MochiTheme.textStyles.footnote.tabular(), color = cs.onSurfaceVariant.copy(alpha = 0.72f))
    }
}

@Composable
private fun PostcardTitleAndStory(record: TransactionRecord, onCardClick: () -> Unit) {
    val cs = MochiTheme.colorScheme
    val echo = record.aiEcho
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCardClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (echo.title.isNotBlank()) {
            Text(echo.title, style = MochiTheme.textStyles.titleMedium.prominent(), color = cs.onSurface, maxLines = 2)
        }
        if (record.memoryNote.isNotBlank()) {
            Text(record.memoryNote, style = MochiTheme.textStyles.bodyLarge.copy(lineHeight = 25.sp), color = cs.onSurface)
        }
        if (echo.userFollowUpReply.isNotBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(PostcardBadgeShape)
                        .background(MochiDefaults.fill())
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("补充", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                }
                Text(
                    text = echo.userFollowUpReply,
                    style = MochiTheme.textStyles.body.copy(lineHeight = 22.sp),
                    color = cs.onSurface.copy(alpha = 0.88f),
                )
            }
        }
    }
}

@Composable
private fun PostcardAiEchoBlock(
    reply: String,
    followUpClosing: String,
    isGenerating: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val bg = cs.primaryContainer.copy(alpha = if (cs.isDark) 0.42f else 0.56f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(PostcardBlockShape)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(modifier = Modifier.width(3.dp).fillMaxHeight().clip(MochiCapsule).background(cs.primary))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                MochiLucideIcon("sparkles", tint = cs.primary, size = 13.dp)
                Text("时光回响", style = MochiTheme.textStyles.footnote.emphasized(), color = cs.primary)
            }
            when {
                isGenerating -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MochiActivityIndicator(size = 14.dp, color = cs.primary)
                    Text("正在细看这一刻，为你写一句回响…", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                }
                errorMessage != null -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(errorMessage, style = MochiTheme.textStyles.footnote, color = cs.error, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "重试",
                        style = MochiTheme.textStyles.footnote.emphasized(),
                        color = cs.primary,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onRetry,
                        ),
                    )
                }
                else -> {
                    if (reply.isNotBlank()) {
                        Text(reply, style = MochiTheme.textStyles.body.copy(lineHeight = 23.sp), color = cs.onSurface)
                    }
                    if (followUpClosing.isNotBlank()) {
                        Box(modifier = Modifier.fillMaxWidth().height(0.75.dp).background(cs.primary.copy(alpha = 0.16f)))
                        Text(followUpClosing, style = MochiTheme.textStyles.body.copy(lineHeight = 22.sp), color = cs.onSurface.copy(alpha = 0.9f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PostcardQuoteTicket(
    quote: String,
    quoteSource: String,
    quoteKind: AiQuoteKind,
    isRefreshing: Boolean,
    canRefresh: Boolean,
    onRefresh: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val ticketBg = if (cs.isDark) cs.surfaceContainerHigh else cs.surfaceContainerLow
    val borderColor = cs.outlineVariant.copy(alpha = if (cs.isDark) 0.45f else 0.65f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PostcardBlockShape)
            .background(ticketBg)
            .border(0.75.dp, borderColor, PostcardBlockShape)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                MochiLucideIcon(name = quoteKind.iconName, tint = cs.primary, size = 13.dp)
                Text(quoteKind.label, style = MochiTheme.textStyles.footnote.emphasized(), color = cs.onSurfaceVariant)
            }
            if (canRefresh) {
                Row(
                    modifier = Modifier
                        .clip(MochiCapsule)
                        .clickable(enabled = !isRefreshing, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onRefresh)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isRefreshing) {
                        MochiActivityIndicator(size = 11.dp, color = cs.primary)
                    } else {
                        MochiLucideIcon("refresh-cw", tint = cs.onSurfaceVariant, size = 12.dp)
                    }
                    Text("换一条", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            MochiLucideIcon("quote", tint = cs.primary.copy(alpha = 0.4f), size = 15.dp)
            Text(quote, style = MochiTheme.textStyles.body.copy(lineHeight = 23.sp), color = cs.onSurface, modifier = Modifier.weight(1f))
        }
        if (quoteSource.isNotBlank()) {
            Text(
                text = "—— $quoteSource",
                style = MochiTheme.textStyles.footnote,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

@Composable
private fun PostcardFollowUpBar(
    question: String,
    isReplying: Boolean,
    onSubmit: (String) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    var draft by remember(question) { mutableStateOf("") }
    LaunchedEffect(isReplying) {
        if (isReplying) draft = ""
    }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
            MochiLucideIcon("message-circle", tint = cs.primary, size = 14.dp)
            Text(question, style = MochiTheme.textStyles.footnote.copy(lineHeight = 19.sp), color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(MochiCapsule)
                .background(MochiDefaults.groupedContainer())
                .padding(start = 14.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { if (it.length <= 280) draft = it },
                singleLine = true,
                textStyle = MochiTheme.textStyles.footnote.copy(color = cs.onSurface),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (draft.isNotBlank() && !isReplying) { onSubmit(draft) } }),
                modifier = Modifier.weight(1f).testTag("postcard_followup_input"),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) Text("顺口回一句，留住更多细节…", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant.copy(alpha = 0.65f))
                        inner()
                    }
                },
            )
            val ready = draft.isNotBlank() && !isReplying
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (ready) cs.primary else MochiDefaults.fill())
                    .mochiPressDeform(scale = 0.92f, follow = 0.dp)
                    .clickable(enabled = ready, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onSubmit(draft)
                    }
                    .testTag("postcard_followup_send"),
                contentAlignment = Alignment.Center,
            ) {
                if (isReplying) MochiActivityIndicator(size = 13.dp, color = cs.primary)
                else MochiLucideIcon("arrow-up", tint = if (ready) cs.onPrimary else cs.onSurfaceVariant, size = 15.dp, optical = false)
            }
        }
    }
}

@Composable
private fun PostcardFooterWatermark(
    categoryIcon: String,
    cornerLabel: String,
    amountText: String,
    showWakeEcho: Boolean,
    aiConfigured: Boolean,
    onWakeEcho: () -> Unit,
    onFooterClick: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onFooterClick),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MochiLucideIcon(name = categoryIcon, tint = cs.onSurfaceVariant.copy(alpha = 0.7f), size = 14.dp)
            Text(cornerLabel, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(amountText, style = MochiTheme.textStyles.footnote.tabular(), color = cs.onSurfaceVariant.copy(alpha = 0.72f), maxLines = 1)
        }
        if (showWakeEcho) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(MochiCapsule)
                    .background(cs.primaryContainer.copy(alpha = if (cs.isDark) 0.55f else 0.75f))
                    .mochiPressDeform(scale = 0.94f, follow = 0.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onWakeEcho)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiLucideIcon("sparkles", tint = cs.primary, size = 12.dp)
                Text(if (aiConfigured) "唤醒回响" else "开启回响", style = MochiTheme.textStyles.footnote.emphasized(), color = cs.primary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PostcardPhotoCollage(photoFileNames: List<String>, onPhotoClick: (Int) -> Unit) {
    when (photoFileNames.size) {
        1 -> MemoryPhotoThumbnail(
            fileName = photoFileNames[0],
            maxDimPx = 1080,
            contentDescription = "消费记忆照片",
            onClick = { onPhotoClick(0) },
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(PostcardPhotoShape),
        )
        2 -> Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photoFileNames.forEachIndexed { idx, name ->
                MemoryPhotoThumbnail(
                    fileName = name,
                    maxDimPx = 720,
                    contentDescription = "消费记忆照片",
                    onClick = { onPhotoClick(idx) },
                    modifier = Modifier.weight(1f).aspectRatio(4f / 3f).clip(PostcardPhotoShape),
                )
            }
        }
        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MemoryPhotoThumbnail(
                fileName = photoFileNames[0],
                maxDimPx = 1080,
                contentDescription = "消费记忆照片",
                onClick = { onPhotoClick(0) },
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(PostcardPhotoShape),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                photoFileNames.drop(1).take(2).forEachIndexed { idx, name ->
                    MemoryPhotoThumbnail(
                        fileName = name,
                        maxDimPx = 640,
                        contentDescription = "消费记忆照片",
                        onClick = { onPhotoClick(idx + 1) },
                        modifier = Modifier.weight(1f).aspectRatio(4f / 3f).clip(PostcardPhotoShape),
                    )
                }
            }
        }
    }
}
