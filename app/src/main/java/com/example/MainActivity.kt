package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CustomDropdownKeys
import com.example.domain.FormatUtils
import com.example.domain.GitHubUpdateManager
import com.example.domain.PocketNotificationManager
import com.example.domain.aiimport.AiImportModule
import com.example.domain.aiimport.AiImportWorkspaceContext
import com.example.domain.aiimport.DEFAULT_CHECKLIST_CATEGORIES
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.*
import com.example.widget.WidgetContract
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: PocketManagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PocketNotificationManager.ensureChannels(this)
        handleWidgetLaunchIntent(intent)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val authState by viewModel.userAuth.collectAsStateWithLifecycle()
            val isAppUnlocked by viewModel.isAppUnlocked.collectAsStateWithLifecycle()

            PocketManagerTheme(
                darkTheme = state.settings.theme == "dark",
                accent = state.settings.accent
            ) {
                when {
                    !authState.isRegistered -> {
                        WelcomeSetupScreen(
                            authState = authState,
                            viewModel = viewModel
                        )
                    }
                    authState.appLockEnabled && !isAppUnlocked -> {
                        AppLockScreen(
                            authState = authState,
                            activeWorkspaceName = state.activeProfile.name,
                            viewModel = viewModel
                        )
                    }
                    else -> {
                        PocketManagerShell(
                            state = state,
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetLaunchIntent(intent)
    }

    private fun handleWidgetLaunchIntent(launchIntent: Intent?) {
        val action = launchIntent?.getStringExtra(WidgetContract.EXTRA_WIDGET_ACTION)
        val detectedSmsId = launchIntent?.getIntExtra(WidgetContract.EXTRA_SMS_DETECTED_ID, -1)
            ?.takeIf { it > 0 }
        val checklistId = launchIntent?.getIntExtra(WidgetContract.EXTRA_CHECKLIST_ID, -1)
            ?.takeIf { it > 0 }
        if (!action.isNullOrBlank()) {
            launchIntent.removeExtra(WidgetContract.EXTRA_WIDGET_ACTION)
            launchIntent.removeExtra(WidgetContract.EXTRA_SMS_DETECTED_ID)
            launchIntent.removeExtra(WidgetContract.EXTRA_CHECKLIST_ID)
            viewModel.handleWidgetAction(action, detectedSmsId, checklistId)
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded(this)
        GitHubUpdateManager.checkForUpdatesOnStartup(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.onAppBackgrounded()
        }
    }
}

fun screenIcon(screen: AppScreen): ImageVector {
    return when (screen) {
        AppScreen.DASHBOARD -> Icons.Default.Dashboard
        AppScreen.INSIGHTS -> Icons.Default.PieChart
        AppScreen.MEMBER_REPORT -> Icons.Default.SupervisedUserCircle
        AppScreen.REPORTS -> Icons.Default.PictureAsPdf
        AppScreen.ACCOUNTS -> Icons.Default.AccountBalanceWallet
        AppScreen.TRANSACTIONS -> Icons.Default.SwapHoriz
        AppScreen.PEOPLE -> Icons.Default.Contacts
        AppScreen.CLIENT_PROJECTS -> Icons.Default.BusinessCenter
        AppScreen.DEBTS -> Icons.Default.Payments
        AppScreen.SPLIT -> Icons.Default.Groups
        AppScreen.RECURRING -> Icons.Default.Repeat
        AppScreen.BUDGETS -> Icons.Default.Speed
        AppScreen.GOALS -> Icons.Default.TrackChanges
        AppScreen.INVESTMENTS -> Icons.Default.TrendingUp
        AppScreen.REMINDERS -> Icons.Default.Event
        AppScreen.CHECKLISTS -> Icons.Default.Checklist
        AppScreen.TASKS -> Icons.AutoMirrored.Filled.ListAlt
        AppScreen.NOTES -> Icons.Default.StickyNote2
        AppScreen.CATEGORIES -> Icons.Default.AccountTree
        AppScreen.EXPENSE_TEMPLATES -> Icons.Default.ReceiptLong
        AppScreen.SETTINGS -> Icons.Default.Settings
    }
}

@Composable
fun PocketManagerShell(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val context = LocalContext.current
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val activeSettingsSection by viewModel.activeSettingsSection.collectAsStateWithLifecycle()
    val isInSettingsSubPage = currentScreen == AppScreen.SETTINGS && activeSettingsSection != null
    val dockScreens by viewModel.bottomDockScreens.collectAsStateWithLifecycle()
    val customizeDockOpen by viewModel.customizeDockModalOpen.collectAsStateWithLifecycle()
    val canGoBack by viewModel.canNavigateBack.collectAsStateWithLifecycle()
    val quickOpen by viewModel.quickAddOpen.collectAsStateWithLifecycle()
    val selectedDetailTx by viewModel.selectedDetailTx.collectAsStateWithLifecycle()
    val quickMode by viewModel.quickAddMode.collectAsStateWithLifecycle()
    val processingSmsPayment by viewModel.processingSmsPayment.collectAsStateWithLifecycle()
    val smsWizardContext by viewModel.smsWizardContext.collectAsStateWithLifecycle()
    val searchOpen by viewModel.globalSearchOpen.collectAsStateWithLifecycle()
    val notifOpen by viewModel.notificationCenterOpen.collectAsStateWithLifecycle()
    var calculatorOpen by remember { mutableStateOf(false) }
    var aiImportOpen by remember { mutableStateOf(false) }
    var aiImportInitialModule by remember { mutableStateOf<AiImportModule?>(null) }
    var aiImportInitialJson by remember { mutableStateOf<String?>(null) }
    var statementImportOpen by remember { mutableStateOf(false) }
    var assistantOpen by remember { mutableStateOf(false) }
    val assistantMessages by viewModel.assistantMessages.collectAsStateWithLifecycle()
    val pendingDeleteTarget by viewModel.pendingDeleteTarget.collectAsStateWithLifecycle()
    val pendingUndoEvent by viewModel.pendingUndoEvent.collectAsStateWithLifecycle()
    val pendingRuleSuggestion by viewModel.pendingMerchantRuleSuggestion.collectAsStateWithLifecycle()
    var activeRuleLearnDialog by remember { mutableStateOf<PocketManagerViewModel.MerchantRuleLearningSuggestion?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val otaState by GitHubUpdateManager.state.collectAsStateWithLifecycle()
    val newerCloudBackupAlert by viewModel.newerCloudBackupAlert.collectAsStateWithLifecycle()
    val isRestoringCloudAlert by viewModel.isRestoringCloudAlert.collectAsStateWithLifecycle()

    UndoSnackbarEffect(
        pendingUndoEvent = pendingUndoEvent,
        snackbarHostState = snackbarHostState,
        onUndo = { viewModel.undoLastDelete(it) },
        onConsumed = { viewModel.consumeUndoEvent(it) }
    )

    LaunchedEffect(pendingRuleSuggestion) {
        val suggestion = pendingRuleSuggestion ?: return@LaunchedEffect
        val res = snackbarHostState.showSnackbar(
            message = context.getString(R.string.rule_learn_snackbar, suggestion.displayMerchant),
            actionLabel = context.getString(R.string.rule_learn_action),
            duration = SnackbarDuration.Long
        )
        viewModel.consumeMerchantRuleSuggestion()
        if (res == SnackbarResult.ActionPerformed) {
            activeRuleLearnDialog = suggestion
        }
    }

    activeRuleLearnDialog?.let { suggestion ->
        AlertDialog(
            onDismissRequest = { activeRuleLearnDialog = null },
            containerColor = AiHubCard,
            title = {
                Text(
                    text = stringResource(R.string.rule_learn_dialog_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = AiHubText
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.rule_learn_dialog_body, suggestion.displayMerchant),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            com.example.domain.statement.MerchantRulesStore(context).upsertRule(
                                com.example.domain.statement.MerchantRule(
                                    pattern = suggestion.merchantKey,
                                    displayName = suggestion.displayMerchant,
                                    mode = com.example.domain.statement.MerchantRuleMode.ALWAYS_ASK,
                                    txType = suggestion.txType,
                                    categoryId = suggestion.categoryId,
                                    toAccountId = suggestion.toAccountId,
                                    feeKind = suggestion.feeKind,
                                    markRefund = suggestion.markRefund
                                )
                            )
                            viewModel.showToast(context.getString(R.string.merchant_rules_saved_toast, suggestion.displayMerchant))
                            activeRuleLearnDialog = null
                        }
                    ) {
                        Text(stringResource(R.string.rule_learn_ask_btn), color = AiHubAmber, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = {
                            com.example.domain.statement.MerchantRulesStore(context).upsertRule(
                                com.example.domain.statement.MerchantRule(
                                    pattern = suggestion.merchantKey,
                                    displayName = suggestion.displayMerchant,
                                    mode = com.example.domain.statement.MerchantRuleMode.AUTO,
                                    txType = suggestion.txType,
                                    categoryId = suggestion.categoryId,
                                    toAccountId = suggestion.toAccountId,
                                    feeKind = suggestion.feeKind,
                                    markRefund = suggestion.markRefund
                                )
                            )
                            viewModel.showToast(context.getString(R.string.merchant_rules_saved_toast, suggestion.displayMerchant))
                            activeRuleLearnDialog = null
                        }
                    ) {
                        Text(stringResource(R.string.rule_learn_auto_btn), color = AiHubMint, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { activeRuleLearnDialog = null }) {
                    Text(stringResource(R.string.rule_learn_once_btn), color = AiHubMuted)
                }
            }
        )
    }

    val cloudAlertDriveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.restoreNewerCloudBackupNow(context)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            PocketNotificationManager.ensureChannels(context)
            PocketNotificationManager.rescheduleAllActiveRemindersAsync(context)
        }
    }

    val pendingWidgetAction by viewModel.pendingWidgetAction.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        GitHubUpdateManager.checkForUpdatesOnStartup(context)
        viewModel.onAppForegrounded(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            PocketNotificationManager.shouldAutoPromptNotificationPermission(context)
        ) {
            PocketNotificationManager.markNotificationPermissionPrompted(context)
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(pendingWidgetAction, state.loading) {
        if (!state.loading && pendingWidgetAction != null) {
            viewModel.executePendingWidgetActionIfReady()
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    BackHandler(enabled = drawerState.isOpen || isInSettingsSubPage || canGoBack || currentScreen != AppScreen.DASHBOARD) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            viewModel.navigateBack()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color(0xFF06110E),
                drawerContentColor = Color(0xFFEDF5F1),
                modifier = Modifier.width(284.dp)
            ) {
                DrawerSidebarContent(
                    state = state,
                    currentScreen = currentScreen,
                    onSelectScreen = { target ->
                        viewModel.navigateTo(target)
                        scope.launch { drawerState.close() }
                    },
                    onOpenQuickAdd = {
                        scope.launch { drawerState.close() }
                        viewModel.openQuickAdd(QuickMode.EXPENSE)
                    },
                    onOpenAiImport = {
                        scope.launch { drawerState.close() }
                        aiImportInitialModule = null
                        aiImportInitialJson = null
                        aiImportOpen = true
                    },
                    onOpenAssistant = {
                        scope.launch { drawerState.close() }
                        assistantOpen = true
                    },
                    onToggleTheme = {
                        val nextDark = state.settings.theme != "dark"
                        viewModel.updateSettings { s -> s.copy(theme = if (nextDark) "dark" else "light") }
                    }
                )
            }
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(c.paper100)
        ) {
            val isExpandedScreen = maxWidth >= 840.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (isExpandedScreen) {
                    Box(
                        modifier = Modifier
                            .width(268.dp)
                            .fillMaxHeight()
                            .background(Color(0xFF06110E))
                    ) {
                        DrawerSidebarContent(
                            state = state,
                            currentScreen = currentScreen,
                            onSelectScreen = { viewModel.navigateTo(it) },
                            onOpenQuickAdd = { viewModel.openQuickAdd(QuickMode.EXPENSE) },
                            onOpenAiImport = {
                                aiImportInitialModule = null
                                aiImportInitialJson = null
                                aiImportOpen = true
                            },
                            onOpenAssistant = {
                                assistantOpen = true
                            },
                            onToggleTheme = {
                                val nextDark = state.settings.theme != "dark"
                                viewModel.updateSettings { s -> s.copy(theme = if (nextDark) "dark" else "light") }
                            }
                        )
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = c.paper100,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { UndoSnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        val subPage = activeSettingsSection
                        if (currentScreen == AppScreen.SETTINGS && subPage != null) {
                            SettingsSubPageTopBar(
                                section = subPage,
                                onBack = { viewModel.closeSettingsSection() }
                            )
                        } else {
                            TopAppBarHeader(
                                currentScreen = currentScreen,
                                state = state,
                                showMenuButton = !isExpandedScreen,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onNavigate = { viewModel.navigateTo(it) },
                                onOpenCalculator = { calculatorOpen = true },
                                onOpenSearch = { viewModel.openGlobalSearch() },
                                onOpenNotifications = { viewModel.openNotificationCenter() },
                                onOpenQuickAdd = { viewModel.openQuickAdd(QuickMode.EXPENSE) }
                            )
                        }
                    },
                    bottomBar = {
                        if (!isExpandedScreen && !isInSettingsSubPage) {
                            val visibleDockScreens = remember(dockScreens, state.featureFlags) {
                                val enabled = dockScreens.filter { state.featureFlags.isScreenEnabled(it) }
                                if (enabled.isNotEmpty()) enabled
                                else listOf(AppScreen.DASHBOARD, AppScreen.TRANSACTIONS, AppScreen.SETTINGS)
                            }
                            BottomNavigationDock(
                                dockScreens = visibleDockScreens,
                                currentScreen = currentScreen,
                                onSelectScreen = { viewModel.navigateTo(it) },
                                onLongPressCustomize = { viewModel.openCustomizeDockModal() }
                            )
                        }
                    }
                ) { innerPadding ->
                    val speedDialState = remember { SpeedDialState() }

                    CompositionLocalProvider(
                        LocalSpeedDialState provides speedDialState
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            val scrollState = rememberScrollState()
                            LaunchedEffect(currentScreen, activeSettingsSection) {
                                scrollState.scrollTo(0)
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 1100.dp)
                                ) {
                                    when (currentScreen) {
                                        AppScreen.DASHBOARD -> DashboardScreen(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenAssistant = { assistantOpen = true }
                                        )
                                        AppScreen.INSIGHTS -> InsightsScreen(state, viewModel)
                                        AppScreen.MEMBER_REPORT -> MemberExpenseReportScreen(state, viewModel)
                                        AppScreen.REPORTS -> ReportsScreen(state, viewModel)
                                        AppScreen.ACCOUNTS -> AccountsScreen(state, viewModel)
                                        AppScreen.TRANSACTIONS -> TransactionsScreen(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenAiImport = {
                                                aiImportInitialModule = AiImportModule.TRANSACTIONS
                                                aiImportOpen = true
                                            },
                                            onOpenStatementImport = {
                                                statementImportOpen = true
                                            }
                                        )
                                        AppScreen.PEOPLE -> PeopleScreen(state, viewModel)
                                        AppScreen.CLIENT_PROJECTS -> ClientProjectsScreen(state, viewModel)
                                        AppScreen.DEBTS -> DebtsScreen(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenAiImport = {
                                                aiImportInitialModule = AiImportModule.DEBTS
                                                aiImportOpen = true
                                            }
                                        )
                                        AppScreen.SPLIT -> SplitScreen(state, viewModel)
                                        AppScreen.RECURRING -> RecurringScreen(state, viewModel)
                                        AppScreen.BUDGETS -> BudgetsScreen(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenAiImport = {
                                                aiImportInitialModule = AiImportModule.BUDGETS
                                                aiImportOpen = true
                                            }
                                        )
                                        AppScreen.GOALS -> GoalsScreen(state, viewModel)
                                        AppScreen.INVESTMENTS -> InvestmentsScreen(state, viewModel)
                                        AppScreen.REMINDERS -> RemindersScreen(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenAiImport = {
                                                aiImportInitialModule = AiImportModule.REMINDERS
                                                aiImportOpen = true
                                            }
                                        )
                                        AppScreen.CHECKLISTS -> ChecklistsScreen(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenAiImport = {
                                                aiImportInitialModule = AiImportModule.CHECKLISTS
                                                aiImportOpen = true
                                            }
                                        )
                                        AppScreen.TASKS -> TasksScreen(state, viewModel)
                                        AppScreen.NOTES -> NotesScreen(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenAiImport = {
                                                aiImportInitialModule = AiImportModule.NOTES
                                                aiImportOpen = true
                                            }
                                        )
                                        AppScreen.CATEGORIES -> CategoriesScreen(state, viewModel)
                                        AppScreen.EXPENSE_TEMPLATES -> ExpenseTemplatesScreen(state, viewModel)
                                        AppScreen.SETTINGS -> SettingsScreen(state, viewModel)
                                    }
                                }
                                Spacer(modifier = Modifier.height(88.dp))
                            }

                            // Context-Aware Speed Dial FAB Overlay
                            PocketSpeedDialFabOverlay(
                                config = speedDialState.config,
                                screenKey = currentScreen
                            )

                            // Toast overlay
                            ToastStackOverlay(
                                toasts = state.toasts,
                                onDismiss = { viewModel.dismissToast(it) },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(16.dp)
                            )
                        }
                    }
                }
            }

            QuickAddModal(
                open = quickOpen,
                initialMode = quickMode,
                state = state,
                viewModel = viewModel,
                onClose = { viewModel.closeQuickAdd() }
            )

            TransactionDetailSheet(
                tx = selectedDetailTx,
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.closeTransactionDetail() }
            )

            SmsReviewWizardModal(
                detected = processingSmsPayment,
                state = state,
                wizardContext = smsWizardContext,
                viewModel = viewModel,
                onClose = { viewModel.closeSmsReviewWizard() }
            )

            GlobalSearchScreen(
                open = searchOpen,
                state = state,
                viewModel = viewModel,
                onClose = { viewModel.closeGlobalSearch() }
            )

            SmartDeleteAlertDialog(
                target = pendingDeleteTarget,
                accounts = state.accounts,
                onDismiss = { viewModel.dismissPendingDelete() },
                onConfirmAccountPermanent = { accountId ->
                    viewModel.confirmAccountPermanentDelete(accountId)
                },
                onConfirmAccountTransfer = { accountId, targetAccountId ->
                    viewModel.confirmAccountTransferAndReassign(accountId, targetAccountId)
                },
                onConfirmGoalReturnToAccount = { goalId, targetAccountId ->
                    viewModel.confirmGoalReturnToAccount(goalId, targetAccountId)
                },
                onConfirmGoalDeleteWithoutTransfer = { goalId ->
                    viewModel.confirmGoalDeleteWithoutTransfer(goalId)
                },
                onConfirmStandardDelete = { target ->
                    viewModel.confirmStandardDelete(target)
                }
            )

            UnifiedNotificationCenterModal(
                open = notifOpen,
                state = state,
                viewModel = viewModel,
                onClose = { viewModel.closeNotificationCenter() }
            )

            BottomDockCustomizeModal(
                open = customizeDockOpen,
                dockScreens = dockScreens,
                featureFlags = state.featureFlags,
                onUpdateSlot = { slotIdx, screen -> viewModel.updateBottomDockSlot(slotIdx, screen) },
                onMoveSlot = { fromIdx, toIdx -> viewModel.moveBottomDockSlot(fromIdx, toIdx) },
                onResetDefault = { viewModel.resetBottomDockToDefault() },
                onClose = { viewModel.closeCustomizeDockModal() }
            )

            GitHubOtaUpdateDialog(
                otaState = otaState,
                onToast = { message, isError ->
                    viewModel.showToast(
                        message,
                        if (isError) ToastKind.WARN else ToastKind.INFO
                    )
                }
            )

            NewerCloudBackupDialog(
                cloudFile = newerCloudBackupAlert,
                activeProfileName = state.activeProfile.name,
                isRestoring = isRestoringCloudAlert,
                onRestoreNow = {
                    viewModel.restoreNewerCloudBackupNow(context) { recoveryIntent ->
                        cloudAlertDriveAuthLauncher.launch(recoveryIntent)
                    }
                },
                onKeepLocal = {
                    viewModel.keepLocalDismissCloudBackupAlert()
                }
            )

            QuickCalculatorSheet(
                open = calculatorOpen,
                onDismiss = { calculatorOpen = false }
            )

            val activeAccEntities = remember(state.accounts) {
                state.accounts.map { it.entity }.filter { !it.isArchived }
            }
            val aiImportContext = remember(
                state.settings.customDropdownOptions,
                activeAccEntities,
                state.allCategoriesFlat,
                state.people
            ) {
                val customCats = state.settings.customDropdownOptions[CustomDropdownKeys.CHECKLIST_CATEGORY].orEmpty()
                AiImportWorkspaceContext(
                    checklistCategories = (DEFAULT_CHECKLIST_CATEGORIES + customCats).distinct(),
                    accountNames = activeAccEntities.map { it.name }.distinct(),
                    expenseCategoryNames = state.allCategoriesFlat
                        .filter { it.kind == "expense" }
                        .map { it.name }
                        .distinct(),
                    incomeCategoryNames = state.allCategoriesFlat
                        .filter { it.kind == "income" }
                        .map { it.name }
                        .distinct(),
                    knownPersonNames = state.people
                        .map { it.entity.name.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                )
            }
            val existingTxEntities = remember(state.txs) {
                state.txs.map { it.entity }
            }
            val existingBudgetEntities = remember(state.budgets) {
                state.budgets.map { it.entity }
            }
            val existingDebtEntities = remember(state.debts) {
                state.debts.map { it.entity }
            }
            val existingPeopleEntities = remember(state.people) {
                state.people.map { it.entity }
            }
            AiImportHubSheet(
                open = aiImportOpen,
                workspaceContext = aiImportContext,
                activeAccounts = activeAccEntities,
                categories = state.allCategoriesFlat,
                existingTransactions = existingTxEntities,
                existingReminders = state.reminders,
                existingBudgets = existingBudgetEntities,
                existingDebts = existingDebtEntities,
                existingPeople = existingPeopleEntities,
                initialModule = aiImportInitialModule ?: AiImportModule.ALL,
                initialImportJson = aiImportInitialJson,
                onDismiss = {
                    aiImportOpen = false
                    aiImportInitialJson = null
                },
                onOpenAiSettings = {
                    aiImportOpen = false
                    aiImportInitialJson = null
                    viewModel.openGeminiAiSettings()
                },
                onOpenStatementImport = {
                    aiImportOpen = false
                    aiImportInitialJson = null
                    statementImportOpen = true
                },
                onImportBatch = { payload ->
                    aiImportOpen = false
                    aiImportInitialJson = null
                    viewModel.importAiBatch(payload) { batchIds ->
                        if (!batchIds.isEmpty) {
                            scope.launch {
                                val parts = buildList {
                                    if (batchIds.checklistIds.isNotEmpty()) {
                                        add(context.getString(R.string.ai_import_count_checklists, batchIds.checklistIds.size))
                                    }
                                    if (batchIds.transactionIds.isNotEmpty()) {
                                        add(context.getString(R.string.ai_import_count_transactions, batchIds.transactionIds.size))
                                    }
                                    if (batchIds.noteIds.isNotEmpty()) {
                                        add(context.getString(R.string.ai_import_count_notes, batchIds.noteIds.size))
                                    }
                                    if (batchIds.reminderIds.isNotEmpty()) {
                                        add(context.getString(R.string.ai_import_count_reminders, batchIds.reminderIds.size))
                                    }
                                    if (batchIds.budgetIds.isNotEmpty()) {
                                        add(context.getString(R.string.ai_import_count_budgets, batchIds.budgetIds.size))
                                    }
                                    if (batchIds.debtIds.isNotEmpty()) {
                                        add(context.getString(R.string.ai_import_count_debts, batchIds.debtIds.size))
                                    }
                                }
                                val message = context.getString(
                                    R.string.ai_import_summary_prefix,
                                    parts.joinToString(", ")
                                )
                                val res = snackbarHostState.showSnackbar(
                                    message = message,
                                    actionLabel = context.getString(R.string.ai_import_undo_action),
                                    duration = SnackbarDuration.Long
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    viewModel.undoAiImportBatch(batchIds)
                                }
                            }
                        }
                    }
                }
            )

            StatementImportSheet(
                open = statementImportOpen,
                activeAccounts = activeAccEntities,
                categories = state.allCategoriesFlat,
                existingTransactions = existingTxEntities,
                onDismiss = { statementImportOpen = false },
                onOpenAiSettings = {
                    statementImportOpen = false
                    viewModel.openGeminiAiSettings()
                },
                onImportStatement = { rows, optionalDueReminder ->
                    statementImportOpen = false
                    viewModel.importStatementBatch(rows, optionalDueReminder) { batchIds ->
                        if (!batchIds.isEmpty) {
                            scope.launch {
                                val res = snackbarHostState.showSnackbar(
                                    message = context.getString(
                                        R.string.statement_imported_snackbar,
                                        batchIds.transactionIds.size
                                    ),
                                    actionLabel = context.getString(R.string.ai_import_undo_action),
                                    duration = SnackbarDuration.Long
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    viewModel.undoStatementImportBatch(batchIds)
                                }
                            }
                        }
                    }
                }
            )

            PocketAssistantSheet(
                open = assistantOpen,
                state = state,
                messages = assistantMessages,
                onAppendMessage = { viewModel.appendAssistantMessage(it) },
                onUpdateMessage = { id, transform -> viewModel.updateAssistantMessage(id, transform) },
                onClearChat = { viewModel.clearAssistantChat() },
                onSaveBatch = { payload, onComplete ->
                    viewModel.importAiBatch(payload, onComplete)
                },
                onUndoBatch = { batchIds, onComplete ->
                    viewModel.undoAiImportBatch(batchIds, onComplete)
                },
                onExecuteCommand = { command, accountOverrideId, onComplete ->
                    viewModel.executeAssistantCommand(command, accountOverrideId, onComplete)
                },
                onUndoCommand = { undoData, onComplete ->
                    viewModel.undoAssistantCommand(undoData, onComplete)
                },
                onReviewInImportHub = { rawJson ->
                    assistantOpen = false
                    aiImportInitialModule = AiImportModule.ALL
                    aiImportInitialJson = rawJson
                    aiImportOpen = true
                },
                onOpenImportHub = {
                    assistantOpen = false
                    aiImportInitialModule = null
                    aiImportInitialJson = null
                    aiImportOpen = true
                },
                onOpenAiSettings = {
                    assistantOpen = false
                    viewModel.openGeminiAiSettings()
                },
                onDismiss = { assistantOpen = false }
            )
        }
    }
}

