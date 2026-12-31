package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiMotionTokens
import ui.feice.mochi.anim.mochiReduceMotion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.WidgetLaunchRequest
import com.example.data.LedgerCatalog
import com.example.data.LedgerExtendedRepository
import com.example.data.LedgerRepository
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.local.LedgerDatabase
import com.example.ui.components.LedgerConfirmDialog
import com.example.data.local.UserPreferencesRepository
import com.example.ui.components.AccountEditorDialog
import com.example.ui.components.AddTransactionSheet
import com.example.ui.components.AiEchoSettingsSheet
import com.example.ui.components.BudgetDialog
import com.example.ui.components.CategoryBudgetDialog
import com.example.ui.components.CategoryManagerSheet
import com.example.ui.components.DataTransferSheet
import com.example.ui.components.MemoryGalleryScope
import com.example.ui.components.MemoryGallerySheet
import com.example.ui.components.MemoryPostcardSheet
import com.example.ui.components.PeriodPickerSheet
import com.example.ui.components.RecurringManagerSheet
import com.example.ui.components.TransactionRefundSheet
import com.example.ui.components.WidgetGallerySheet
import com.example.ui.screens.AssetsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.ProfileEditSheet
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StatsScreen
import com.example.widget.LedgerWidgetUpdater
import com.example.widget.WidgetLaunchContract
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiFloatingActionButton
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.MochiToolbarScaffold
import ui.feice.mochi.basic.mochiSheetBackdrop
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.LocalMochiBottomBarInset
import ui.feice.mochi.navigation.MochiTabScaffold
import ui.feice.mochi.navigation.rememberMochiTabScaffoldState
import ui.feice.mochi.theme.MochiDefaults

private sealed interface ActiveSheet {
    val isLarge: Boolean

    data object MonthlyBudget : ActiveSheet { override val isLarge: Boolean = false }
    data class CategoryBudget(val editing: CategoryBudgetProgress?) : ActiveSheet { override val isLarge: Boolean = false }
    data class Account(val editing: AccountSummary?) : ActiveSheet { override val isLarge: Boolean = false }
    data class RecurringManager(val editing: RecurringRuleRecord? = null) : ActiveSheet { override val isLarge: Boolean = true }
    data class TransactionRefund(val transactionId: String) : ActiveSheet { override val isLarge: Boolean = true }
    data object CategoryManager : ActiveSheet { override val isLarge: Boolean = true }
    data object DataTransfer : ActiveSheet { override val isLarge: Boolean = true }
    data object WidgetGallery : ActiveSheet { override val isLarge: Boolean = true }
    data class MemoryGallery(val initialScope: MemoryGalleryScope) : ActiveSheet { override val isLarge: Boolean = true }
    data class MemoryPostcard(val transactionId: String) : ActiveSheet { override val isLarge: Boolean = true }
    data object AiEchoSettings : ActiveSheet { override val isLarge: Boolean = true }
    data object ProfileEdit : ActiveSheet { override val isLarge: Boolean = false }
    data class PeriodPicker(val mode: StatsPeriodMode) : ActiveSheet {
        override val isLarge: Boolean get() = mode == StatsPeriodMode.DAILY
    }
}

