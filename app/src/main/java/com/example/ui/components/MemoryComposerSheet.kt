package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.LedgerDateUtils
import com.example.data.local.MemoryPhotoPaths
import com.example.data.local.MemoryPhotoStore
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private const val MAX_MEMORY_NOTE_CHARS = 1000
private val MemoryPhotoThumbShape = MochiRoundedRectangle(14.dp)

@Composable
fun MemoryPhotoThumbnail(
    fileName: String,
    maxDimPx: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, fileName, maxDimPx) {
        value = MemoryPhotoStore.loadImageBitmap(context, fileName, maxDimPx)
    }
    val clickMod = if (onClick != null) {
        Modifier
            .mochiPressDeform(scale = 0.97f, follow = 0.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
    } else Modifier
    Box(
        modifier = modifier
            .background(MochiDefaults.fill())
            .then(clickMod),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            MochiLucideIcon(
                name = "image",
                tint = MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                size = 18.dp,
            )
        }
    }
}

@Composable
fun MemoryPhotoViewerDialog(
    photoFileNames: List<String>,
    initialIndex: Int,
    momentLabel: String,
    caption: String,
    onDismiss: () -> Unit,
) {
    if (photoFileNames.isEmpty()) return
    var currentIndex by remember(photoFileNames, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, photoFileNames.lastIndex))
    }
    val safeIndex = currentIndex.coerceIn(0, photoFileNames.lastIndex)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0C))) {
            MemoryPhotoThumbnail(
                fileName = photoFileNames[safeIndex],
                maxDimPx = 1600,
                contentScale = ContentScale.Fit,
                contentDescription = "消费记忆照片",
                modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0C)),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ViewerOverlayButton(icon = "x", contentDescription = "关闭", onClick = onDismiss)
                if (photoFileNames.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(MochiCapsule)
                            .background(Color(0x66000000))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "${safeIndex + 1} / ${photoFileNames.size}",
                            style = MochiTheme.textStyles.footnote.emphasized(),
                            color = Color.White,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(38.dp))
                }
                Spacer(modifier = Modifier.size(38.dp))
            }
            if (photoFileNames.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ViewerOverlayButton(
                        icon = "chevron-left",
                        enabled = safeIndex > 0,
                        onClick = { currentIndex = (safeIndex - 1).coerceAtLeast(0) },
                    )
                    ViewerOverlayButton(
                        icon = "chevron-right",
                        enabled = safeIndex < photoFileNames.lastIndex,
                        onClick = { currentIndex = (safeIndex + 1).coerceAtMost(photoFileNames.lastIndex) },
                    )
                }
            }
            if (momentLabel.isNotBlank() || caption.isNotBlank() || photoFileNames.size > 1) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .background(Color(0x99000000))
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (photoFileNames.size > 1) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            photoFileNames.indices.forEach { idx ->
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .size(if (idx == safeIndex) 7.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(if (idx == safeIndex) Color.White else Color(0x66FFFFFF)),
                                )
                            }
                        }
                    }
                    if (momentLabel.isNotBlank()) {
                        Text(momentLabel, style = MochiTheme.textStyles.footnote.emphasized(), color = Color(0xCCFFFFFF))
                    }
                    if (caption.isNotBlank()) {
                        Text(
                            text = caption,
                            style = MochiTheme.textStyles.body,
                            color = Color.White,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerOverlayButton(
    icon: String,
    contentDescription: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (enabled) Color(0x66000000) else Color(0x22000000))
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MochiLucideIcon(
            name = icon,
            tint = if (enabled) Color.White else Color(0x44FFFFFF),
            size = 18.dp,
            optical = false,
            contentDescription = contentDescription,
        )
    }
}