@Composable
private fun SettingsSubPageTopBar(
    section: SettingsSection,
    onBack: () -> Unit
) {
    val c = PocketTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.paper100.copy(alpha = 0.96f))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_subpage_back_button")
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(c.paper50, c.paper200)))
                    .border(1.dp, c.ink900.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Settings",
                    tint = c.ink900,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SETTINGS",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.2.sp,
                    color = c.brand600,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = section.title,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = c.ink900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
    }
}

@Composable
private fun TopAppBarHeader(
    currentScreen: AppScreen,
    state: AppUiState,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onOpenCalculator: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenQuickAdd: () -> Unit
) {
    val c = PocketTheme.colors
    val alertCount = state.unifiedAlerts.size
    val initials = remember(state.settings.profileName) {
        state.settings.profileName.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.take(1).uppercase() }.ifBlank { "PM" }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.paper100.copy(alpha = 0.94f))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (showMenuButton) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("open_drawer_button")
                        .clip(RoundedCornerShape(11.dp))
                        .background(Brush.verticalGradient(listOf(c.paper50, c.paper200)))
                        .border(1.dp, c.ink900.copy(alpha = 0.12f), RoundedCornerShape(11.dp))
                        .clickable { onOpenDrawer() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Open navigation menu",
                        tint = c.ink900,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp)
            ) {
                Text(
                    text = currentScreen.hint.uppercase(),
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    color = c.ink600,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = currentScreen.displayLabel(state.activeProfile.isBusinessOrWorkWorkspace()),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.5.sp,
                    color = c.ink900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Quick Calculator Button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .testTag("quick_calculator_button")
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.paper50)
                    .border(1.dp, c.ink900.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                    .clickable { onOpenCalculator() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Calculate,
                    contentDescription = stringResource(R.string.calc_open_cd),
                    tint = c.ink800,
                    modifier = Modifier.size(19.dp)
                )
            }

            // Global Search Button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .testTag("global_search_button")
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.paper50)
                    .border(1.dp, c.ink900.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                    .clickable { onOpenSearch() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Global Search",
                    tint = c.ink800,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Unified Notification & Alert Center Bell Icon
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .testTag("notification_center_button")
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.paper50)
                    .border(1.dp, c.ink900.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                    .clickable { onOpenNotifications() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsNone,
                    contentDescription = "Notification & Alert Center",
                    tint = c.ink800,
                    modifier = Modifier.size(19.dp)
                )
                if (alertCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(c.coral),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = FormatUtils.bn(alertCount.coerceAtMost(99)),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = Color.White
                        )
                    }
                }
            }

            // Profile Avatar
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(parseHexColor(state.settings.avatarColor))
                    .clickable { onNavigate(AppScreen.SETTINGS) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    color = Color.White
                )
            }

            // Quick Add Button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .testTag("top_quick_add_button")
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(c.brand500, c.brand700)))
                    .clickable { onOpenQuickAdd() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "New entry",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomNavigationDock(
    dockScreens: List<AppScreen>,
    currentScreen: AppScreen,
    onSelectScreen: (AppScreen) -> Unit,
    onLongPressCustomize: () -> Unit
) {
    val dockShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 18.dp,
                shape = dockShape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.55f)
            ),
        shape = dockShape,
        color = Color(0xFF06110E),
        tonalElevation = 8.dp,
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0D211B),
                            Color(0xFF06110E),
                            Color(0xFF040B09)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF4EE0B0).copy(alpha = 0.32f),
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    shape = dockShape
                )
        ) {
            // Subtle top 3D specular bevel highlight line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFF4EE0B0).copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.25f),
                                Color(0xFF4EE0B0).copy(alpha = 0.45f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                dockScreens.forEachIndexed { index, screen ->
                    val active = currentScreen == screen
                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()

                    val targetScale = when {
                        isPressed -> 0.92f
                        active -> 1.04f
                        else -> 1f
                    }
                    val scale by animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "dockTabScale_$index"
                    )

                    val pillShape = RoundedCornerShape(14.dp)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationY = if (active) -3f else 0f
                            }
                            .testTag("dock_${screen.route}")
                            .let {
                                if (active) {
                                    it.shadow(
                                        elevation = 8.dp,
                                        shape = pillShape,
                                        ambientColor = Color(0xFF4EE0B0).copy(alpha = 0.35f),
                                        spotColor = Color(0xFF4EE0B0).copy(alpha = 0.45f)
                                    )
                                } else it
                            }
                            .clip(pillShape)
                            .background(
                                brush = if (active) {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF1A5241),
                                            Color(0xFF0E3026)
                                        )
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Transparent)
                                    )
                                }
                            )
                            .let {
                                if (active) {
                                    it.border(
                                        width = 1.dp,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFF4EE0B0).copy(alpha = 0.55f),
                                                Color(0xFF4EE0B0).copy(alpha = 0.14f)
                                            )
                                        ),
                                        shape = pillShape
                                    )
                                } else it
                            }
                            .combinedClickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelectScreen(screen) },
                                onLongClick = { onLongPressCustomize() }
                            )
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top inner glow indicator dot for active tab
                        Box(
                            modifier = Modifier
                                .width(if (active) 16.dp else 0.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color(0xFF4EE0B0) else Color.Transparent
                                )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Icon(
                            imageVector = screenIcon(screen),
                            contentDescription = screen.label,
                            tint = if (active) Color(0xFF4EE0B0) else Color(0xFF8BA39A),
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = screen.shortDockLabel,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = if (active) Color.White else Color(0xFF8BA39A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BottomDockCustomizeModal(
    open: Boolean,
    dockScreens: List<AppScreen>,
    featureFlags: com.example.data.FeatureFlags = com.example.data.FeatureFlags.ALL_ON,
    onUpdateSlot: (Int, AppScreen) -> Unit,
    onMoveSlot: (Int, Int) -> Unit,
    onResetDefault: () -> Unit,
    onClose: () -> Unit
) {
    if (!open) return
    val c = PocketTheme.colors
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    PocketModal(
        open = open,
        onClose = {
            editingSlotIndex = null
            onClose()
        },
        title = "Customize Bottom Menu",
        sub = "Assign your favorite modules to the 5 bottom shortcut slots or reorder them",
        footer = {
            PocketBtn(
                text = "Reset Default",
                variant = BtnVariant.OUTLINE,
                size = BtnSize.SM,
                testTag = "reset_default_bottom_dock_button",
                onClick = {
                    editingSlotIndex = null
                    onResetDefault()
                }
            )
            PocketBtn(
                text = "Done",
                variant = BtnVariant.PRIMARY,
                size = BtnSize.SM,
                testTag = "close_customize_bottom_dock_button",
                onClick = {
                    editingSlotIndex = null
                    onClose()
                }
            )
        }
    ) {
        Text(
            text = "Tap any slot below to change its screen, or use the arrows to reorder slots. Tip: You can also long-press any icon on the bottom navigation bar anytime to open this menu.",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.5.sp,
            color = c.ink600
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dockScreens.forEachIndexed { index, screen ->
                val isEditingThisSlot = editingSlotIndex == index

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isEditingThisSlot) c.brand50.copy(alpha = 0.65f) else c.paper200.copy(alpha = 0.55f))
                        .border(
                            width = if (isEditingThisSlot) 1.5.dp else 1.dp,
                            color = if (isEditingThisSlot) c.brand600 else c.ink900.copy(alpha = 0.09f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customize_dock_slot_${index + 1}")
                            .clickable {
                                editingSlotIndex = if (isEditingThisSlot) null else index
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Slot badge + Icon
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(c.brand500, c.brand700)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = screenIcon(screen),
                                contentDescription = screen.label,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PocketBadge(
                                    text = "Slot ${index + 1}",
                                    tone = if (isEditingThisSlot) BadgeTone.BRAND else BadgeTone.GOOD
                                )
                                Text(
                                    text = screen.label,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = c.ink900
                                )
                            }
                            Text(
                                text = screen.hint,
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = c.ink600,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Up / Down reorder buttons
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        if (editingSlotIndex == index) editingSlotIndex = index - 1
                                        else if (editingSlotIndex == index - 1) editingSlotIndex = index
                                        onMoveSlot(index, index - 1)
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = "Move Slot ${index + 1} up",
                                    tint = if (index > 0) c.ink800 else c.ink600.copy(alpha = 0.3f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index < dockScreens.lastIndex) {
                                        if (editingSlotIndex == index) editingSlotIndex = index + 1
                                        else if (editingSlotIndex == index + 1) editingSlotIndex = index
                                        onMoveSlot(index, index + 1)
                                    }
                                },
                                enabled = index < dockScreens.lastIndex,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Move Slot ${index + 1} down",
                                    tint = if (index < dockScreens.lastIndex) c.ink800 else c.ink600.copy(alpha = 0.3f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        PocketBtn(
                            text = if (isEditingThisSlot) "Close" else "Swap",
                            size = BtnSize.XS,
                            variant = if (isEditingThisSlot) BtnVariant.NEUTRAL else BtnVariant.PRIMARY,
                            onClick = {
                                editingSlotIndex = if (isEditingThisSlot) null else index
                            }
                        )
                    }

                    if (isEditingThisSlot) {
                        HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                        Text(
                            text = "Choose screen for Slot ${index + 1} (selecting an already-assigned module swaps slots automatically):",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = c.ink700
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppScreen.CUSTOMIZABLE_DOCK_POOL
                                .filter { featureFlags.isScreenEnabled(it) }
                                .forEach { candidate ->
                                val isCurrentInThisSlot = candidate == screen
                                val existingSlotIdx = dockScreens.indexOf(candidate)
                                val isUsedInOtherSlot = existingSlotIdx >= 0 && existingSlotIdx != index

                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                isCurrentInThisSlot -> c.brand600
                                                isUsedInOtherSlot -> c.paper100
                                                else -> c.paper50
                                            }
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = when {
                                                isCurrentInThisSlot -> c.brand700
                                                isUsedInOtherSlot -> c.ink900.copy(alpha = 0.14f)
                                                else -> c.brand600.copy(alpha = 0.28f)
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            onUpdateSlot(index, candidate)
                                            editingSlotIndex = null
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = screenIcon(candidate),
                                        contentDescription = candidate.label,
                                        tint = if (isCurrentInThisSlot) Color.White else c.brand600,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isUsedInOtherSlot) {
                                            "${candidate.label} (Slot ${existingSlotIdx + 1})"
                                        } else {
                                            candidate.label
                                        },
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                        color = when {
                                            isCurrentInThisSlot -> Color.White
                                            isUsedInOtherSlot -> c.ink600
                                            else -> c.ink900
                                        }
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

@Composable
private fun DrawerSidebarContent(
    state: AppUiState,
    currentScreen: AppScreen,
    onSelectScreen: (AppScreen) -> Unit,
    onOpenQuickAdd: () -> Unit,
    onOpenAiImport: () -> Unit,
    onOpenAssistant: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val groups = remember(state.featureFlags) {
        AppScreen.entries
            .filter { state.featureFlags.isScreenEnabled(it) }
            .groupBy { it.group }
    }
    val dash = state.dash
    val isDark = state.settings.theme == "dark"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        // Brand Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF2F9E7D), Color(0xFF0B6B54)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column {
                Text(
                    text = "Pocket Manager",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.5.sp,
                    color = Color.White
                )
                Text(
                    text = "PERSONAL FINANCE OS",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.6.sp,
                    color = Color.White.copy(alpha = 0.45f)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3D Amber "Add an entry" CTA
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFF3B64F), Color(0xFFD4891A))))
                .clickable { onOpenQuickAdd() }
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Add an entry",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = Color(0xFF231401)
                )
                Text(
                    text = if (state.featureFlags.goalsAndBudgets) {
                        "Income · Expense · Transfer · Goal"
                    } else {
                        "Income · Expense · Transfer"
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.sp,
                    color = Color(0xFF231401).copy(alpha = 0.75f)
                )
            }
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = Color(0xFF231401)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Scrollable 15-module navigation list
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            groups.forEach { (groupName, items) ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = groupName.uppercase(),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        letterSpacing = 1.5.sp,
                        color = Color.White.copy(alpha = 0.38f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                    items.forEach { item ->
                        val active = item == currentScreen
                        val isBusinessWorkspace = state.activeProfile.isBusinessOrWorkWorkspace()
                        val itemLabel = item.displayLabel(isBusinessWorkspace)
                        val itemHint = item.displayHint(isBusinessWorkspace)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_${item.route}")
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) Color.White.copy(alpha = 0.12f) else Color.Transparent
                                )
                                .clickable { onSelectScreen(item) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = screenIcon(item),
                                contentDescription = itemLabel,
                                tint = if (active) Color(0xFF4EE0B0) else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(17.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = itemLabel,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.65f)
                                )
                                Text(
                                    text = itemHint,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = 0.35f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Pocket AI Assistant drawer action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("drawer_pocket_ai_assistant")
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF52E0A1).copy(alpha = 0.14f))
                    .border(1.dp, Color(0xFF52E0A1).copy(alpha = 0.36f), RoundedCornerShape(12.dp))
                    .clickable { onOpenAssistant() }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Forum,
                    contentDescription = stringResource(R.string.assistant_drawer_title),
                    tint = Color(0xFF52E0A1),
                    modifier = Modifier.size(17.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.assistant_drawer_title),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.assistant_drawer_hint),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // AI Import Hub drawer action (reuses shared sheet across modules)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawer_ai_import_hub")
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF4EE0B0).copy(alpha = 0.08f))
                    .border(1.dp, Color(0xFF4EE0B0).copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                    .clickable { onOpenAiImport() }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = stringResource(R.string.ai_import_hub_title),
                    tint = Color(0xFF4EE0B0),
                    modifier = Modifier.size(17.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ai_import_hub_title),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.ai_import_hub_drawer_hint),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.45f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom Net Worth & Theme Toggle Footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NET WORTH",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    color = Color.White.copy(alpha = 0.55f)
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { onToggleTheme() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Toggle theme",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = FormatUtils.money(dash?.totalBalance ?: 0.0),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = Color(0xFF4EE0B0)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Today +${FormatUtils.money(dash?.todayIncome ?: 0.0, compact = true)}",
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 10.sp,
                    color = Color(0xFF4EE0B0)
                )
                Text(
                    text = "−${FormatUtils.money(dash?.todayExpense ?: 0.0, compact = true)}",
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 10.sp,
                    color = Color(0xFFFF7A6C)
                )
            }
        }
    }
}

@Composable
private fun ToastStackOverlay(
    toasts: List<ToastMessage>,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        toasts.forEach { t ->
            AnimatedVisibility(
                visible = true,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF06110E).copy(alpha = 0.96f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val iconColor = when (t.kind) {
                        ToastKind.SUCCESS -> Color(0xFF4EE0B0)
                        ToastKind.ERROR -> Color(0xFFFF7A6C)
                        ToastKind.WARN -> Color(0xFFF2B455)
                        ToastKind.INFO -> Color(0xFF63BD9B)
                    }
                    Icon(
                        imageVector = when (t.kind) {
                            ToastKind.SUCCESS -> Icons.Default.CheckCircle
                            ToastKind.ERROR -> Icons.Default.Error
                            ToastKind.WARN -> Icons.Default.WarningAmber
                            ToastKind.INFO -> Icons.Default.Info
                        },
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = t.text,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.5.sp,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss toast",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onDismiss(t.id) }
                    )
                }
            }
        }
    }
}
