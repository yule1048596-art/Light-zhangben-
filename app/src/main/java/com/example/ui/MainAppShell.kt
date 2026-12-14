package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.DonutSmall
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DonutSmall
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOut
import com.example.data.LedgerCatalog
import com.example.data.LedgerExtendedRepository
import com.example.data.LedgerRepository
import com.example.data.RecurringRuleRecord
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.components.AccountEditorDialog
import com.example.ui.components.AddTransactionSheet
import com.example.ui.components.AmbientAtelierBackground
import com.example.ui.components.BudgetDialog
import com.example.ui.components.CategoryBudgetDialog
import com.example.ui.components.CategoryManagerSheet
import com.example.ui.components.RecurringRuleDialog
import com.example.ui.screens.AssetsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.theme.LocalLedgerColors
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    LEDGER(R.string.nav_ledger, Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_tab_ledger"),
    STATS(R.string.nav_stats, Icons.Rounded.DonutSmall, Icons.Outlined.DonutSmall, "nav_tab_stats"),
    ASSETS(R.string.nav_assets, Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_tab_assets"),
    PROFILE(R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person, "nav_tab_profile"),
}

@Composable
fun MainAppShell(
    currentUser: FirebaseUser,
) {
    val uid = currentUser.uid
    val viewModel: LedgerViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val baseRepo = LedgerRepository(db)
                LedgerViewModel(baseRepo, LedgerExtendedRepository(baseRepo), uid)
            }
        }
    )

    val state by viewModel.dashboardState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.LEDGER) }

    // Transaction sheet state
    var showAddSheet by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<TransactionRecord?>(null) }
    var sheetInitialType by remember { mutableStateOf(TransactionType.EXPENSE) }

    // Modals for Budgets, Accounts, Recurring Rules, Custom Categories
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showCategoryBudgetDialog by remember { mutableStateOf(false) }
    var editingCategoryBudget by remember { mutableStateOf<CategoryBudgetProgress?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountSummary?>(null) }
    var showRecurringDialog by remember { mutableStateOf(false) }
    var editingRecurring by remember { mutableStateOf<RecurringRuleRecord?>(null) }
    var showCategoryManager by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val accountNames = remember(state.accountSummaries) {
        state.accountSummaries.map { it.name }.ifEmpty { LedgerCatalog.accounts }
    }
    val allExpenseCategories = remember(state.customCategories) {
        LedgerCatalog.categoriesFor(TransactionType.EXPENSE, state.customCategories)
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = currentTab != AppTab.LEDGER) {
        currentTab = AppTab.LEDGER
    }

    AmbientAtelierBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = Color.Transparent,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.onBackground,
                            contentColor = MaterialTheme.colorScheme.background,
                        )
                    }
                },
                floatingActionButton = {
                    if (currentTab != AppTab.PROFILE) {
                        LuxuryAddFab(
                            onClick = {
                                editingRecord = null
                                sheetInitialType = TransactionType.EXPENSE
                                showAddSheet = true
                            },
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        FloatingAtelierDock(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it },
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = LocalLedgerColors.current.dockBackground,
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding(),
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 720.dp),
                        ) {
                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(220)) togetherWith
                                        fadeOut(animationSpec = tween(160))
                                },
                                label = "tab_crossfade",
                            ) { tab ->
                                when (tab) {
                                    AppTab.LEDGER -> LedgerScreen(
                                        state = state,
                                        onShiftMonth = viewModel::shiftMonth,
                                        onSelectCalendarDay = viewModel::selectCalendarDay,
                                        onSearchQueryChange = viewModel::updateSearchQuery,
                                        onFilterTypeChange = viewModel::setFilterType,
                                        onOpenBudgetDialog = { showBudgetDialog = true },
                                        onPostAllDueRecurring = viewModel::postAllDueRecurringRules,
                                        onAddClick = {
                                            editingRecord = null
                                            sheetInitialType = TransactionType.EXPENSE
                                            showAddSheet = true
                                        },
                                        onEditTransaction = { record ->
                                            editingRecord = record
                                            sheetInitialType = record.resolvedType()
                                            showAddSheet = true
                                        },
                                    )

                                    AppTab.STATS -> StatsScreen(
                                        state = state,
                                        onShiftMonth = viewModel::shiftMonth,
                                        onShiftYear = viewModel::shiftYear,
                                        onStatsTypeChange = viewModel::setStatsType,
                                        onAddCategoryBudget = {
                                            editingCategoryBudget = null
                                            showCategoryBudgetDialog = true
                                        },
                                        onEditCategoryBudget = { item ->
                                            editingCategoryBudget = item
                                            showCategoryBudgetDialog = true
                                        },
                                    )

                                    AppTab.ASSETS -> AssetsScreen(
                                        state = state,
                                        onAddAccount = {
                                            editingAccount = null
                                            showAccountDialog = true
                                        },
                                        onEditAccount = { acc ->
                                            editingAccount = acc
                                            showAccountDialog = true
                                        },
                                        onTransferClick = {
                                            editingRecord = null
                                            sheetInitialType = TransactionType.TRANSFER
                                            showAddSheet = true
                                        },
                                        onAddRecurring = {
                                            editingRecurring = null
                                            showRecurringDialog = true
                                        },
                                        onEditRecurring = { rule ->
                                            editingRecurring = rule
                                            showRecurringDialog = true
                                        },
                                        onToggleRecurringActive = viewModel::toggleRecurringRuleActive,
                                        onPostRecurringNow = viewModel::postRecurringRuleNow,
                                        onPostAllDueRecurring = viewModel::postAllDueRecurringRules,
                                    )

                                    AppTab.PROFILE -> ProfileScreen(
                                        user = currentUser,
                                        state = state,
                                        onOpenBudgetDialog = { showBudgetDialog = true },
                                        onOpenCategoryManager = { showCategoryManager = true },
                                        onOpenCategoryBudgetDialog = {
                                            editingCategoryBudget = null
                                            showCategoryBudgetDialog = true
                                        },
                                        onSignOut = {
                                            signOut(credentialManager = credentialManager, scope = scope)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddTransactionSheet(
            editingRecord = editingRecord,
            initialType = sheetInitialType,
            customCategories = state.customCategories,
            accountNames = accountNames,
            isSaving = isSaving,
            onDismiss = {
                showAddSheet = false
                editingRecord = null
            },
            onSave = { existingId, type, amountCents, categoryId, note, accountName, occurredAtMillis, toAccountName ->
                viewModel.saveTransaction(
                    existingId = existingId,
                    type = type,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    note = note,
                    accountName = accountName,
                    occurredAtMillis = occurredAtMillis,
                    toAccountName = toAccountName,
                    onComplete = {
                        showAddSheet = false
                        editingRecord = null
                    },
                )
            },
            onDelete = editingRecord?.let { record ->
                { id ->
                    viewModel.deleteTransaction(id) {
                        showAddSheet = false
                        editingRecord = null
                    }
                }
            },
        )
    }

    if (showBudgetDialog) {
        BudgetDialog(
            yearMonth = state.selectedMonth,
            currentLimitCents = state.monthlyBudgetLimitCents,
            onDismiss = { showBudgetDialog = false },
            onSave = { limitCents ->
                viewModel.saveMonthlyBudget(limitCents) { showBudgetDialog = false }
            },
            onClear = {
                viewModel.clearMonthlyBudget { showBudgetDialog = false }
            },
        )
    }

    if (showCategoryBudgetDialog) {
        CategoryBudgetDialog(
            expenseCategories = allExpenseCategories,
            editingBudget = editingCategoryBudget,
            onDismiss = {
                showCategoryBudgetDialog = false
                editingCategoryBudget = null
            },
            onSave = { categoryId, limitCents ->
                viewModel.saveCategoryBudget(categoryId, limitCents) {
                    showCategoryBudgetDialog = false
                    editingCategoryBudget = null
                }
            },
            onDelete = editingCategoryBudget?.let { item ->
                { docId ->
                    viewModel.deleteCategoryBudget(docId) {
                        showCategoryBudgetDialog = false
                        editingCategoryBudget = null
                    }
                }
            },
        )
    }

    if (showAccountDialog) {
        AccountEditorDialog(
            editingAccount = editingAccount,
            onDismiss = {
                showAccountDialog = false
                editingAccount = null
            },
            onSave = { existingDocId, name, accountType, initialBalanceCents, colorHex ->
                viewModel.saveAccount(existingDocId, name, accountType, initialBalanceCents, colorHex) {
                    showAccountDialog = false
                    editingAccount = null
                }
            },
            onDelete = editingAccount?.let { acc ->
                { docId ->
                    viewModel.deleteAccount(docId) {
                        showAccountDialog = false
                        editingAccount = null
                    }
                }
            },
        )
    }

    if (showRecurringDialog) {
        RecurringRuleDialog(
            editingRule = editingRecurring,
            customCategories = state.customCategories,
            accountNames = accountNames,
            onDismiss = {
                showRecurringDialog = false
                editingRecurring = null
            },
            onSave = { existingId, title, type, amountCents, categoryId, accountName, note, frequency, dayOfPeriod, active ->
                viewModel.saveRecurringRule(
                    existingId = existingId,
                    title = title,
                    type = type,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    accountName = accountName,
                    note = note,
                    frequency = frequency,
                    dayOfPeriod = dayOfPeriod,
                    active = active,
                    onComplete = {
                        showRecurringDialog = false
                        editingRecurring = null
                    },
                )
            },
            onDelete = editingRecurring?.let { rule ->
                { id ->
                    viewModel.deleteRecurringRule(id) {
                        showRecurringDialog = false
                        editingRecurring = null
                    }
                }
            },
        )
    }

    if (showCategoryManager) {
        CategoryManagerSheet(
            customCategories = state.customCategories,
            onDismiss = { showCategoryManager = false },
            onSaveCategory = { existingId, name, type, iconKey, colorHex ->
                viewModel.saveCustomCategory(existingId, name, type, iconKey, colorHex) {}
            },
            onDeleteCategory = { id ->
                viewModel.deleteCustomCategory(id) {}
            },
        )
    }
}

@Composable
private fun LuxuryAddFab(
    onClick: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = Modifier
            .shadow(
                elevation = if (semanticColors.isDark) 6.dp else 12.dp,
                shape = shape,
                ambientColor = semanticColors.heroEnd.copy(alpha = 0.4f),
                spotColor = semanticColors.heroEnd.copy(alpha = 0.45f),
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(semanticColors.heroStart, semanticColors.heroEnd),
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        semanticColors.heroGoldLine.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.16f),
                    )
                ),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("fab_add_transaction"),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.action_add_record),
                tint = semanticColors.heroGoldLine,
                modifier = Modifier.size(21.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.action_add_record),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = semanticColors.onHero,
            )
        }
    }
}

@Composable
private fun FloatingAtelierDock(
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    val dockShape = RoundedCornerShape(28.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = dockShape,
            color = semanticColors.dockBackground,
            border = BorderStroke(1.dp, semanticColors.dockBorder),
            shadowElevation = if (semanticColors.isDark) 4.dp else 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                        else Color.Transparent,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dock_pill",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dock_content",
                    )

                    val interactionSource = remember { MutableInteractionSource() }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true),
                                onClick = { onSelectTab(tab) },
                            )
                            .minimumInteractiveComponentSize()
                            .padding(vertical = 4.dp)
                            .testTag(tab.testTag),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(pillColor)
                                .padding(horizontal = 16.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = stringResource(tab.labelRes),
                                tint = contentColor,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(tab.labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor,
                            )
                            if (selected) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(semanticColors.goldAccent),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