@Composable
private fun MemoryPhotosEditorRow(
    photos: List<String>,
    isImporting: Boolean,
    onPhotoClick: (Int) -> Unit,
    onRemovePhoto: (Int) -> Unit,
    onAddClick: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "画面 (${photos.size}/${MemoryPhotoPaths.MAX_PHOTOS})",
            style = MochiTheme.textStyles.footnote.emphasized(),
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            photos.forEachIndexed { idx, fileName ->
                Box(modifier = Modifier.size(88.dp)) {
                    MemoryPhotoThumbnail(
                        fileName = fileName,
                        maxDimPx = 320,
                        contentDescription = "已添加照片",
                        onClick = { onPhotoClick(idx) },
                        modifier = Modifier.fillMaxSize().clip(MemoryPhotoThumbShape),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0x99000000))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onRemovePhoto(idx) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        MochiLucideIcon("x", tint = Color.White, size = 12.dp, optical = false, contentDescription = "移除照片")
                    }
                }
            }
            if (photos.size < MemoryPhotoPaths.MAX_PHOTOS) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(MemoryPhotoThumbShape)
                        .background(MochiDefaults.groupedContainer())
                        .mochiPressDeform(scale = 0.95f, follow = 0.dp)
                        .clickable(
                            enabled = !isImporting,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onAddClick,
                        )
                        .testTag("memory_add_photo_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isImporting) {
                        MochiActivityIndicator(size = 20.dp, color = cs.primary)
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MochiLucideIcon("image-plus", tint = cs.primary, size = 22.dp)
                            Text("添加照片", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryStoryEditorCard(
    noteText: String,
    onNoteChange: (String) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "那一刻的手记",
            style = MochiTheme.textStyles.footnote.emphasized(),
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        MochiListCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = noteText,
                    onValueChange = { if (it.length <= MAX_MEMORY_NOTE_CHARS) onNoteChange(it) },
                    minLines = 5,
                    textStyle = MochiTheme.textStyles.bodyLarge.copy(color = cs.onSurface, lineHeight = 24.sp),
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 148.dp).testTag("memory_note_input"),
                    decorationBox = { innerTextField ->
                        Box {
                            if (noteText.isEmpty()) {
                                Text(
                                    text = "记下那一刻：和谁在一起，发生了什么，当时是什么心情…",
                                    style = MochiTheme.textStyles.bodyLarge.copy(lineHeight = 24.sp),
                                    color = cs.onSurfaceVariant.copy(alpha = 0.65f),
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                if (noteText.length > 200) {
                    Text(
                        text = "${noteText.length} / $MAX_MEMORY_NOTE_CHARS",
                        style = MochiTheme.textStyles.footnote,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
    }
}

@Composable
fun MemoryComposerSheet(
    occurredAtMillis: Long,
    categoryName: String,
    amountLabel: String,
    initialNote: String,
    initialPhotos: List<String>,
    onDraftPhotoImported: (String) -> Unit,
    onConfirm: (note: String, photos: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState: MochiSheetState = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large))
    LaunchedEffect(Unit) { sheetState.show() }

    var noteText by remember { mutableStateOf(initialNote) }
    val photos = remember { mutableStateListOf<String>().apply { addAll(initialPhotos.take(MemoryPhotoPaths.MAX_PHOTOS)) } }
    var isImporting by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    fun importUris(uris: List<android.net.Uri>) {
        val remaining = (MemoryPhotoPaths.MAX_PHOTOS - photos.size).coerceAtLeast(0)
        val targets = uris.take(remaining)
        if (targets.isEmpty()) return
        scope.launch {
            isImporting = true
            try {
                targets.forEach { uri ->
                    val savedName = MemoryPhotoStore.importFromUri(context, uri)
                    if (savedName != null && savedName !in photos && photos.size < MemoryPhotoPaths.MAX_PHOTOS) {
                        photos.add(savedName)
                        onDraftPhotoImported(savedName)
                    }
                }
            } finally {
                isImporting = false
            }
        }
    }

    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importUris(listOf(uri))
    }
    val multiPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MemoryPhotoPaths.MAX_PHOTOS),
    ) { uris -> if (uris.isNotEmpty()) importUris(uris) }

    val momentText = remember(occurredAtMillis) { LedgerDateUtils.formatMemoryMoment(occurredAtMillis) }
    val timeText = remember(occurredAtMillis) { LedgerDateUtils.formatTime(occurredAtMillis) }
    val momentIcon = remember(occurredAtMillis) { LedgerDateUtils.timeOfDayIconName(occurredAtMillis) }

    MochiSheet(state = sheetState, onDismiss = onDismiss) {
        MochiSheetScaffold(
            header = {
                MochiSheetHeader(
                    title = stringResource(R.string.memory_composer_title),
                    navigationIcon = {
                        MochiBarIconButton(
                            onClick = { sheetState.hide() },
                            modifier = Modifier.testTag("memory_composer_close"),
                        ) {
                            MochiLucideIcon("x", optical = false, contentDescription = stringResource(R.string.action_close))
                        }
                    },
                    actions = {
                        MochiBarButton(
                            text = "完成",
                            onClick = {
                                onConfirm(noteText.trim(), photos.toList())
                                sheetState.hide()
                            },
                            modifier = Modifier.testTag("memory_composer_done"),
                        )
                    },
                )
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MochiLucideIcon(name = momentIcon, tint = cs.primary, size = 15.dp)
                    Text(momentText, style = MochiTheme.textStyles.footnote.emphasized(), color = cs.onSurface)
                    Text(timeText, style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                }
                if (categoryName.isNotBlank() || amountLabel.isNotBlank()) {
                    Text(
                        text = listOf(categoryName, amountLabel).filter { it.isNotBlank() }.joinToString(" "),
                        style = MochiTheme.textStyles.footnote,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            MemoryPhotosEditorRow(
                photos = photos,
                isImporting = isImporting,
                onPhotoClick = { viewerIndex = it },
                onRemovePhoto = { photos.removeAt(it) },
                onAddClick = {
                    val remaining = MemoryPhotoPaths.MAX_PHOTOS - photos.size
                    val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    if (remaining == 1) singlePicker.launch(req) else multiPicker.launch(req)
                },
            )
            MemoryStoryEditorCard(noteText = noteText, onNoteChange = { noteText = it })
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    viewerIndex?.let { idx ->
        MemoryPhotoViewerDialog(
            photoFileNames = photos.toList(),
            initialIndex = idx,
            momentLabel = "$momentText $timeText",
            caption = noteText.trim(),
            onDismiss = { viewerIndex = null },
        )
    }
}