@Composable
fun MainAppShell(
    animateColdEntrance: Boolean = false,
    entranceTriggered: Boolean = true,
    pendingLaunchAction: WidgetLaunchRequest? = null,
    onConsumeLaunchAction: () -> Unit = {},
    onInitialDataReady: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: LedgerViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing from CreationExtras" }
                val dao = LedgerDatabase.getInstance(app).ledgerDao()
                LedgerViewModel(LedgerRepository(app), LedgerExtendedRepository(dao), UserPreferencesRepository(app))
            }
        }
    )

    val state by viewModel.dashboardState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val aiEchoConfig by viewModel.echoes.aiEchoConfig.collectAsStateWithLifecycle()
    val aiEchoUiState by viewModel.echoes.aiEchoUiState.collectAsStateWithLifecycle()
    val pendingSend by viewModel.echoes.pendingSend.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val transferState by viewModel.transfers.transferState.collectAsStateWithLifecycle()

    LaunchedEffect(state.isLoading) {
        if (!state.isLoading) onInitialDataReady()
    }

    var isFirstWidgetSync by remember { mutableStateOf(true) }
    LaunchedEffect(
        state.isLoading,
        state.totalRecordCount,
        state.lifetimeExpenseCents,
        state.lifetimeIncomeCents,
        state.monthlyBudgetLimitCents,
    ) {
        if (!state.isLoading) {
            if (isFirstWidgetSync) {
                isFirstWidgetSync = false
                delay(1500L)
            }
            LedgerWidgetUpdater.refreshAll(context)
        }
    }

    val reduceMotion = mochiReduceMotion()
    val shouldAnimateEntrance = animateColdEntrance && !reduceMotion
    val entranceMotion = remember { Animatable(if (shouldAnimateEntrance) 0f else 1f) }
    val entranceAlpha = remember { Animatable(if (shouldAnimateEntrance) 0f else 1f) }
    LaunchedEffect(entranceTriggered, shouldAnimateEntrance) {
        if (shouldAnimateEntrance && entranceTriggered && entranceMotion.value < 1f) {
            launch { entranceAlpha.animateTo(1f, MochiMotionTokens.Fade) }
            launch { entranceMotion.animateTo(1f, MochiMotionTokens.Page) }
        }
    }
    val entranceOffsetPx = with(LocalDensity.current) { 10.dp.toPx() }

    val tabState = rememberMochiTabScaffoldState()
    val toastState = rememberMochiToastState()
    val toastScope = rememberCoroutineScope()
    val largeSheetState = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large))
    val mediumSheetState = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Medium))
    var activeSheet by remember { mutableStateOf<ActiveSheet?>(null) }

    fun openActiveSheet(sheet: ActiveSheet) {
        activeSheet = sheet
        if (sheet.isLarge) largeSheetState.show() else mediumSheetState.show()
    }

    // Pre-warmed 120fps AddTransactionSheet state (mounted once after cold start settles).
    var addTxWarmed by remember { mutableStateOf(false) }
    var addTxVisible by remember { mutableStateOf(false) }
    var addTxSessionId by remember { mutableIntStateOf(0) }
    var addTxCleanSnapshotReady by remember { mutableStateOf(false) }
    var addTxReuseWarmSnapshot by remember { mutableStateOf(false) }
    var addTxEditing by remember { mutableStateOf<TransactionRecord?>(null) }
    var addTxInitialType by remember { mutableStateOf(TransactionType.EXPENSE) }
    val addSheetProgress = remember { Animatable(0f, visibilityThreshold = 0.002f) }
    val otherLargeSheetProgress = remember { Animatable(0f, visibilityThreshold = 0.002f) }
    val isOtherLargeOpen = activeSheet?.isLarge == true && largeSheetState.isVisible

    LaunchedEffect(isOtherLargeOpen, reduceMotion) {
        val target = if (isOtherLargeOpen) 1f else 0f
        if (reduceMotion) {
            otherLargeSheetProgress.snapTo(target)
        } else {
            val spec = if (isOtherLargeOpen) MochiMotionTokens.Present else MochiMotionTokens.Settle
            otherLargeSheetProgress.animateTo(target, spec)
        }
    }

    // Exact same groupedBackground() as MochiTabScaffold so all 4 edges stay 100% seamless (0 RGB diff).
    val backdropStageColor = MochiDefaults.groupedBackground()
    val backdropLayer = rememberGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
    }
    val backdropCaptureState = remember {
        object {
            var dirty: Boolean = true
            var hasSnapshot: Boolean = false
        }
    }
    var backdropRecaptureToken by remember { mutableIntStateOf(0) }
    val useBackdropSprite by remember(reduceMotion) {
        derivedStateOf {
            !reduceMotion && (
                addTxVisible ||
                    isOtherLargeOpen ||
                    addSheetProgress.value > 0.001f ||
                    otherLargeSheetProgress.value > 0.001f
                )
        }
    }

    val preferredWarmType = if (tabState.selectedIndex == 2) TransactionType.TRANSFER else TransactionType.EXPENSE

    LaunchedEffect(state.isLoading) {
        if (!state.isLoading && !addTxWarmed) {
            delay(1200L)
            withFrameNanos { }
            addTxInitialType = preferredWarmType
            addTxWarmed = true
            addTxCleanSnapshotReady = true
        }
    }

    LaunchedEffect(preferredWarmType, addTxWarmed) {
        if (addTxWarmed && !addTxVisible && addSheetProgress.value <= 0.001f && (addTxEditing != null || addTxInitialType != preferredWarmType)) {
            delay(280L)
            if (!addTxVisible && addSheetProgress.value <= 0.001f && (addTxEditing != null || addTxInitialType != preferredWarmType)) {
                addTxEditing = null
                addTxInitialType = preferredWarmType
                addTxSessionId += 1
                addTxCleanSnapshotReady = true
            }
        }
    }

    fun openAddTxSheet(editing: TransactionRecord?, initialType: TransactionType) {
        val canReuseWarm = addTxWarmed && addTxCleanSnapshotReady && editing == null && addTxEditing == null && initialType == addTxInitialType
        addTxWarmed = true
        addTxReuseWarmSnapshot = canReuseWarm
        if (!canReuseWarm) {
            addTxEditing = editing
            addTxInitialType = initialType
            addTxSessionId += 1
        }
        addTxCleanSnapshotReady = false
        addTxVisible = true
    }

    LaunchedEffect(pendingLaunchAction, state.isLoading) {
        val req = pendingLaunchAction ?: return@LaunchedEffect
        if (state.isLoading) return@LaunchedEffect
        onConsumeLaunchAction()
        activeSheet = null
        largeSheetState.hide()
        mediumSheetState.hide()
        when (req.action) {
            WidgetLaunchContract.ACTION_OPEN_STATS -> {
                addTxVisible = false
                tabState.select(1)
            }
            WidgetLaunchContract.ACTION_ADD_EXPENSE -> {
                openAddTxSheet(null, TransactionType.EXPENSE)
            }
            WidgetLaunchContract.ACTION_ADD_INCOME -> {
                openAddTxSheet(null, TransactionType.INCOME)
            }
            WidgetLaunchContract.ACTION_ADD_TRANSFER -> {
                openAddTxSheet(null, TransactionType.TRANSFER)
            }
            WidgetLaunchContract.ACTION_OPEN_LEDGER -> {
                addTxVisible = false
                tabState.select(0)
            }
        }
    }

    LaunchedEffect(tabState.selectedIndex) {
        if (useBackdropSprite) {
            withFrameNanos { }
            withFrameNanos { }
            backdropCaptureState.dirty = true
            backdropRecaptureToken += 1
        }
    }

    val accountNames = remember(state.accountSummaries) {
        state.accountSummaries.map { it.name }.ifEmpty { LedgerCatalog.accounts }
    }
    val allExpenseCategories = remember(state.customCategories) {
        LedgerCatalog.categoriesFor(TransactionType.EXPENSE, state.customCategories)
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            toastState.enqueue(title = message)
        }
    }

    val tabs = remember {
        persistentListOf(
            MochiTabItem(
                label = "账单",
                selectedIcon = { tint -> MochiLucideIcon("receipt-text", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("receipt-text", tint = tint) },
            MochiTabItem(
                label = "统计",
                selectedIcon = { tint -> MochiLucideIcon("chart-pie", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("chart-pie", tint = tint) },
            MochiTabItem(
                label = "资产",
                selectedIcon = { tint -> MochiLucideIcon("wallet", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("wallet", tint = tint) },
            MochiTabItem(
                label = "我的",
                selectedIcon = { tint -> MochiLucideIcon("user", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("user", tint = tint) },
        )
    }

    val backdropSheet = if (activeSheet?.isLarge == true || largeSheetState.isVisible) largeSheetState else mediumSheetState

    val entranceModifier = if (entranceMotion.value < 0.999f || entranceAlpha.value < 0.999f) {
        Modifier.graphicsLayer {
            val p = entranceMotion.value
            translationY = (1f - p) * entranceOffsetPx
            alpha = entranceAlpha.value
        }
    } else {
        Modifier
    }

    Box(modifier = Modifier.fillMaxSize().then(entranceModifier)) {
        // 1. Soft Monet-tinted depth stage revealed only while a stacked sheet recesses the root page.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val depth = maxOf(addSheetProgress.value, otherLargeSheetProgress.value).coerceIn(0f, 1f)
                    alpha = if (depth > 0.001f) 1f else 0f
                }
                .background(backdropStageColor),
        )

        // 2. Stationary live root scaffold: never scaled or clipped live (0 onGloballyPositioned / blur re-rasterization).
        MochiTabScaffold(
            items = tabs,
            state = tabState,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    // Snapshot read of backdropRecaptureToken runs capture only on Open or data-mutating Save/Delete.
                    @Suppress("UNUSED_VARIABLE")
                    val token = backdropRecaptureToken
                    if (useBackdropSprite) {
                        if (backdropCaptureState.dirty || !backdropCaptureState.hasSnapshot) {
                            backdropLayer.record { this@drawWithContent.drawContent() }
                            backdropCaptureState.dirty = false
                            backdropCaptureState.hasSnapshot = true
                        }
                    } else {
                        backdropCaptureState.dirty = true
                        drawContent()
                    }
                }
                .mochiSheetBackdrop(backdropSheet, shrink = false),
        ) { index ->
            when (index) {
                0 -> MochiToolbarScaffold(
                    toolbar = {
                        val bottomInset = LocalMochiBottomBarInset.current
                        // Block sibling hit-test bleed-through caused by MochiFocusRing sharing pointer input with siblings.
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = bottomInset + 12.dp)
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(PointerEventPass.Final)
                                        }
                                    }
                                },
                        ) {
                            MochiFloatingActionButton(
                                onClick = { openAddTxSheet(null, TransactionType.EXPENSE) },
                                modifier = Modifier.testTag("fab_add_transaction"),
                            ) {
                                MochiLucideIcon(
                                    name = "plus",
                                    optical = false,
                                    size = MochiButtonDefaults.IconGlyphFloating,
                                    contentDescription = stringResource(R.string.action_add_record),
                                )
                            }
                        }
                    },
                ) {
                    LedgerScreen(
                        state = state,
                        onSelectMonth = viewModel::selectMonth,
                        onSelectCalendarDay = viewModel::selectCalendarDay,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onFilterTypeChange = viewModel::setFilterType,
                        onOpenBudgetDialog = { openActiveSheet(ActiveSheet.MonthlyBudget) },
                        onPostAllDueRecurring = viewModel::postAllDueRecurringRules,
                        onAddClick = { openAddTxSheet(null, TransactionType.EXPENSE) },
                        onEditTransaction = { rec -> openAddTxSheet(rec, rec.resolvedType()) },
                        onOpenRefundTransaction = { rec -> openActiveSheet(ActiveSheet.TransactionRefund(rec.id)) },
                        onSwipeDeleteTransaction = { rec ->
                            viewModel.deleteTransaction(rec.id, silentToast = true) {
                                toastState.showUndo(title = "已删除账单", actionLabel = "撤销") {
                                    viewModel.restoreTransaction(rec)
                                }
                            }
                        },
                    )
                }

                1 -> StatsScreen(
                    state = state,
                    onShiftDay = viewModel::shiftStatsDay,
                    onSelectDay = viewModel::selectStatsDay,
                    onShiftMonth = viewModel::shiftMonth,
                    onShiftYear = viewModel::shiftYear,
                    onOpenPeriodPicker = { mode -> openActiveSheet(ActiveSheet.PeriodPicker(mode)) },
                    onStatsTypeChange = viewModel::setStatsType,
                    onAddCategoryBudget = { openActiveSheet(ActiveSheet.CategoryBudget(null)) },
                    onEditCategoryBudget = { item -> openActiveSheet(ActiveSheet.CategoryBudget(item)) },
                    onOpenMemoryGallery = { scope -> openActiveSheet(ActiveSheet.MemoryGallery(scope)) },
                    onEditTransaction = { rec -> openAddTxSheet(rec, rec.resolvedType()) },
                    onOpenRefundTransaction = { rec -> openActiveSheet(ActiveSheet.TransactionRefund(rec.id)) },
                    onSwipeDeleteTransaction = { rec ->
                        viewModel.deleteTransaction(rec.id, silentToast = true) {
                            toastState.showUndo(title = "已删除账单", actionLabel = "撤销") {
                                viewModel.restoreTransaction(rec)
                            }
                        }
                    },
                )

                2 -> AssetsScreen(
                    state = state,
                    onAddAccount = { openActiveSheet(ActiveSheet.Account(null)) },
                    onEditAccount = { acc -> openActiveSheet(ActiveSheet.Account(acc)) },
                    onTransferClick = { openAddTxSheet(null, TransactionType.TRANSFER) },
                    onAddRecurring = { openActiveSheet(ActiveSheet.RecurringManager(null)) },
                    onEditRecurring = { rule -> openActiveSheet(ActiveSheet.RecurringManager(rule)) },
                    onToggleRecurringActive = viewModel::toggleRecurringRuleActive,
                    onPostRecurringNow = viewModel::postRecurringRuleNow,
                    onPostAllDueRecurring = viewModel::postAllDueRecurringRules,
                )

                else -> ProfileScreen(
                    userProfile = userProfile,
                    aiEchoConfig = aiEchoConfig,
                    state = state,
                    onOpenEditProfile = { openActiveSheet(ActiveSheet.ProfileEdit) },
                    onUpdateThemeMode = viewModel::updateThemeMode,
                    onUpdatePureBlackDark = viewModel::updatePureBlackDark,
                    onOpenBudgetDialog = { openActiveSheet(ActiveSheet.MonthlyBudget) },
                    onOpenRecurringManager = { openActiveSheet(ActiveSheet.RecurringManager(null)) },
                    onOpenCategoryManager = { openActiveSheet(ActiveSheet.CategoryManager) },
                    onOpenCategoryBudgetDialog = { openActiveSheet(ActiveSheet.CategoryBudget(null)) },
                    onOpenDataTransfer = { openActiveSheet(ActiveSheet.DataTransfer) },
                    onOpenWidgetGallery = { openActiveSheet(ActiveSheet.WidgetGallery) },
                    onOpenMemoryGallery = { openActiveSheet(ActiveSheet.MemoryGallery(MemoryGalleryScope.ALL)) },
                    onOpenAiEchoSettings = { openActiveSheet(ActiveSheet.AiEchoSettings) },
                    onClearAllData = {
                        viewModel.clearAllLocalData()
                    },
                )
            }
        }

        // 3. Zero-child Offscreen GPU backdrop sprite with 4-edge pixel clamp bleed (zero top/side strip even when scrolled).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (useBackdropSprite) 1f else 0f
                }
                .drawBehind {
                    if (!useBackdropSprite || !backdropCaptureState.hasSnapshot) return@drawBehind
                    val depth = maxOf(addSheetProgress.value, otherLargeSheetProgress.value).coerceIn(0f, 1f)
                    if (depth <= 0.001f) {
                        drawLayer(backdropLayer)
                        return@drawBehind
                    }
                    val s = 1f - 0.035f * depth
                    val w = size.width
                    val h = size.height
                    val left = (w * (1f - s)) * 0.5f
                    val top = (h * (1f - s)) * 0.5f
                    val right = w - left
                    val bottom = h - top
                    val edge = 4f
                    val topFill = top + 1f
                    val sideFill = left + 1f

                    // Top edge-bleed: seamlessly extends scrolled white bar OR unscrolled groupedBackground to y=0.
                    clipRect(0f, 0f, w, topFill) {
                        withTransform({
                            scale(scaleX = 1f, scaleY = topFill / edge, pivot = Offset.Zero)
                        }) {
                            drawLayer(backdropLayer)
                        }
                    }
                    // Bottom edge-bleed
                    clipRect(0f, bottom - 1f, w, h) {
                        withTransform({
                            translate(left = 0f, top = bottom - 1f)
                            scale(scaleX = 1f, scaleY = topFill / edge, pivot = Offset.Zero)
                            translate(left = 0f, top = -(h - edge))
                        }) {
                            drawLayer(backdropLayer)
                        }
                    }
                    // Left edge-bleed aligned with scaled sprite scanlines
                    clipRect(0f, top, sideFill, bottom) {
                        withTransform({
                            translate(left = 0f, top = top)
                            scale(scaleX = sideFill / edge, scaleY = s, pivot = Offset.Zero)
                        }) {
                            drawLayer(backdropLayer)
                        }
                    }
                    // Right edge-bleed aligned with scaled sprite scanlines
                    clipRect(right - 1f, top, w, bottom) {
                        withTransform({
                            translate(left = right - 1f, top = top)
                            scale(scaleX = sideFill / edge, scaleY = s, pivot = Offset.Zero)
                            translate(left = -(w - edge), top = 0f)
                        }) {
                            drawLayer(backdropLayer)
                        }
                    }
                    // Center receding backdrop sprite
                    withTransform({
                        scale(scaleX = s, scaleY = s, pivot = center)
                    }) {
                        drawLayer(backdropLayer)
                    }
                },
        )

        when (val sheet = activeSheet) {
            ActiveSheet.MonthlyBudget -> BudgetDialog(
                state = mediumSheetState,
                yearMonth = state.selectedMonth,
                currentLimitCents = state.monthlyBudgetLimitCents,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
                onSave = { cents, onDone -> viewModel.saveMonthlyBudget(cents, onDone) },
                onClear = { onDone -> viewModel.clearMonthlyBudget(onDone) },
            )
            is ActiveSheet.CategoryBudget -> CategoryBudgetDialog(
                state = mediumSheetState,
                expenseCategories = allExpenseCategories,
                editingBudget = sheet.editing,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
                onSave = { catId, cents, onDone -> viewModel.saveCategoryBudget(catId, cents, onDone) },
                onDelete = sheet.editing?.let { item -> { docId, onDone -> viewModel.deleteCategoryBudget(docId, onDone) } },
            )
            is ActiveSheet.Account -> AccountEditorDialog(
                state = mediumSheetState,
                editingAccount = sheet.editing,
                allowDelete = state.accountSummaries.size > 1,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
                onSave = { docId, name, type, initCents, hex, onDone ->
                    viewModel.saveAccount(docId, name, type, initCents, hex, onDone)
                },
                onDelete = sheet.editing?.let { acc -> { docId, onDone -> viewModel.deleteAccount(docId, onDone) } },
            )
            is ActiveSheet.RecurringManager -> RecurringManagerSheet(
                state = largeSheetState,
                initialEditingRule = sheet.editing,
                rules = state.recurringRules,
                dueManualRules = state.dueRecurringRules,
                monthlyFixedExpenseCents = state.monthlyFixedExpenseCents,
                monthlyFixedIncomeCents = state.monthlyFixedIncomeCents,
                postedFixedExpenseThisMonthCents = state.postedFixedExpenseThisMonthCents,
                customCategories = state.customCategories,
                accountNames = accountNames,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
                onSaveRule = { id, title, type, cents, catId, acc, note, freq, day, active, autoPost, postNow, onDone ->
                    viewModel.saveRecurringRule(
                        existingId = id,
                        title = title,
                        type = type,
                        amountCents = cents,
                        categoryId = catId,
                        accountName = acc,
                        note = note,
                        frequency = freq,
                        dayOfPeriod = day,
                        active = active,
                        autoPost = autoPost,
                        postCurrentPeriodNow = postNow,
                        onComplete = onDone,
                    )
                },
                onToggleActive = viewModel::toggleRecurringRuleActive,
                onPostNow = viewModel::postRecurringRuleNow,
                onPostAllDue = viewModel::postAllDueRecurringRules,
                onDeleteRule = viewModel::deleteRecurringRule,
            )
            is ActiveSheet.TransactionRefund -> TransactionRefundSheet(
                state = largeSheetState,
                parent = state.transactionsById[sheet.transactionId],
                customCategories = state.customCategories,
                accountNames = accountNames,
                isSaving = isSaving,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
                onAddRefund = { parentId, kind, cents, acc, note, ts, onDone ->
                    viewModel.addTransactionRefund(parentId, kind, cents, acc, note, ts) {
                        backdropCaptureState.dirty = true
                        backdropRecaptureToken += 1
                        onDone()
                    }
                },
                onDeleteRefund = { refund, onDone ->
                    viewModel.deleteTransactionRefund(refund.id, silentToast = true) {
                        backdropCaptureState.dirty = true
                        backdropRecaptureToken += 1
                        onDone()
                        toastState.showUndo(title = "已删除冲抵记录", actionLabel = "撤销") {
                            viewModel.restoreTransactionRefund(refund)
                        }
                    }
                },
            )
            ActiveSheet.CategoryManager -> CategoryManagerSheet(
                state = largeSheetState,
                customCategories = state.customCategories,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
                onSaveCategory = { id, name, type, iconKey, hex, onDone ->
                    viewModel.saveCustomCategory(id, name, type, iconKey, hex, onDone)
                },
                onDeleteCategory = { viewModel.deleteCustomCategory(it) {} },
            )
            ActiveSheet.DataTransfer -> DataTransferSheet(
                state = largeSheetState,
                transferState = transferState,
                totalRecordCount = state.totalRecordCount,
                customCategories = state.customCategories,
                accountNames = accountNames,
                onDismiss = {
                    viewModel.transfers.clearPendingTransfer()
                    if (activeSheet == sheet) activeSheet = null
                },
                onExportBackup = viewModel.transfers::exportBackupToUri,
                onExportCsv = viewModel.transfers::exportCsvToUri,
                onInspectBackup = viewModel.transfers::inspectBackupUri,
                onConfirmRestoreBackup = viewModel.transfers::confirmRestoreBackup,
                onInspectBillCsv = viewModel.transfers::inspectBillCsvUri,
                onConfirmImportBillCsv = viewModel.transfers::confirmImportBillCsv,
                onClearPending = viewModel.transfers::clearPendingTransfer,
            )
            ActiveSheet.WidgetGallery -> WidgetGallerySheet(
                state = largeSheetState,
                dashboardState = state,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
                onShowMessage = { msg -> toastScope.launch { toastState.enqueue(title = msg) } },
            )
            is ActiveSheet.MemoryGallery -> MemoryGallerySheet(
                state = largeSheetState,
                initialScope = sheet.initialScope,
                selectedMonth = state.selectedMonth,
                selectedYear = state.selectedYear,
                monthlyMemories = state.monthlyMemories,
                annualMemories = state.annualMemories,
                allMemories = state.allMemories,
                customCategories = state.customCategories,
                aiUiState = aiEchoUiState,
                aiConfigured = aiEchoConfig.isConfigured,
                onGenerateEcho = { id -> viewModel.echoes.requestSend(context, id) },
                onRefreshQuote = { id -> viewModel.echoes.requestSend(context, id, refresh = true) },
                onSubmitFollowUp = { id, reply -> viewModel.echoes.requestSend(context, id, reply = reply) },
                onOpenAiSettings = { openActiveSheet(ActiveSheet.AiEchoSettings) },
                onOpenTransaction = { rec ->
                    largeSheetState.hide()
                    activeSheet = null
                    openAddTxSheet(rec, rec.resolvedType())
                },
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
            )
            is ActiveSheet.MemoryPostcard -> MemoryPostcardSheet(
                state = largeSheetState,
                record = state.transactionsById[sheet.transactionId],
                customCategories = state.customCategories,
                aiUiState = aiEchoUiState,
                aiConfigured = aiEchoConfig.isConfigured,
                onGenerateEcho = { id -> viewModel.echoes.requestSend(context, id) },
                onRefreshQuote = { id -> viewModel.echoes.requestSend(context, id, refresh = true) },
                onSubmitFollowUp = { id, reply -> viewModel.echoes.requestSend(context, id, reply = reply) },
                onOpenSettings = { openActiveSheet(ActiveSheet.AiEchoSettings) },
                onEditTransaction = { rec ->
                    largeSheetState.hide()
                    activeSheet = null
                    openAddTxSheet(rec, rec.resolvedType())
                },
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
            )
            ActiveSheet.AiEchoSettings -> AiEchoSettingsSheet(
                state = largeSheetState,
                config = aiEchoConfig,
                uiState = aiEchoUiState,
                onClearTestResult = viewModel.echoes::clearAiTestResult,
                onFetchModels = viewModel.echoes::fetchAiModels,
                onTestConnection = viewModel.echoes::testAiEchoConnection,
                onSaveProfile = viewModel.echoes::saveProviderProfile,
                onActivateProvider = viewModel.echoes::activateProvider,
                onUpdateBehavior = viewModel.echoes::updateEchoBehavior,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
            )
            ActiveSheet.ProfileEdit -> ProfileEditSheet(
                state = mediumSheetState,
                userProfile = userProfile,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
                onSave = { name, subtitle, onDone -> viewModel.updateUserProfile(name, subtitle, onDone) },
            )
            is ActiveSheet.PeriodPicker -> PeriodPickerSheet(
                state = if (sheet.isLarge) largeSheetState else mediumSheetState,
                mode = sheet.mode,
                selectedMonth = state.selectedMonth,
                selectedYear = state.selectedYear,
                selectedDayKey = state.selectedStatsDayKey,
                monthRecordCounts = state.monthRecordCounts,
                yearSummaries = state.yearSummaries,
                onSelectMonth = viewModel::selectMonth,
                onSelectYear = viewModel::selectYear,
                onSelectDay = viewModel::selectStatsDay,
                onDismiss = { if (activeSheet == sheet) activeSheet = null },
            )
            null -> Unit
        }

        if (addTxWarmed) {
            AddTransactionSheet(
                visible = addTxVisible,
                openSessionId = addTxSessionId,
                sheetProgress = addSheetProgress,
                reuseWarmSnapshot = addTxReuseWarmSnapshot,
                onClosed = {
                    if (!addTxVisible) {
                        addTxEditing = null
                        addTxInitialType = preferredWarmType
                        addTxSessionId += 1
                        addTxCleanSnapshotReady = true
                    }
                },
                editingRecord = addTxEditing,
                initialType = addTxInitialType,
                customCategories = state.customCategories,
                accountNames = accountNames,
                accountSummaries = state.accountSummaries,
                defaultAccountName = userProfile.lastUsedAccount,
                isSaving = isSaving,
                onDismiss = { addTxVisible = false },
                onSave = { id, type, amount, catId, note, acc, ts, toAcc, memNote, memPhotos, onDone ->
                    val prev = id?.let { state.transactionsById[it] }
                    val hasMemory = memNote.isNotBlank() || memPhotos.isNotEmpty()
                    val memoryChanged = prev == null || prev.memoryNote != memNote.trim() || prev.photoFileNames != memPhotos
                    val shouldPopPostcard = hasMemory && aiEchoConfig.isConfigured && (prev == null || memoryChanged || !prev.aiEcho.hasEcho)
                    viewModel.saveTransaction(
                        existingId = id,
                        type = type,
                        amountCents = amount,
                        categoryId = catId,
                        note = note,
                        accountName = acc,
                        occurredAtMillis = ts,
                        toAccountName = toAcc,
                        memoryNote = memNote,
                        photoFileNames = memPhotos,
                        onSavedId = if (shouldPopPostcard) {
                            { savedId ->
                                openActiveSheet(ActiveSheet.MemoryPostcard(savedId))
                                viewModel.echoes.requestSend(context, savedId)
                            }
                        } else null,
                    ) {
                        backdropCaptureState.dirty = true
                        backdropRecaptureToken += 1
                        onDone()
                    }
                },
                onDelete = addTxEditing?.let { rec ->
                    { id, onDone ->
                        viewModel.deleteTransaction(id, silentToast = true) {
                            backdropCaptureState.dirty = true
                            backdropRecaptureToken += 1
                            onDone()
                            toastState.showUndo(title = "已删除账单", actionLabel = "撤销") {
                                viewModel.restoreTransaction(rec)
                            }
                        }
                    }
                },
                onOpenRefund = addTxEditing
                    ?.takeIf { it.resolvedType() == TransactionType.EXPENSE }
                    ?.let { rec ->
                        {
                            addTxVisible = false
                            openActiveSheet(ActiveSheet.TransactionRefund(rec.id))
                        }
                    },
            )
        }

        MochiToastHost(state = toastState)
        pendingSend?.let { request ->
            val extra = when {
                request.reply != null -> "明信片标题、追问和你的回答（不含照片）"
                request.refresh -> "当前签文和首张压缩照片（如有）"
                else -> "本条手记附带的压缩照片（如有）"
            }
            LedgerConfirmDialog(
                visible = true,
                title = "发送给 ${request.config.provider.label}？",
                body = "接收地址：${request.config.resolvedBaseUrl()}\n将发送这笔账单的时间、分类、备注、手记，以及$extra。取消不会发送任何内容。",
                confirmLabel = "仅发送这一次",
                destructive = false,
                onDismiss = { viewModel.echoes.cancelSend(request) },
                onConfirm = { viewModel.echoes.confirmSend(context, request) },
            )
        }
    }
}
