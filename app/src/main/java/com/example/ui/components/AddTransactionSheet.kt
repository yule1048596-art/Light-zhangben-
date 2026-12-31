package com.example.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerFormatters
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.local.MemoryPhotoStore
import com.example.ui.AccountSummary
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.tabular
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiIconDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiOpenMode
import ui.feice.mochi.basic.MochiPopoverBox
import ui.feice.mochi.basic.MochiPopoverDefaults
import ui.feice.mochi.basic.MochiSegmentedBehavior
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiRoomAxis
import ui.feice.mochi.effect.content.MochiRoomVisibility
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.picker.MochiDate
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import ui.feice.mochi.theme.prominent
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

private val KeypadKeyShape = MochiRoundedRectangle(14.dp)
private val TransferSlotShape = MochiRoundedRectangle(18.dp)

private enum class TransferSlot { FROM, TO }

@Composable
fun AddTransactionSheet(
    visible: Boolean,
    openSessionId: Int,
    sheetProgress: Animatable<Float, AnimationVector1D> = remember { Animatable(0f, visibilityThreshold = 0.002f) },
    reuseWarmSnapshot: Boolean = false,
    onClosed: () -> Unit = {},
    editingRecord: TransactionRecord?,
    initialType: TransactionType = TransactionType.EXPENSE,
    customCategories: List<LedgerCategory>,
    accountNames: List<String>,
    accountSummaries: List<AccountSummary> = emptyList(),
    defaultAccountName: String? = null,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, TransactionType, Long, String, String, String, Long, String?, String, List<String>, () -> Unit) -> Unit,
    onDelete: ((String, () -> Unit) -> Unit)? = null,
    onOpenRefund: (() -> Unit)? = null,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val context = LocalContext.current
    val photoScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val resolvedAccounts = remember(accountNames) { accountNames.ifEmpty { LedgerCatalog.accounts } }

    var selectedType by remember(openSessionId) {
        mutableStateOf(editingRecord?.resolvedType() ?: initialType)
    }
    val categoryByType = remember(openSessionId) {
        val startType = editingRecord?.resolvedType() ?: initialType
        mutableStateMapOf<TransactionType, String>().apply {
            val expCats = LedgerCatalog.categoriesFor(TransactionType.EXPENSE, customCategories)
            val incCats = LedgerCatalog.categoriesFor(TransactionType.INCOME, customCategories)
            val editCat = editingRecord?.categoryId
            put(
                TransactionType.EXPENSE,
                if (startType == TransactionType.EXPENSE && editCat != null && expCats.any { it.id == editCat }) editCat
                else expCats.first().id,
            )
            put(
                TransactionType.INCOME,
                if (startType == TransactionType.INCOME && editCat != null && incCats.any { it.id == editCat }) editCat
                else incCats.first().id,
            )
        }
    }
    val categories = remember(selectedType, customCategories) {
        LedgerCatalog.categoriesFor(selectedType, customCategories)
    }
    val selectedCategoryId = if (selectedType == TransactionType.TRANSFER) {
        "transfer"
    } else {
        categoryByType[selectedType]?.takeIf { id -> categories.any { it.id == id } } ?: categories.first().id
    }
    val categoryScrollState = rememberScrollState()
    LaunchedEffect(selectedType, openSessionId) { categoryScrollState.scrollTo(0) }

    var selectedAccount by remember(openSessionId) {
        val preferred = defaultAccountName?.takeIf { it in resolvedAccounts }
        val existing = editingRecord?.accountName?.takeIf { it in resolvedAccounts }
        mutableStateOf(existing ?: preferred ?: resolvedAccounts.first())
    }
    var selectedToAccount by remember(openSessionId) {
        val existingTo = editingRecord?.toAccountName?.takeIf { it in resolvedAccounts && it != selectedAccount }
        mutableStateOf(
            existingTo
                ?: resolvedAccounts.firstOrNull { it != selectedAccount }
                ?: resolvedAccounts.last()
        )
    }
    LaunchedEffect(resolvedAccounts) {
        if (selectedAccount !in resolvedAccounts) {
            selectedAccount = defaultAccountName?.takeIf { it in resolvedAccounts } ?: resolvedAccounts.first()
        }
        if (selectedToAccount !in resolvedAccounts || selectedToAccount == selectedAccount) {
            selectedToAccount = resolvedAccounts.firstOrNull { it != selectedAccount } ?: resolvedAccounts.last()
        }
    }
    var activeTransferSlot by remember(openSessionId) { mutableStateOf(TransferSlot.FROM) }
    val accountIconByName = remember(accountSummaries) {
        accountSummaries.associate { it.name to it.accountType.iconName }
    }
    val accountBalanceByName = remember(accountSummaries) {
        accountSummaries.associate { it.name to it.currentBalanceCents }
    }
    var noteText by remember(openSessionId) { mutableStateOf(editingRecord?.note ?: "") }
    var memoryNote by remember(openSessionId) { mutableStateOf(editingRecord?.memoryNote ?: "") }
    var photoFileNames by remember(openSessionId) { mutableStateOf(editingRecord?.photoFileNames ?: emptyList()) }
    val sessionImportedPhotos = remember(openSessionId) { mutableStateListOf<String>() }
    var showMemoryComposer by remember(openSessionId) { mutableStateOf(false) }
    var occurredAtMillis by remember(openSessionId) { mutableLongStateOf(editingRecord?.occurredAtMillis ?: System.currentTimeMillis()) }

    val handleDismiss: () -> Unit = {
        val drafts = sessionImportedPhotos.toList()
        sessionImportedPhotos.clear()
        if (drafts.isNotEmpty()) {
            photoScope.launch { MemoryPhotoStore.deletePhotos(context, drafts) }
        }
        onDismiss()
    }
    var expression by remember(openSessionId) {
        mutableStateOf(
            if (editingRecord != null && editingRecord.amountCents > 0L) {
                LedgerFormatters.formatCompactYuan(editingRecord.amountCents).replace(",", "")
            } else ""
        )
    }
    var errorMessage by remember(openSessionId) { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember(openSessionId) { mutableStateOf(false) }
    var accountMenuExpanded by remember(openSessionId) { mutableStateOf(false) }
    var datePopoverExpanded by remember(openSessionId) { mutableStateOf(false) }
    var overflowMenuExpanded by remember(openSessionId) { mutableStateOf(false) }

    val typeLabels = remember { persistentListOf("支出", "收入", "转账") }
    val compactHeaderSegmentBehavior = remember {
        MochiSegmentedBehavior(height = 36.dp, segmentPadding = 12.dp)
    }
    val accentColor by key(openSessionId) {
        animateColorAsState(
            targetValue = when (selectedType) {
                TransactionType.EXPENSE -> semantic.expense
                TransactionType.INCOME -> semantic.income
                TransactionType.TRANSFER -> semantic.transfer
            },
            label = "add_sheet_accent",
        )
    }
    val currentDate = remember(occurredAtMillis) { millisToMochiDate(occurredAtMillis) }
    val resolveAccountIcon: (String) -> String = remember(accountIconByName) {
        { name ->
            accountIconByName[name]
                ?: LedgerCatalog.defaultAccounts.firstOrNull { it.name == name }?.type?.iconName
                ?: "wallet"
        }
    }
    val accountMenuItems = remember(resolvedAccounts, resolveAccountIcon) {
        resolvedAccounts.map { acc ->
            val iconName = resolveAccountIcon(acc)
            MochiItem(
                label = acc,
                icon = { tint -> MochiLucideIcon(iconName, tint = tint, size = 18.dp) },
            )
        }.toImmutableList()
    }
    val canRefundEditing = editingRecord != null && editingRecord.resolvedType() == TransactionType.EXPENSE && onOpenRefund != null
    val overflowItems = remember(editingRecord, canRefundEditing, onDelete) {
        buildList {
            if (canRefundEditing) {
                val refundLabel = if (editingRecord.refundedCents > 0L) {
                    "退款 / 报销（已冲抵 ¥${LedgerFormatters.formatCompactYuan(editingRecord.refundedCents)}）"
                } else {
                    "退款 / 报销"
                }
                add(
                    MochiItem(
                        label = refundLabel,
                        icon = { tint -> MochiLucideIcon("rotate-ccw", tint = tint, size = 18.dp) },
                    )
                )
            }
            if (editingRecord != null && onDelete != null) {
                add(
                    MochiItem(
                        label = "删除",
                        destructive = true,
                        icon = { tint -> MochiLucideIcon("trash", tint = tint, size = 18.dp) },
                    )
                )
            }
        }.toImmutableList()
    }

    FastLedgerSheet(
        visible = visible,
        title = "",
        titleContent = {
            key(openSessionId) {
                MochiSegmentedControl(
                    selectedIndex = TransactionType.entries.indexOf(selectedType).coerceAtLeast(0),
                    onSelect = { idx ->
                        val next = TransactionType.entries[idx]
                        if (selectedType != next) {
                            selectedType = next
                            errorMessage = null
                        }
                    },
                    items = typeLabels,
                    behavior = compactHeaderSegmentBehavior,
                    modifier = Modifier.padding(horizontal = 8.dp).widthIn(max = 228.dp),
                )
            }
        },
        onDismissRequest = handleDismiss,
        progress = sheetProgress,
        reuseWarmSnapshot = reuseWarmSnapshot,
        warmSnapshotKey = listOf(openSessionId, customCategories, defaultAccountName, accountSummaries),
        onClosed = onClosed,
        navigationIcon = {
            MochiBarIconButton(
                onClick = handleDismiss,
                modifier = Modifier.testTag("sheet_close_button"),
            ) {
                MochiLucideIcon("x", optical = false, contentDescription = stringResource(R.string.action_close))
            }
        },
        actions = if (editingRecord != null && overflowItems.isNotEmpty()) {
            {
                MochiIconDropdown(
                    expanded = overflowMenuExpanded,
                    onExpandedChange = { overflowMenuExpanded = it },
                    items = overflowItems,
                    onItemClick = { idx ->
                        overflowMenuExpanded = false
                        if (canRefundEditing && idx == 0) {
                            onOpenRefund()
                        } else if (onDelete != null) {
                            showDeleteConfirm = true
                        }
                    },
                    behavior = MochiDropdownDefaults.iconBehavior(
                        openMode = MochiOpenMode.Detach,
                        align = MochiAlign.End,
                    ),
                    menuWidth = 176.dp,
                    size = MochiButtonDefaults.BarItemSize,
                    modifier = Modifier.testTag("sheet_more_button"),
                ) {
                    MochiLucideIcon("ellipsis", optical = false, contentDescription = "更多操作")
                }
            }
        } else null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            val activeCategory = remember(selectedCategoryId, selectedType, customCategories) {
                LedgerCatalog.findCategory(selectedCategoryId, selectedType, customCategories)
            }
            val eyebrowText = errorMessage ?: when {
                selectedType == TransactionType.TRANSFER -> "$selectedAccount → $selectedToAccount"
                editingRecord != null && editingRecord.refundedCents > 0L ->
                    "编辑 · ${activeCategory.name} · 实付 ¥${LedgerFormatters.formatCompactYuan(editingRecord.netAmountCents)}"
                editingRecord != null -> "编辑 · ${activeCategory.name}"
                else -> activeCategory.name
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(min = 84.dp)
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                key(openSessionId) {
                    MochiBlurText(
                        text = eyebrowText,
                        style = MochiTheme.textStyles.subhead,
                        color = if (errorMessage != null) cs.error else cs.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "¥${expression.ifEmpty { "0.00" }}",
                    style = MochiTheme.textStyles.displayLarge.prominent().tabular(),
                    color = accentColor,
                    maxLines = 1,
                    minFontScale = 0.52f,
                    modifier = Modifier.testTag("sheet_amount_display"),
                )
            }

            if (selectedType == TransactionType.TRANSFER) {
                TransferAccountCard(
                    openSessionId = openSessionId,
                    accounts = resolvedAccounts,
                    fromAccount = selectedAccount,
                    toAccount = selectedToAccount,
                    activeSlot = activeTransferSlot,
                    iconByName = accountIconByName,
                    balanceByName = accountBalanceByName,
                    onSelectSlot = { activeTransferSlot = it },
                    onSwap = {
                        val tmp = selectedAccount
                        selectedAccount = selectedToAccount
                        selectedToAccount = tmp
                        errorMessage = null
                    },
                    onPickAccount = { acc ->
                        if (activeTransferSlot == TransferSlot.FROM) {
                            if (acc == selectedToAccount) {
                                selectedToAccount = selectedAccount
                            }
                            selectedAccount = acc
                        } else {
                            if (acc == selectedAccount) {
                                selectedAccount = selectedToAccount
                            }
                            selectedToAccount = acc
                        }
                        errorMessage = null
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).graphicsLayer { },
                )
            } else {
                val categoryRows = remember(categories) { categories.chunked(4) }
                val needsCategoryScroll = categoryRows.size > 2 || (categoryScrollState.maxValue in 1 until Int.MAX_VALUE)
                MochiListCard(
                    animateHeight = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .heightIn(max = 264.dp)
                        .graphicsLayer { },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(categoryScrollState, enabled = needsCategoryScroll)
                            .padding(horizontal = 10.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        categoryRows.forEach { rowCats ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rowCats.forEach { cat ->
                                    LedgerIconTile(
                                        iconName = cat.iconName,
                                        label = cat.name,
                                        selected = selectedCategoryId == cat.id,
                                        onClick = { categoryByType[selectedType] = cat.id },
                                        badgeSize = 52.dp,
                                        iconSize = 24.dp,
                                        testTag = "category_${cat.id}",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(4 - rowCats.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            val popupPanelColor = if (cs.isDark) cs.surfaceContainerHigh else cs.surfaceContainerLowest
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selectedType != TransactionType.TRANSFER) {
                    MochiDropdown(
                        expanded = accountMenuExpanded,
                        onExpandedChange = { accountMenuExpanded = it },
                        items = accountMenuItems,
                        selectedIndex = resolvedAccounts.indexOf(selectedAccount).coerceAtLeast(0),
                        onItemClick = { idx ->
                            resolvedAccounts.getOrNull(idx)?.let { selectedAccount = it }
                            errorMessage = null
                        },
                        buttonMinHeight = 38.dp,
                        buttonCornerRadius = 999.dp,
                        buttonPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                        menuWidth = 160.dp,
                        behavior = MochiDropdownDefaults.behavior(
                            openMode = MochiOpenMode.Detach,
                            align = MochiAlign.Start,
                        ),
                        colors = MochiDropdownDefaults.dropdownColors(
                            buttonColor = MochiDefaults.groupedContainer(),
                            buttonContentColor = cs.onSurface,
                            panelColor = popupPanelColor,
                        ),
                        modifier = Modifier.testTag("sheet_account_picker"),
                    ) {
                        MochiLucideIcon(
                            name = resolveAccountIcon(selectedAccount),
                            tint = cs.primary,
                            size = 14.dp,
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = selectedAccount,
                            style = MochiTheme.textStyles.footnote.emphasized(),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        MochiLucideIcon(
                            name = "chevron-down",
                            tint = cs.onSurfaceVariant,
                            size = 13.dp,
                        )
                    }
                }
                MochiPopoverBox(
                    expanded = datePopoverExpanded,
                    onExpandedChange = { datePopoverExpanded = it },
                    width = 304.dp,
                    anchorCornerRadius = 19.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    colors = MochiPopoverDefaults.colors(
                        panel = popupPanelColor,
                        content = cs.onSurface,
                    ),
                    popover = {
                        CompactDatePopoverCalendar(
                            selectedDate = currentDate,
                            onSelectDate = { picked ->
                                occurredAtMillis = mergeDateIntoMillis(picked, occurredAtMillis)
                                datePopoverExpanded = false
                            },
                        )
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .mochiPressDeform(scale = 0.96f, follow = 0.dp)
                            .background(MochiDefaults.groupedContainer(), MochiCapsule)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { datePopoverExpanded = !datePopoverExpanded },
                            )
                            .padding(horizontal = 11.dp)
                            .testTag("sheet_date_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        MochiLucideIcon(
                            name = "calendar",
                            tint = if (datePopoverExpanded) cs.primary else cs.onSurfaceVariant,
                            size = 13.dp,
                        )
                        Text(
                            text = formatCompactSheetDate(currentDate),
                            style = MochiTheme.textStyles.footnote.emphasized(),
                            color = if (datePopoverExpanded) cs.primary else cs.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .background(MochiDefaults.groupedContainer(), MochiCapsule)
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MochiLucideIcon(
                        name = "pencil",
                        tint = if (noteText.isNotEmpty()) cs.primary else cs.onSurfaceVariant,
                        size = 13.dp,
                    )
                    BasicTextField(
                        value = noteText,
                        onValueChange = { if (it.length <= 120) noteText = it },
                        singleLine = true,
                        textStyle = MochiTheme.textStyles.footnote.copy(color = cs.onSurface),
                        cursorBrush = SolidColor(cs.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); keyboardController?.hide() }),
                        modifier = Modifier.weight(1f).testTag("sheet_note_input"),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (noteText.isEmpty()) {
                                    Text(
                                        text = if (selectedType == TransactionType.TRANSFER) "转账备注…" else "备注…",
                                        style = MochiTheme.textStyles.footnote,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                }
                val hasMemoryAttached = memoryNote.isNotBlank() || photoFileNames.isNotEmpty()
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .mochiPressDeform(scale = 0.94f, follow = 0.dp)
                        .background(
                            if (hasMemoryAttached) cs.primaryContainer else MochiDefaults.groupedContainer(),
                            MochiCapsule,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                showMemoryComposer = true
                            },
                        )
                        .padding(horizontal = if (hasMemoryAttached) 8.dp else 11.dp)
                        .testTag("sheet_memory_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (photoFileNames.isNotEmpty()) {
                        MemoryPhotoThumbnail(
                            fileName = photoFileNames.first(),
                            maxDimPx = 96,
                            modifier = Modifier.size(22.dp).clip(CircleShape),
                        )
                        Text(
                            text = "${photoFileNames.size}",
                            style = MochiTheme.textStyles.footnote.emphasized(),
                            color = cs.primary,
                            maxLines = 1,
                        )
                    } else if (memoryNote.isNotBlank()) {
                        MochiLucideIcon("book-open", tint = cs.primary, size = 14.dp)
                        Text(
                            text = "手记",
                            style = MochiTheme.textStyles.footnote.emphasized(),
                            color = cs.primary,
                            maxLines = 1,
                        )
                    } else {
                        MochiLucideIcon(
                            name = "image-plus",
                            tint = cs.onSurfaceVariant,
                            size = 15.dp,
                            contentDescription = stringResource(R.string.memory_composer_title),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            val hasOperator = expression.contains("+") || expression.drop(1).contains("-")
            val hasValidAmount = evaluateExpressionToCents(expression) != null
            AddSheetKeypadSection(
                hasOperator = hasOperator,
                hasValidAmount = hasValidAmount,
                isSaving = isSaving,
                onDigit = { errorMessage = null; expression = appendExpressionKey(expression, it) },
                onBackspace = { errorMessage = null; if (expression.isNotEmpty()) expression = expression.dropLast(1) },
                onOperator = { op -> errorMessage = null; expression = appendOperator(expression, op) },
                onDecimal = { errorMessage = null; expression = appendDecimal(expression) },
                onClear = { errorMessage = null; expression = "" },
                onSubmit = {
                    val evaluated = evaluateExpressionToCents(expression)
                    if (hasOperator) {
                        if (evaluated != null) {
                            expression = LedgerFormatters.formatCompactYuan(evaluated).replace(",", "")
                            errorMessage = null
                        } else {
                            errorMessage = "请输入大于 0 的有效金额"
                        }
                    } else {
                        when {
                            evaluated == null -> errorMessage = "请输入大于 0 的有效金额"
                            editingRecord != null && editingRecord.refundedCents > 0L && selectedType != TransactionType.EXPENSE -> {
                                errorMessage = "该支出已有冲抵记录，请先移除后再切换类型"
                            }
                            editingRecord != null && editingRecord.refundedCents > 0L && evaluated < editingRecord.refundedCents -> {
                                errorMessage = "金额不能小于已冲抵的 ${LedgerFormatters.formatYuan(editingRecord.refundedCents)}"
                            }
                            selectedType == TransactionType.TRANSFER && selectedAccount == selectedToAccount -> {
                                errorMessage = "转出与转入账户不能相同"
                            }
                            else -> {
                                onSave(
                                    editingRecord?.id,
                                    selectedType,
                                    evaluated,
                                    if (selectedType == TransactionType.TRANSFER) "transfer" else selectedCategoryId,
                                    noteText,
                                    selectedAccount,
                                    occurredAtMillis,
                                    if (selectedType == TransactionType.TRANSFER) selectedToAccount else null,
                                    memoryNote.trim(),
                                    photoFileNames,
                                ) {
                                    val obsolete = sessionImportedPhotos
                                        .distinct()
                                        .filter { it !in photoFileNames }
                                    sessionImportedPhotos.clear()
                                    if (obsolete.isNotEmpty()) {
                                        photoScope.launch { MemoryPhotoStore.deletePhotos(context, obsolete) }
                                    }
                                    onDismiss()
                                }
                            }
                        }
                    }
                },
            )
        }
    }

    LedgerConfirmDialog(
        visible = showDeleteConfirm && editingRecord != null && onDelete != null,
        title = stringResource(R.string.sheet_delete_confirm_title),
        body = stringResource(R.string.sheet_delete_confirm_body),
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = {
            showDeleteConfirm = false
            editingRecord?.let { rec -> onDelete?.invoke(rec.id) { handleDismiss() } }
        },
        onDismiss = { showDeleteConfirm = false },
    )

    if (showMemoryComposer) {
        val composerCategory = remember(selectedCategoryId, selectedType, customCategories) {
            LedgerCatalog.findCategory(selectedCategoryId, selectedType, customCategories).name
        }
        val composerAmount = expression.takeIf { it.isNotBlank() }?.let { "¥$it" }.orEmpty()
        MemoryComposerSheet(
            occurredAtMillis = occurredAtMillis,
            categoryName = if (selectedType == TransactionType.TRANSFER) "转账" else composerCategory,
            amountLabel = composerAmount,
            initialNote = memoryNote,
            initialPhotos = photoFileNames,
            onDraftPhotoImported = { sessionImportedPhotos.add(it) },
            onConfirm = { updatedNote, updatedPhotos ->
                memoryNote = updatedNote
                photoFileNames = updatedPhotos
            },
            onDismiss = { showMemoryComposer = false },
        )
    }
}

@Composable
private fun AddSheetKeypadSection(
    hasOperator: Boolean,
    hasValidAmount: Boolean,
    isSaving: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onOperator: (Char) -> Unit,
    onDecimal: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
) {
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    MochiRoomVisibility(visible = !imeVisible, axis = MochiRoomAxis.Vertical) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { }
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KeypadRow(keys = listOf("7", "8", "9"), actionLabel = "退格", isBackspace = true, onKey = onDigit, onAction = onBackspace)
            KeypadRow(keys = listOf("4", "5", "6"), actionLabel = "+", onKey = onDigit, onAction = { onOperator('+') })
            KeypadRow(keys = listOf("1", "2", "3"), actionLabel = "-", onKey = onDigit, onAction = { onOperator('-') })
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeypadKey(label = ".", modifier = Modifier.weight(1f), onClick = onDecimal)
                KeypadKey(label = "0", modifier = Modifier.weight(1f)) { onDigit("0") }
                KeypadKey(label = "清零", isUtility = true, modifier = Modifier.weight(1f), onClick = onClear)
                KeypadSaveKey(
                    hasOperator = hasOperator,
                    hasValidAmount = hasValidAmount,
                    isSaving = isSaving,
                    modifier = Modifier.weight(1f).testTag("sheet_save_button"),
                    onClick = onSubmit,
                )
            }
        }
    }
}

@Composable
private fun KeypadRow(
    keys: List<String>,
    actionLabel: String,
    isBackspace: Boolean = false,
    onKey: (String) -> Unit,
    onAction: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEach { key -> KeypadKey(label = key, modifier = Modifier.weight(1f)) { onKey(key) } }
        KeypadKey(label = actionLabel, isUtility = true, isBackspace = isBackspace, modifier = Modifier.weight(1f), onClick = onAction)
    }
}

@Composable
private fun KeypadKey(
    label: String,
    modifier: Modifier = Modifier,
    isUtility: Boolean = false,
    isBackspace: Boolean = false,
    onClick: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val container = if (isUtility) MochiDefaults.fill() else MochiDefaults.groupedContainer()

    Box(
        modifier = modifier
            .height(58.dp)
            .mochiPressDeform(scale = 0.94f, follow = 0.dp)
            .background(container, KeypadKeyShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isBackspace) {
            MochiLucideIcon("delete", tint = cs.onSurface, size = 20.dp, contentDescription = label)
        } else {
            Text(
                text = label,
                style = if (isUtility) MochiTheme.textStyles.body.emphasized() else MochiTheme.textStyles.titleMedium.tabular(),
                color = cs.onSurface,
            )
        }
    }
}

@Composable
private fun KeypadSaveKey(
    hasOperator: Boolean,
    hasValidAmount: Boolean,
    isSaving: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val ready = hasOperator || hasValidAmount
    Box(
        modifier = modifier
            .height(58.dp)
            .mochiPressDeform(scale = 0.94f, follow = 0.dp)
            .background(if (ready) cs.primary else MochiDefaults.fill(), KeypadKeyShape)
            .clickable(
                enabled = !isSaving,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSaving) {
            MochiActivityIndicator(size = 20.dp, color = cs.onPrimary)
        } else {
            MochiBlurText(
                text = if (hasOperator) "=" else stringResource(R.string.action_save),
                style = MochiTheme.textStyles.body.emphasized(),
                color = if (ready) cs.onPrimary else cs.onSurfaceVariant,
            )
        }
    }
}

private fun millisToMochiDate(millis: Long): MochiDate {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return MochiDate(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}

private fun formatCompactSheetDate(date: MochiDate): String {
    val today = Calendar.getInstance()
    val todayYear = today.get(Calendar.YEAR)
    val todayMonth = today.get(Calendar.MONTH) + 1
    val todayDay = today.get(Calendar.DAY_OF_MONTH)
    if (date.year == todayYear && date.month == todayMonth && date.day == todayDay) {
        return "今天"
    }
    today.add(Calendar.DAY_OF_YEAR, -1)
    if (date.year == today.get(Calendar.YEAR) && date.month == today.get(Calendar.MONTH) + 1 && date.day == today.get(Calendar.DAY_OF_MONTH)) {
        return "昨天"
    }
    return if (date.year == todayYear) "${date.month}月${date.day}日" else "${date.year}/${date.month}/${date.day}"
}

private fun mergeDateIntoMillis(date: MochiDate, baseMillis: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = baseMillis }
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.set(Calendar.YEAR, date.year)
    cal.set(Calendar.MONTH, date.month - 1)
    cal.set(Calendar.DAY_OF_MONTH, date.day.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
    return cal.timeInMillis
}

private fun appendExpressionKey(expr: String, digit: String): String {
    if (expr.length >= 16) return expr
    val lastTerm = expr.split('+', '-').lastOrNull().orEmpty()
    val dotIndex = lastTerm.indexOf('.')
    if (dotIndex >= 0 && lastTerm.length - dotIndex - 1 >= 2) return expr
    if (lastTerm == "0") return expr.dropLast(1) + digit
    return expr + digit
}

private fun appendDecimal(expr: String): String {
    if (expr.length >= 15) return expr
    val lastTerm = expr.split('+', '-').lastOrNull().orEmpty()
    if (lastTerm.contains('.')) return expr
    return if (lastTerm.isEmpty()) "${expr}0." else "$expr."
}

private fun appendOperator(expr: String, op: Char): String {
    if (expr.isEmpty() || expr.length >= 16) return expr
    if (expr.last() == '+' || expr.last() == '-' || expr.last() == '.') return expr.dropLast(1) + op
    return expr + op
}

private fun evaluateExpressionToCents(expr: String): Long? {
    val cleaned = expr.trim().trimEnd('+', '-', '.')
    if (cleaned.isEmpty()) return null
    return try {
        var total = BigDecimal.ZERO
        var sign = 1
        val token = StringBuilder()
        fun flush() {
            if (token.isNotEmpty()) {
                val value = BigDecimal(token.toString())
                total = if (sign > 0) total.add(value) else total.subtract(value)
                token.clear()
            }
        }
        cleaned.forEachIndexed { idx, ch ->
            if ((ch == '+' || ch == '-') && idx > 0) {
                flush()
                sign = if (ch == '+') 1 else -1
            } else {
                token.append(ch)
            }
        }
        flush()
        val cents = total.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        if (cents in 1L..100_000_000_000L) cents else null
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun TransferAccountCard(
    openSessionId: Int,
    accounts: List<String>,
    fromAccount: String,
    toAccount: String,
    activeSlot: TransferSlot,
    iconByName: Map<String, String>,
    balanceByName: Map<String, Long>,
    onSelectSlot: (TransferSlot) -> Unit,
    onSwap: () -> Unit,
    onPickAccount: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    fun iconFor(name: String): String =
        iconByName[name]
            ?: LedgerCatalog.defaultAccounts.firstOrNull { it.name == name }?.type?.iconName
            ?: "wallet"

    val activeAccount = if (activeSlot == TransferSlot.FROM) fromAccount else toAccount
    val pickerRowState = rememberLazyListState()

    MochiListCard(animateHeight = false, modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TransferSlotTile(
                    openSessionId = openSessionId,
                    role = stringResource(R.string.sheet_from_account),
                    accountName = fromAccount,
                    iconName = iconFor(fromAccount),
                    balanceCents = balanceByName[fromAccount],
                    active = activeSlot == TransferSlot.FROM,
                    onClick = { onSelectSlot(TransferSlot.FROM) },
                    modifier = Modifier.weight(1f).testTag("transfer_from_slot"),
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .mochiPressDeform(scale = 0.90f, follow = 0.dp)
                        .background(MochiDefaults.fill(), MochiCapsule)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onSwap)
                        .testTag("transfer_swap_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    MochiLucideIcon(name = "arrow-left-right", tint = cs.onSurface, size = 17.dp, contentDescription = "对调转出与转入账户")
                }
                TransferSlotTile(
                    openSessionId = openSessionId,
                    role = stringResource(R.string.sheet_to_account),
                    accountName = toAccount,
                    iconName = iconFor(toAccount),
                    balanceCents = balanceByName[toAccount],
                    active = activeSlot == TransferSlot.TO,
                    onClick = { onSelectSlot(TransferSlot.TO) },
                    modifier = Modifier.weight(1f).testTag("transfer_to_slot"),
                )
            }
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(0.5.dp).background(cs.outlineVariant))
            Column(modifier = Modifier.fillMaxWidth()) {
                key(openSessionId) {
                    MochiBlurText(
                        text = if (activeSlot == TransferSlot.FROM) "选择转出账户" else "选择转入账户",
                        style = MochiTheme.textStyles.footnote.emphasized(),
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (accounts.size <= 5) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        accounts.forEach { acc ->
                            LedgerIconTile(
                                iconName = iconFor(acc),
                                label = acc,
                                selected = activeAccount == acc,
                                onClick = { onPickAccount(acc) },
                                badgeSize = 44.dp,
                                iconSize = 20.dp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                } else {
                    LazyRow(
                        state = pickerRowState,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth().mochiScrollFadeMask(pickerRowState, extent = 16.dp, vertical = false),
                    ) {
                        items(accounts, key = { it }) { acc ->
                            LedgerIconTile(
                                iconName = iconFor(acc),
                                label = acc,
                                selected = activeAccount == acc,
                                onClick = { onPickAccount(acc) },
                                badgeSize = 44.dp,
                                iconSize = 20.dp,
                                modifier = Modifier.width(60.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferSlotTile(
    openSessionId: Int,
    role: String,
    accountName: String,
    iconName: String,
    balanceCents: Long?,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val bgColor by key(openSessionId) {
        animateColorAsState(
            targetValue = if (active) cs.primary.copy(alpha = 0.08f) else MochiDefaults.groupedBackground(),
            label = "transfer_slot_bg",
        )
    }
    val borderColor by key(openSessionId) {
        animateColorAsState(
            targetValue = if (active) cs.primary else Color.Transparent,
            label = "transfer_slot_border",
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .mochiPressDeform(scale = 0.96f, follow = 0.dp)
            .background(bgColor, TransferSlotShape)
            .border(1.5.dp, borderColor, TransferSlotShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        Text(
            text = role,
            style = MochiTheme.textStyles.footnote,
            color = if (active) cs.primary else cs.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(8.dp))
        LedgerIconBadge(
            iconName = iconName,
            selected = active,
            size = 40.dp,
            iconSize = 19.dp,
            cornerRadius = 12.dp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = accountName,
            style = MochiTheme.textStyles.body.emphasized(),
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (balanceCents != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = LedgerFormatters.formatYuan(balanceCents),
                style = MochiTheme.textStyles.footnote.tabular(),
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@SuppressLint("MochiInstantCounter") // Calendar grid day labels must not slot-roll 31 cells when paging months.
@Composable
private fun CompactDatePopoverCalendar(
    selectedDate: MochiDate,
    onSelectDate: (MochiDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val selectedFill = MochiDefaults.selectedIndicator()
    val selectedInk = MochiDefaults.selectedContent()
    val today = remember {
        val cal = Calendar.getInstance()
        MochiDate(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }
    var displayYear by remember(selectedDate.year, selectedDate.month) { mutableIntStateOf(selectedDate.year) }
    var displayMonth by remember(selectedDate.year, selectedDate.month) { mutableIntStateOf(selectedDate.month) }
    val weekLabels = remember { listOf("一", "二", "三", "四", "五", "六", "日") }
    val weeks = remember(displayYear, displayMonth) {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOffset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        buildList<MochiDate?> {
            repeat(firstDayOffset) { add(null) }
            for (d in 1..daysInMonth) add(MochiDate(displayYear, displayMonth, d))
            while (size % 7 != 0) add(null)
        }.chunked(7)
    }
    val shiftMonth: (Int) -> Unit = { delta ->
        val total = displayYear * 12 + (displayMonth - 1) + delta
        displayYear = total.floorDiv(12)
        displayMonth = total.mod(12) + 1
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${displayYear}年${displayMonth}月",
                style = MochiTheme.textStyles.titleSmall.emphasized().tabular(),
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (displayYear != today.year || displayMonth != today.month) {
                Text(
                    text = "今天",
                    style = MochiTheme.textStyles.footnote.emphasized(),
                    color = cs.primary,
                    modifier = Modifier
                        .mochiPressDeform(scale = 0.92f, follow = 0.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            displayYear = today.year
                            displayMonth = today.month
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            listOf(-1 to "chevron-left", 1 to "chevron-right").forEach { (delta, icon) ->
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .mochiPressDeform(scale = 0.9f, follow = 0.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { shiftMonth(delta) },
                    contentAlignment = Alignment.Center,
                ) {
                    MochiLucideIcon(
                        name = icon,
                        optical = false,
                        tint = cs.onSurfaceVariant,
                        size = 18.dp,
                        contentDescription = if (delta < 0) "上个月" else "下个月",
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            weekLabels.forEach { label ->
                Box(modifier = Modifier.weight(1f).height(24.dp), contentAlignment = Alignment.Center) {
                    Text(text = label, style = MochiTheme.textStyles.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
        weeks.forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    if (date == null) {
                        Spacer(modifier = Modifier.weight(1f).height(40.dp))
                    } else {
                        val isSelected = date == selectedDate
                        val isToday = date == today
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .mochiPressDeform(scale = 0.92f, follow = 0.dp)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelectDate(date) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .then(if (isSelected) Modifier.background(selectedFill, CircleShape) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = date.day.toString(),
                                    style = if (isSelected || isToday) MochiTheme.textStyles.body.emphasized().tabular() else MochiTheme.textStyles.body.tabular(),
                                    color = when {
                                        isSelected -> selectedInk
                                        isToday -> cs.primary
                                        else -> cs.onSurface
                                    },
                                )
                                if (isToday && !isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 3.dp)
                                            .size(3.dp)
                                            .background(cs.primary, CircleShape),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
