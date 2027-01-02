package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.InvalidationTracker
import androidx.room.withTransaction
import com.example.R
import com.example.data.*
import com.example.domain.*
import com.example.domain.aiimport.AiImportDuplicateDetector
import com.example.domain.aiimport.ImportedBatchIds
import com.example.domain.aiimport.ParsedImportChecklist
import com.example.ui.components.SelectedAiImportPayload
import com.example.widget.ChecklistWidgetPrefs
import com.example.widget.PocketWidgetUpdater
import com.example.widget.WidgetContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

enum class ToastKind { SUCCESS, ERROR, INFO, WARN }

data class ToastMessage(
    val id: Long = System.currentTimeMillis() + (Math.random() * 10000).toLong(),
    val text: String,
    val kind: ToastKind = ToastKind.SUCCESS
)

enum class AppScreen(
    val route: String,
    val label: String,
    val hint: String,
    val group: String,
    val shortDockLabel: String = label.split(" ").first()
) {
    DASHBOARD("dashboard", "Dashboard", "Everything at a glance", "Overview", "Dashboard"),
    INSIGHTS("insights", "Insights", "Deep summary & charts", "Overview", "Insights"),
    MEMBER_REPORT("member_report", "Family Member Report", "Member & general spend breakdown", "Overview", "Members"),
    REPORTS("reports", "Reports & PDF", "Module reports, PDF & CSV", "Overview", "Reports"),
    ACCOUNTS("accounts", "Accounts", "Balances", "Money", "Accounts"),
    TRANSACTIONS("transactions", "Transactions", "Income, expense, transfer", "Money", "Transactions"),
    PEOPLE("people", "People", "Contact profiles & history", "Money", "People"),
    CLIENT_PROJECTS("client_projects", "Client Projects", "Contracts, milestones & partner splits", "Money", "Projects"),
    DEBTS("debts", "Debts & Dues", "Lending, borrowing, alerts", "Money", "Debts"),
    SPLIT("split", "Split & Shares", "Group settlements", "Money", "Splits"),
    RECURRING("recurring", "Recurring Payments", "Subscriptions, EMIs, premiums", "Plan & Save", "Recurring"),
    BUDGETS("budgets", "Budgets", "Event & monthly plans", "Plan & Save", "Budgets"),
    GOALS("goals", "Goals", "Deposit, withdraw, spend", "Plan & Save", "Goals"),
    INVESTMENTS("investments", "Investments", "Portfolio, SIPs & valuations", "Plan & Save", "Invest"),
    REMINDERS("reminders", "Reminders", "Calendar & alerts", "Personal", "Reminders"),
    CHECKLISTS("checklists", "Checklists", "Bazar, study & custom lists", "Personal", "Checklists"),
    TASKS("tasks", "To-do list", "Prioritised action list", "Personal", "To-do"),
    NOTES("notes", "Notes", "Quick capture & tags", "Personal", "Notes"),
    CATEGORIES("categories", "Categories", "Main & sub categories", "System", "Categories"),
    EXPENSE_TEMPLATES("expense_templates", "Expense Templates", "Multi-item quick bundles", "Money", "Templates"),
    SETTINGS("settings", "Settings", "Profile, locale, backup", "System", "Settings");

    fun displayLabel(isBusinessWorkspace: Boolean): String = when (this) {
        MEMBER_REPORT -> if (isBusinessWorkspace) "Staff & Asset Report" else "Family Member Report"
        else -> label
    }

    fun displayHint(isBusinessWorkspace: Boolean): String = when (this) {
        MEMBER_REPORT -> if (isBusinessWorkspace) "Staff, asset & project spend" else "Member & general spend breakdown"
        else -> hint
    }

    companion object {
        val DEFAULT_DOCK_ROUTES = listOf("dashboard", "transactions", "reminders", "notes", "settings")

        val DEFAULT_DOCK_SCREENS = listOf(
            DASHBOARD,
            TRANSACTIONS,
            REMINDERS,
            NOTES,
            SETTINGS
        )

        val CUSTOMIZABLE_DOCK_POOL = listOf(
            DASHBOARD,
            TRANSACTIONS,
            ACCOUNTS,
            DEBTS,
            BUDGETS,
            SPLIT,
            GOALS,
            REMINDERS,
            NOTES,
            CHECKLISTS,
            TASKS,
            CATEGORIES,
            SETTINGS,
            RECURRING,
            PEOPLE,
            INSIGHTS,
            MEMBER_REPORT,
            REPORTS
        )

        fun fromRoute(route: String): AppScreen? =
            entries.firstOrNull { it.route.equals(route.trim(), ignoreCase = true) }
    }
}

enum class QuickMode { EXPENSE, INCOME, TRANSFER, GOAL }

enum class SettingsSection(
    val title: String,
    val subtitle: String
) {
    ACCOUNT_SECURITY(
        title = "Account & Security",
        subtitle = "User identity, Google account, 4-digit PIN, biometric & auto-lock delay"
    ),
    WORKSPACES_CATEGORIES(
        title = "Workspaces & Categories",
        subtitle = "Isolated profiles for Personal / Business, workspace details & ledger categories"
    ),
    CLOUD_BACKUP_EXPORT(
        title = "Cloud Backup, Export & Restore",
        subtitle = "Google Drive auto-sync, 1-tap Email backup, JSON snapshots & CSV exports"
    ),
    PREFERENCES_ALERTS(
        title = "Preferences & Alerts",
        subtitle = "Appearance, bottom menu shortcuts, currency, regional digits & payment alerts"
    ),
    CUSTOMIZE_FEATURES(
        title = "Customize Features",
        subtitle = "Turn optional modules ON or OFF to keep menus & dashboards uncluttered"
    ),
    DATA_MANAGEMENT(
        title = "Data Management & Reset",
        subtitle = "Selectively clear individual modules or run a full factory reset"
    ),
    ABOUT_UPDATES(
        title = "App Updates & About",
        subtitle = "Installed version, Package ID, GitHub Releases OTA updater & privacy overview"
    ),
    GEMINI_AI(
        title = "Gemini AI (Built-In Assistant)",
        subtitle = "Encrypted API key, live model loader & direct import generation"
    )
}

data class AppUiState(
    val loading: Boolean = true,
    val profiles: List<ProfileMetadata> = emptyList(),
    val activeProfile: ProfileMetadata = ProfileMetadata.DEFAULT,
    val userAuth: UserAuthState = UserAuthState(),
    val dash: DashboardData? = null,
    val accounts: List<AccountBalance> = emptyList(),
    val categories: List<CategoryNode> = emptyList(),
    val allCategoriesFlat: List<CategoryEntity> = emptyList(),
    val txs: List<TxRow> = emptyList(),
    val people: List<PersonRow> = emptyList(),
    val familyMembers: List<FamilyMemberEntity> = emptyList(),
    val budgets: List<BudgetDetail> = emptyList(),
    val groups: List<GroupDetail> = emptyList(),
    val debts: List<DebtDetail> = emptyList(),
    val goals: List<GoalDetail> = emptyList(),
    val recurringPayments: List<RecurringPaymentDetail> = emptyList(),
    val reminders: List<ReminderEntity> = emptyList(),
    val todos: List<TodoEntity> = emptyList(),
    val notes: List<NoteEntity> = emptyList(),
    val checklists: List<ChecklistDetail> = emptyList(),
    val detectedPayments: List<DetectedPaymentEntity> = emptyList(),
    val unifiedAlerts: List<UnifiedAlertItem> = emptyList(),
    val settings: AppSettingsModel = AppSettingsModel(),
    val featureFlags: FeatureFlags = FeatureFlags.ALL_ON,
    val toasts: List<ToastMessage> = emptyList()
)

data class SmsWizardWorkspaceContext(
    val profile: ProfileMetadata,
    val accounts: List<AccountEntity>,
    val categories: List<CategoryNode>,
    val allCategoriesFlat: List<CategoryEntity>,
    val activeMembers: List<FamilyMemberEntity>,
    val activeDebts: List<DebtDetail> = emptyList()
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PocketManagerViewModel(application: Application) : AndroidViewModel(application) {
    private val navPrefs = application.getSharedPreferences("pocket_nav_prefs", Context.MODE_PRIVATE)
    private val profileManager = ProfileManager.getInstance(application)
    private val _profiles = MutableStateFlow(profileManager.getProfiles())
    private val _activeProfile = MutableStateFlow(profileManager.getActiveProfile())

    private val userAuthManager = UserAuthManager.getInstance(application)
    private val _userAuth = MutableStateFlow(userAuthManager.getAuthState())
    val userAuth: StateFlow<UserAuthState> = _userAuth.asStateFlow()

    private val featureFlagsStore = FeatureFlagsStore(application.applicationContext)
    private val _featureFlags = MutableStateFlow(featureFlagsStore.loadFlags(_activeProfile.value.id))
    val featureFlags: StateFlow<FeatureFlags> = _featureFlags.asStateFlow()

    private val _isAppUnlocked = MutableStateFlow(!_userAuth.value.appLockEnabled)
    val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked.asStateFlow()

    private val _goalPinVersion = MutableStateFlow(0)
    internal fun bumpGoalPinVersionInternal() {
        _goalPinVersion.update { it + 1 }
    }

    @Volatile
    private var lastBackgroundedElapsedMs: Long = 0L

    private val dao: PocketDao
        get() = PocketDatabase.getDatabase(getApplication(), _activeProfile.value.dbName).pocketDao()

    internal fun appContextInternal(): Application = getApplication()

    internal fun activeDatabaseInternal(): PocketDatabase =
        PocketDatabase.getDatabase(getApplication(), _activeProfile.value.dbName)

    internal fun activeDaoInternal(): PocketDao = dao

    val clientProjectController: ClientProjectController = ClientProjectController(
        appContext = application.applicationContext,
        scope = viewModelScope,
        activeDbNameFlow = _activeProfile.map { it.dbName }.distinctUntilChanged(),
        currentDbNameProvider = { _activeProfile.value.dbName },
        onToast = { text, kind -> showToast(text, kind) }
    )

    internal fun refreshSelectedDetailTxNoteLink(txId: Int, noteId: Int?) {
        val current = _selectedDetailTx.value
        if (current != null && current.id == txId) {
            _selectedDetailTx.value = current.copy(
                entity = current.entity.copy(linkedNoteId = noteId)
            )
        }
    }

    private val _toasts = MutableStateFlow<List<ToastMessage>>(emptyList())
    private val _currentScreen = MutableStateFlow(AppScreen.DASHBOARD)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _assistantMessages = MutableStateFlow<List<com.example.domain.aiimport.AssistantChatMessage>>(emptyList())
    val assistantMessages: StateFlow<List<com.example.domain.aiimport.AssistantChatMessage>> = _assistantMessages.asStateFlow()

    private val _activeSettingsSection = MutableStateFlow<SettingsSection?>(null)
    val activeSettingsSection: StateFlow<SettingsSection?> = _activeSettingsSection.asStateFlow()

    data class MerchantRuleLearningSuggestion(
        val merchantKey: String,
        val displayMerchant: String,
        val txType: String,
        val categoryId: Int?,
        val toAccountId: Int?,
        val feeKind: String?,
        val markRefund: Boolean
    )

    private val _pendingMerchantRuleSuggestion = MutableStateFlow<MerchantRuleLearningSuggestion?>(null)
    val pendingMerchantRuleSuggestion: StateFlow<MerchantRuleLearningSuggestion?> = _pendingMerchantRuleSuggestion.asStateFlow()

    fun consumeMerchantRuleSuggestion() {
        _pendingMerchantRuleSuggestion.value = null
    }

    private val _bottomDockScreens = MutableStateFlow(loadSavedDockScreens())
    val bottomDockScreens: StateFlow<List<AppScreen>> = _bottomDockScreens.asStateFlow()

    private val _customizeDockModalOpen = MutableStateFlow(false)
    val customizeDockModalOpen: StateFlow<Boolean> = _customizeDockModalOpen.asStateFlow()

    private val _screenBackstack = MutableStateFlow<List<AppScreen>>(emptyList())
    val canNavigateBack: StateFlow<Boolean> = _screenBackstack.map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _quickAddOpen = MutableStateFlow(false)
    val quickAddOpen: StateFlow<Boolean> = _quickAddOpen.asStateFlow()

    private val _selectedDetailTx = MutableStateFlow<TxRow?>(null)
    val selectedDetailTx: StateFlow<TxRow?> = _selectedDetailTx.asStateFlow()

    private val _processingSmsPayment = MutableStateFlow<DetectedPaymentEntity?>(null)
    val processingSmsPayment: StateFlow<DetectedPaymentEntity?> = _processingSmsPayment.asStateFlow()

    private val _smsWizardContext = MutableStateFlow<SmsWizardWorkspaceContext?>(null)
    val smsWizardContext: StateFlow<SmsWizardWorkspaceContext?> = _smsWizardContext.asStateFlow()

    private val _quickAddMode = MutableStateFlow(QuickMode.EXPENSE)
    val quickAddMode: StateFlow<QuickMode> = _quickAddMode.asStateFlow()

    private val _quickAddInitialScope = MutableStateFlow("individual")
    val quickAddInitialScope: StateFlow<String> = _quickAddInitialScope.asStateFlow()

    private val _pendingOpenAddNoteModal = MutableStateFlow(false)
    val pendingOpenAddNoteModal: StateFlow<Boolean> = _pendingOpenAddNoteModal.asStateFlow()

    private val _pendingWidgetAction = MutableStateFlow<String?>(null)
    val pendingWidgetAction: StateFlow<String?> = _pendingWidgetAction.asStateFlow()

    private val _pendingWidgetSmsId = MutableStateFlow<Int?>(null)
    private val _pendingWidgetChecklistId = MutableStateFlow<Int?>(null)

    private val _pendingOpenChecklistId = MutableStateFlow<Int?>(null)
    val pendingOpenChecklistId: StateFlow<Int?> = _pendingOpenChecklistId.asStateFlow()

    private val _pinnedWidgetChecklistId = MutableStateFlow(
        ChecklistWidgetPrefs.getPinnedChecklistId(getApplication(), _activeProfile.value.dbName)
    )
    val pinnedWidgetChecklistId: StateFlow<Int?> = _pinnedWidgetChecklistId.asStateFlow()

    private val _quickAddPrefillPersonId = MutableStateFlow<Int?>(null)
    val quickAddPrefillPersonId: StateFlow<Int?> = _quickAddPrefillPersonId.asStateFlow()

    private val _quickAddEditTx = MutableStateFlow<TxRow?>(null)
    val quickAddEditTx: StateFlow<TxRow?> = _quickAddEditTx.asStateFlow()

    private val _globalSearchOpen = MutableStateFlow(false)
    val globalSearchOpen: StateFlow<Boolean> = _globalSearchOpen.asStateFlow()

    private val _notificationCenterOpen = MutableStateFlow(false)
    val notificationCenterOpen: StateFlow<Boolean> = _notificationCenterOpen.asStateFlow()

    private val _pendingDeleteTarget = MutableStateFlow<SmartDeleteTarget?>(null)
    val pendingDeleteTarget: StateFlow<SmartDeleteTarget?> = _pendingDeleteTarget.asStateFlow()

    private val _pendingUndoEvent = MutableStateFlow<PendingUndoEvent?>(null)
    val pendingUndoEvent: StateFlow<PendingUndoEvent?> = _pendingUndoEvent.asStateFlow()

    private val _searchOpenAccountId = MutableStateFlow<Int?>(null)
    val searchOpenAccountId: StateFlow<Int?> = _searchOpenAccountId.asStateFlow()

    private val _searchOpenDebtId = MutableStateFlow<Int?>(null)
    val searchOpenDebtId: StateFlow<Int?> = _searchOpenDebtId.asStateFlow()

    private val _searchOpenNoteId = MutableStateFlow<Int?>(null)
    val searchOpenNoteId: StateFlow<Int?> = _searchOpenNoteId.asStateFlow()

    private val _searchOpenGoalId = MutableStateFlow<Int?>(null)
    val searchOpenGoalId: StateFlow<Int?> = _searchOpenGoalId.asStateFlow()

    private val _searchOpenRecurringId = MutableStateFlow<Int?>(null)
    val searchOpenRecurringId: StateFlow<Int?> = _searchOpenRecurringId.asStateFlow()

    internal fun activeProfileSnapshotInternal(): ProfileMetadata = _activeProfile.value

    internal fun activeProfileFlowInternal(): StateFlow<ProfileMetadata> = _activeProfile.asStateFlow()

    internal fun setPendingDeleteTargetInternal(target: SmartDeleteTarget?) {
        _pendingDeleteTarget.value = target
    }

    internal fun emitPendingUndoEventInternal(event: PendingUndoEvent?) {
        _pendingUndoEvent.value = event
    }

    internal fun clearDetailSelectionAfterDelete(txId: Int? = null, noteId: Int? = null) {
        val cur = _selectedDetailTx.value ?: return
        if (txId != null && cur.id == txId) {
            _selectedDetailTx.value = null
        } else if (noteId != null && cur.linkedNoteId == noteId) {
            _selectedDetailTx.value = cur.copy(entity = cur.entity.copy(linkedNoteId = null))
        }
    }

    fun dismissPendingDelete() {
        _pendingDeleteTarget.value = null
    }

    fun consumeUndoEvent(eventId: Long) {
        if (_pendingUndoEvent.value?.eventId == eventId) {
            _pendingUndoEvent.value = null
        }
    }

    private val _isDriveSyncing = MutableStateFlow(false)
    val isDriveSyncing: StateFlow<Boolean> = _isDriveSyncing.asStateFlow()

    private val _pendingDriveRestoreFile = MutableStateFlow<DriveBackupFileInfo?>(null)
    val pendingDriveRestoreFile: StateFlow<DriveBackupFileInfo?> = _pendingDriveRestoreFile.asStateFlow()

    private val _driveSyncStatus = MutableStateFlow(
        DriveSyncPrefs.snapshot(application, _activeProfile.value.id)
    )
    val driveSyncStatus: StateFlow<DriveSyncStatusSnapshot> = _driveSyncStatus.asStateFlow()

    private val _newerCloudBackupAlert = MutableStateFlow<DriveBackupFileInfo?>(null)
    val newerCloudBackupAlert: StateFlow<DriveBackupFileInfo?> = _newerCloudBackupAlert.asStateFlow()

    private val _isRestoringCloudAlert = MutableStateFlow(false)
    val isRestoringCloudAlert: StateFlow<Boolean> = _isRestoringCloudAlert.asStateFlow()

    private val _customReminderTemplates = MutableStateFlow(
        ReminderTemplatePrefs.getCustomTemplates(application)
    )
    val customReminderTemplates: StateFlow<List<CustomReminderTemplate>> =
        _customReminderTemplates.asStateFlow()

    private val _lastReminderLanguage = MutableStateFlow(
        ReminderTemplatePrefs.getPreferredDialogLanguage(application, null)
    )
    val lastReminderLanguage: StateFlow<ReminderLanguage> = _lastReminderLanguage.asStateFlow()

    private val autoBackupSuppressCount = AtomicInteger(0)
    private var autoBackupDebounceJob: Job? = null
    private var activeRoomObserverDb: PocketDatabase? = null
    private var activeRoomObserver: InvalidationTracker.Observer? = null
    private var roomObserverWarmupUntilMs: Long = 0L
    private var lastForegroundCloudCheckMs: Long = 0L
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        attachRoomChangeObserver(_activeProfile.value)
        if (_activeProfile.value.isBusinessOrWorkWorkspace()) {
            viewModelScope.launch(Dispatchers.IO) {
                PocketDatabase.cleanupUntouchedFamilySeedsForBusiness(getApplication(), _activeProfile.value)
            }
        }
        processDueAutoPostDeposits()
        viewModelScope.launch {
            _activeProfile.drop(1).collect { profile ->
                attachRoomChangeObserver(profile)
                if (profile.isBusinessOrWorkWorkspace()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        PocketDatabase.cleanupUntouchedFamilySeedsForBusiness(getApplication(), profile)
                    }
                }
                processDueAutoPostDeposits()
                _featureFlags.value = featureFlagsStore.loadFlags(profile.id)
                refreshDriveSyncStatus()
                // Check if the newly switched workspace has a newer cloud backup
                checkForNewerCloudBackupOnForeground(getApplication(), forceCheck = true)
            }
        }
        registerNetworkRetryCallback()
    }

    private fun attachRoomChangeObserver(profile: ProfileMetadata) {
        try {
            activeRoomObserver?.let { obs ->
                activeRoomObserverDb?.invalidationTracker?.removeObserver(obs)
            }
        } catch (_: Exception) {
        }

        val appCtx = getApplication<Application>()
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        roomObserverWarmupUntilMs = System.currentTimeMillis() + 2_500L

        val watchedTables = arrayOf(
            "accounts", "categories", "people", "family_members", "recurring_payments",
            "transactions", "budgets", "budget_items", "split_groups",
            "group_participants", "group_expenses", "settlements",
            "debts", "debt_payments", "sms_logs", "goals",
            "goal_transactions", "reminders", "todos", "notes",
            "checklists", "checklist_items", "detected_payments", "app_settings",
            "clients", "client_projects", "project_payments", "project_expenses", "project_partners"
        )
        val observer = object : InvalidationTracker.Observer(watchedTables) {
            override fun onInvalidated(tables: Set<String>) {
                PocketWidgetUpdater.refreshAllWidgets(appCtx)
                onLocalDatabaseMutated(profile.id)
            }
        }
        activeRoomObserverDb = db
        activeRoomObserver = observer
        try {
            db.invalidationTracker.addObserver(observer)
        } catch (_: Exception) {
        }
    }

    private fun registerNetworkRetryCallback() {
        val appCtx = getApplication<Application>()
        try {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    retryPendingAutoBackupIfNeeded(appCtx)
                }
            }
            networkCallback = cb
            cm.registerNetworkCallback(request, cb)
        } catch (_: Exception) {
        }
    }

    override fun onCleared() {
        super.onCleared()
        autoBackupDebounceJob?.cancel()
        try {
            activeRoomObserver?.let { obs ->
                activeRoomObserverDb?.invalidationTracker?.removeObserver(obs)
            }
        } catch (_: Exception) {
        }
        try {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            networkCallback?.let { cm?.unregisterNetworkCallback(it) }
        } catch (_: Exception) {
        }
    }

    private fun refreshDriveSyncStatus(isBgSyncing: Boolean = _driveSyncStatus.value.isBackgroundSyncing) {
        val appCtx = getApplication<Application>()
        _driveSyncStatus.value = DriveSyncPrefs.snapshot(
            context = appCtx,
            profileId = _activeProfile.value.id,
            isBackgroundSyncing = isBgSyncing
        )
    }

    private fun onLocalDatabaseMutated(profileId: String) {
        if (autoBackupSuppressCount.get() > 0) return
        if (System.currentTimeMillis() < roomObserverWarmupUntilMs) return
        if (profileId != _activeProfile.value.id) return

        val appCtx = getApplication<Application>()
        val now = System.currentTimeMillis()
        DriveSyncPrefs.setLocalLastModified(appCtx, profileId, now)
        refreshDriveSyncStatus()

        if (_userAuth.value.isGoogleConnected && DriveSyncPrefs.isAutoBackupEnabled(appCtx)) {
            scheduleDebouncedAutoBackup(profileId)
        }
    }

    private fun scheduleDebouncedAutoBackup(profileId: String) {
        autoBackupDebounceJob?.cancel()
        autoBackupDebounceJob = viewModelScope.launch(Dispatchers.IO) {
            delay(5_000L) // 5-second debounce window
            performSilentAutoBackup(getApplication(), profileId)
        }
    }

    private suspend fun performSilentAutoBackup(context: Context, profileId: String) {
        val currentAuth = _userAuth.value
        if (!currentAuth.isGoogleConnected) return
        if (!DriveSyncPrefs.isAutoBackupEnabled(context)) return
        if (_isDriveSyncing.value || _isRestoringCloudAlert.value) {
            DriveSyncPrefs.setPendingCloudBackup(context, profileId, true)
            refreshDriveSyncStatus()
            return
        }

        if (!GoogleDriveBackupManager.isNetworkAvailable(context)) {
            // Offline: fail silently and mark pending for automatic retry on resume / network return
            DriveSyncPrefs.setPendingCloudBackup(context, profileId, true)
            refreshDriveSyncStatus(isBgSyncing = false)
            return
        }

        val targetProfile = _profiles.value.find { it.id == profileId } ?: _activeProfile.value
        val targetDb = PocketDatabase.getDatabase(context, targetProfile.dbName)
        val targetDao = targetDb.pocketDao()

        refreshDriveSyncStatus(isBgSyncing = true)
        try {
            val nowMs = System.currentTimeMillis()
            val deviceId = DriveSyncPrefs.getOrCreateDeviceId(context)
            val deviceModel = DriveSyncPrefs.getDeviceModel()
            val jsonContent = ExportBackupManager.exportBackupJson(
                dao = targetDao,
                clientProjectDao = targetDb.clientProjectDao(),
                templateAndInvestmentDao = targetDb.templateAndInvestmentDao()
            )

            val uploaded = GoogleDriveBackupManager.uploadProfileBackup(
                context = context,
                profileId = targetProfile.id,
                jsonContent = jsonContent,
                fallbackEmail = currentAuth.googleEmail,
                deviceId = deviceId,
                deviceModel = deviceModel,
                updatedAtMillis = nowMs
            )

            val syncedTs = uploaded.effectiveTimestampMillis.takeIf { it > 0L } ?: nowMs
            DriveSyncPrefs.setLastSyncedCloudMetadata(
                context = context,
                profileId = targetProfile.id,
                timestampMs = syncedTs,
                deviceModel = deviceModel
            )
            val stamp = uploaded.friendlyTimeLabel.ifBlank {
                GoogleDriveBackupManager.formatFriendlyTimestamp(syncedTs)
            }
            val updatedAuth = userAuthManager.updateLastDriveBackupAt(stamp)
            withContext(Dispatchers.Main) {
                _userAuth.value = updatedAuth
            }
        } catch (_: Exception) {
            // Silent failure: never annoy the user with error popups during background auto-backup
            DriveSyncPrefs.setPendingCloudBackup(context, targetProfile.id, true)
        } finally {
            refreshDriveSyncStatus(isBgSyncing = false)
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        val appCtx = getApplication<Application>()
        DriveSyncPrefs.setAutoBackupEnabled(appCtx, enabled)
        refreshDriveSyncStatus()
        showToast(
            if (enabled) "Auto-Backup to Google Drive enabled" else "Auto-Backup paused (manual backup still available)",
            ToastKind.INFO
        )
        if (enabled && _userAuth.value.isGoogleConnected) {
            retryPendingAutoBackupIfNeeded(appCtx)
        }
    }

    fun retryPendingAutoBackupIfNeeded(context: Context = getApplication()) {
        val profileId = _activeProfile.value.id
        if (!_userAuth.value.isGoogleConnected) return
        if (!DriveSyncPrefs.isAutoBackupEnabled(context)) return
        if (!DriveSyncPrefs.hasPendingCloudBackup(context, profileId)) return
        if (!GoogleDriveBackupManager.isNetworkAvailable(context)) return
        scheduleDebouncedAutoBackup(profileId)
    }

    fun onAppBackgrounded() {
        val auth = _userAuth.value
        if (!auth.appLockEnabled || !auth.hasValidPin || !_isAppUnlocked.value) return
        val elapsedNow = SystemClock.elapsedRealtime()
        val wallNow = System.currentTimeMillis()
        lastBackgroundedElapsedMs = elapsedNow
        userAuthManager.setLastBackgroundedTimestamp(wallNow)
        if (auth.appLockTimeoutSeconds <= 0) {
            _isAppUnlocked.value = false
        }
    }

    private fun evaluateAppLockTimeoutOnForeground() {
        val auth = _userAuth.value
        if (!auth.appLockEnabled || !auth.hasValidPin || !_isAppUnlocked.value) return
        val timeoutMs = auth.appLockTimeoutSeconds * 1000L
        val elapsedMs = when {
            lastBackgroundedElapsedMs > 0L -> SystemClock.elapsedRealtime() - lastBackgroundedElapsedMs
            else -> {
                val persistedWall = userAuthManager.getLastBackgroundedTimestamp()
                if (persistedWall > 0L) System.currentTimeMillis() - persistedWall else -1L
            }
        }
        lastBackgroundedElapsedMs = 0L
        userAuthManager.setLastBackgroundedTimestamp(0L)
        if (elapsedMs >= 0L && (timeoutMs <= 0L || elapsedMs >= timeoutMs)) {
            _isAppUnlocked.value = false
        }
    }

    fun onAppForegrounded(context: Context) {
        evaluateAppLockTimeoutOnForeground()
        val appCtx = context.applicationContext
        PocketNotificationManager.ensureChannels(appCtx)
        PocketNotificationManager.rescheduleAllActiveRemindersAsync(appCtx)
        if (!_userAuth.value.isGoogleConnected) return
        retryPendingAutoBackupIfNeeded(appCtx)
        checkForNewerCloudBackupOnForeground(appCtx, forceCheck = false)
    }

    fun checkForNewerCloudBackupOnForeground(context: Context, forceCheck: Boolean = false) {
        val appCtx = context.applicationContext
        val currentAuth = _userAuth.value
        if (!currentAuth.isGoogleConnected) return
        if (_isDriveSyncing.value || _isRestoringCloudAlert.value) return
        if (_newerCloudBackupAlert.value != null) return

        val now = System.currentTimeMillis()
        if (!forceCheck && (now - lastForegroundCloudCheckMs) < 20_000L) return
        if (!GoogleDriveBackupManager.isNetworkAvailable(appCtx)) return
        lastForegroundCloudCheckMs = now

        val activeProf = _activeProfile.value
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cloudFile = GoogleDriveBackupManager.findProfileBackupFile(
                    context = appCtx,
                    profileId = activeProf.id,
                    fallbackEmail = currentAuth.googleEmail
                ) ?: return@launch

                if (GoogleDriveBackupManager.shouldPromptForCloudBackup(appCtx, activeProf.id, cloudFile)) {
                    withContext(Dispatchers.Main) {
                        if (_activeProfile.value.id == activeProf.id) {
                            _newerCloudBackupAlert.value = cloudFile
                        }
                    }
                }
            } catch (_: Exception) {
                // Fail silently on startup/foreground check if offline or token needs manual consent
            }
        }
    }

    fun keepLocalDismissCloudBackupAlert() {
        val cloudFile = _newerCloudBackupAlert.value
        _newerCloudBackupAlert.value = null
        if (cloudFile != null) {
            val appCtx = getApplication<Application>()
            DriveSyncPrefs.setDismissedCloudTimestamp(
                context = appCtx,
                profileId = _activeProfile.value.id,
                timestampMs = cloudFile.effectiveTimestampMillis
            )
            showToast("Keeping local data on this device", ToastKind.INFO)
        }
    }

    fun restoreNewerCloudBackupNow(
        context: Context,
        onAuthIntentNeeded: ((Intent) -> Unit)? = null
    ) {
        val cloudFile = _newerCloudBackupAlert.value ?: return
        if (_isRestoringCloudAlert.value || _isDriveSyncing.value) return

        val appCtx = context.applicationContext
        val currentAuth = _userAuth.value
        val activeProf = _activeProfile.value
        _isRestoringCloudAlert.value = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val jsonContent = GoogleDriveBackupManager.downloadProfileBackup(
                    context = appCtx,
                    profileId = activeProf.id,
                    knownFileId = cloudFile.id,
                    fallbackEmail = currentAuth.googleEmail
                )
                val (jsonDeviceId, jsonDeviceModel, jsonUpdatedAt) =
                    GoogleDriveBackupManager.extractSyncMetadataFromJson(jsonContent)

                val importedCount = withAutoBackupSuppressed {
                    ExportBackupManager.restoreBackupJson(
                        dao = dao,
                        jsonContent = jsonContent,
                        isBusinessWorkspace = activeProf.isBusinessOrWorkWorkspace(),
                        clientProjectDao = activeDatabaseInternal().clientProjectDao(),
                        templateAndInvestmentDao = activeDatabaseInternal().templateAndInvestmentDao()
                    )
                }

                val syncedTs = maxOf(
                    cloudFile.effectiveTimestampMillis,
                    jsonUpdatedAt,
                    System.currentTimeMillis()
                )
                val resolvedDevice = cloudFile.deviceModel.ifBlank {
                    jsonDeviceModel.ifBlank { "Cloud Backup" }
                }
                DriveSyncPrefs.setLastSyncedCloudMetadata(
                    context = appCtx,
                    profileId = activeProf.id,
                    timestampMs = syncedTs,
                    deviceModel = resolvedDevice
                )
                DriveSyncPrefs.setLocalLastModified(appCtx, activeProf.id, syncedTs)
                val updatedAuth = userAuthManager.updateLastDriveBackupAt(
                    GoogleDriveBackupManager.formatFriendlyTimestamp(syncedTs)
                )

                syncRestoredReminderSettingsFromDao(dao)
                withContext(Dispatchers.Main) {
                    _userAuth.value = updatedAuth
                    _isRestoringCloudAlert.value = false
                    _newerCloudBackupAlert.value = null
                    refreshDriveSyncStatus()
                    showToast(
                        "Restored ${FormatUtils.bn(importedCount)} records from $resolvedDevice"
                    )
                }
            } catch (e: DriveAuthPermissionException) {
                withContext(Dispatchers.Main) {
                    _isRestoringCloudAlert.value = false
                    showToast(e.message ?: "Google Drive permission required", ToastKind.WARN)
                    e.recoveryIntent?.let { onAuthIntentNeeded?.invoke(it) }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _isRestoringCloudAlert.value = false
                    showToast(e.message ?: "Could not restore cloud backup", ToastKind.ERROR)
                }
            }
        }
    }

    private suspend fun <T> withAutoBackupSuppressed(block: suspend () -> T): T {
        autoBackupSuppressCount.incrementAndGet()
        return try {
            block()
        } finally {
            // Brief grace delay so Room's asynchronous invalidation notification finishes while suppressed
            delay(400L)
            autoBackupSuppressCount.decrementAndGet()
        }
    }

    // ---------------- Customizable 5-Slot Bottom Navigation Dock ----------------
    private fun loadSavedDockScreens(): List<AppScreen> {
        val raw = navPrefs.getString("bottom_dock_slots_v1", null)
        if (raw.isNullOrBlank()) return AppScreen.DEFAULT_DOCK_SCREENS
        val parsed = raw.split(",")
            .mapNotNull { AppScreen.fromRoute(it) }
            .distinct()
        if (parsed.size == 5) return parsed
        val merged = (parsed + AppScreen.DEFAULT_DOCK_SCREENS + AppScreen.CUSTOMIZABLE_DOCK_POOL)
            .distinct()
            .take(5)
        return if (merged.size == 5) merged else AppScreen.DEFAULT_DOCK_SCREENS
    }

    private fun persistDockScreens(screens: List<AppScreen>) {
        val normalized = (screens.distinct() + AppScreen.DEFAULT_DOCK_SCREENS + AppScreen.CUSTOMIZABLE_DOCK_POOL)
            .distinct()
            .take(5)
        _bottomDockScreens.value = normalized
        navPrefs.edit()
            .putString("bottom_dock_slots_v1", normalized.joinToString(",") { it.route })
            .apply()
    }

    fun openCustomizeDockModal() {
        _customizeDockModalOpen.value = true
    }

    fun closeCustomizeDockModal() {
        _customizeDockModalOpen.value = false
    }

    fun updateBottomDockSlot(slotIndex: Int, newScreen: AppScreen) {
        if (slotIndex !in 0..4) return
        val current = _bottomDockScreens.value.toMutableList()
        if (current.size != 5) return
        val existingIdx = current.indexOf(newScreen)
        if (existingIdx == slotIndex) return
        if (existingIdx in 0..4) {
            // Automatically swap with the slot that already holds newScreen to prevent duplicate slots
            val previousScreen = current[slotIndex]
            current[slotIndex] = newScreen
            current[existingIdx] = previousScreen
        } else {
            current[slotIndex] = newScreen
        }
        persistDockScreens(current)
        showToast("Slot ${slotIndex + 1} updated to ${newScreen.label}", ToastKind.INFO)
    }

    fun moveBottomDockSlot(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in 0..4 || toIndex !in 0..4 || fromIndex == toIndex) return
        val current = _bottomDockScreens.value.toMutableList()
        if (current.size != 5) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        persistDockScreens(current)
    }

    fun resetBottomDockToDefault() {
        persistDockScreens(AppScreen.DEFAULT_DOCK_SCREENS)
        showToast("Bottom navigation restored to default 5 tabs", ToastKind.INFO)
    }

    // ---------------- User Identity & App Lock Actions ----------------
    fun completeOnboardingSetup(
        name: String,
        mobile: String,
        backupEmail: String,
        pin: String,
        enableAppLock: Boolean,
        enableBiometric: Boolean
    ) {
        val cleanName = capFirst(name.trim())
        val cleanMobile = mobile.trim()
        val cleanEmail = backupEmail.trim()
        val updated = userAuthManager.completeOnboarding(
            name = cleanName,
            mobile = cleanMobile,
            backupEmail = cleanEmail,
            pin = pin.trim(),
            enableAppLock = enableAppLock,
            enableBiometric = enableBiometric
        )
        _userAuth.value = updated
        _isAppUnlocked.value = true
        updateSettings { s ->
            s.copy(
                profileName = cleanName.ifBlank { s.profileName },
                profilePhone = cleanMobile.ifBlank { s.profilePhone },
                profileEmail = cleanEmail.ifBlank { s.profileEmail }
            )
        }
        showToast("Welcome to Pocket Manager, ${cleanName.ifBlank { "Friend" }}!")
    }

    fun skipOnboardingSetup() {
        _userAuth.value = userAuthManager.skipOnboarding()
        _isAppUnlocked.value = true
        showToast("Setup skipped — you can configure Profile & App Lock anytime in Settings", ToastKind.INFO)
    }

    fun saveUserIdentity(name: String, mobile: String, backupEmail: String) {
        val cleanName = capFirst(name.trim())
        val cleanMobile = mobile.trim()
        val cleanEmail = backupEmail.trim()
        val updated = userAuthManager.saveUserIdentity(cleanName, cleanMobile, cleanEmail)
        _userAuth.value = updated
        updateSettings { s ->
            s.copy(
                profileName = cleanName.ifBlank { s.profileName },
                profilePhone = cleanMobile.ifBlank { s.profilePhone },
                profileEmail = cleanEmail.ifBlank { s.profileEmail }
            )
        }
        showToast("User profile & backup email updated")
    }

    fun onGoogleAccountConnected(displayName: String, email: String, photoUrl: String) {
        val cleanDisplay = capFirst(displayName.trim())
        val cleanEmail = email.trim()
        val updated = userAuthManager.saveGoogleAccount(
            displayName = cleanDisplay,
            email = cleanEmail,
            photoUrl = photoUrl.trim()
        )
        _userAuth.value = updated
        DriveSyncPrefs.ensureEnabledDefaultOnGoogleConnect(getApplication())
        refreshDriveSyncStatus()
        updateSettings { s ->
            s.copy(
                profileName = s.profileName.ifBlank { updated.userName },
                profileEmail = cleanEmail.ifBlank { s.profileEmail }
            )
        }
        showToast("Connected Google Account: $cleanEmail")
        checkForNewerCloudBackupOnForeground(getApplication(), forceCheck = true)
    }

    fun disconnectGoogleAccount(context: Context) {
        userAuthManager.disconnectGoogleAccount(context) { updated ->
            _userAuth.value = updated
            viewModelScope.launch(Dispatchers.Main) {
                showToast("Google Account disconnected", ToastKind.INFO)
            }
        }
    }

    fun setAppPin(pin: String, enabled: Boolean, biometric: Boolean) {
        if (!UserAuthManager.isValidPin(pin)) {
            showToast("Enter a valid 4-digit numeric PIN", ToastKind.ERROR)
            return
        }
        val updated = userAuthManager.setAppPin(pin, enabled, biometric)
        _userAuth.value = updated
        _isAppUnlocked.value = true
        showToast(if (enabled) "4-Digit PIN App Lock enabled" else "4-Digit PIN saved")
    }

    fun setAppLockEnabled(enabled: Boolean) {
        val current = _userAuth.value
        if (enabled && !current.hasValidPin) {
            showToast("Set a 4-digit security PIN first", ToastKind.WARN)
            return
        }
        val updated = userAuthManager.setAppLockEnabled(enabled)
        _userAuth.value = updated
        if (!enabled) {
            _isAppUnlocked.value = true
        }
        showToast(if (enabled) "App Lock enabled" else "App Lock disabled", ToastKind.INFO)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        val updated = userAuthManager.setBiometricEnabled(enabled)
        _userAuth.value = updated
        showToast(if (enabled) "Fingerprint / Biometric unlock enabled" else "Fingerprint unlock disabled", ToastKind.INFO)
    }

    fun setAppLockTimeoutSeconds(seconds: Int) {
        val updated = userAuthManager.setAppLockTimeoutSeconds(seconds)
        _userAuth.value = updated
        showToast("Auto-lock delay set to ${updated.appLockTimeout.label}", ToastKind.INFO)
    }

    fun verifyPin(inputPin: String): Boolean {
        val ok = userAuthManager.verifyPin(inputPin)
        if (ok) {
            lastBackgroundedElapsedMs = 0L
            userAuthManager.setLastBackgroundedTimestamp(0L)
            _isAppUnlocked.value = true
        }
        return ok
    }

    fun unlockAppWithBiometric() {
        lastBackgroundedElapsedMs = 0L
        userAuthManager.setLastBackgroundedTimestamp(0L)
        _isAppUnlocked.value = true
    }

    fun lockAppNow() {
        if (_userAuth.value.appLockEnabled && _userAuth.value.hasValidPin) {
            lastBackgroundedElapsedMs = 0L
            userAuthManager.setLastBackgroundedTimestamp(0L)
            _isAppUnlocked.value = false
        }
    }

    // ---------------- Multi-Profile Actions ----------------
    fun createProfile(name: String, icon: String = "person", workspaceType: String = "") {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            showToast("Enter a profile name", ToastKind.ERROR)
            return
        }
        val created = profileManager.createProfile(capFirst(cleanName), icon, workspaceType)
        _profiles.value = profileManager.getProfiles()
        _activeProfile.value = created
        if (created.isBusinessOrWorkWorkspace()) {
            viewModelScope.launch(Dispatchers.IO) {
                PocketDatabase.cleanupUntouchedFamilySeedsForBusiness(getApplication(), created)
            }
        }
        showToast("Created & switched to ${created.name} workspace")
    }

    fun renameProfile(id: String, newName: String, newIcon: String, newWorkspaceType: String = "") {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) {
            showToast("Enter a profile name", ToastKind.ERROR)
            return
        }
        val updated = profileManager.renameProfile(id, capFirst(cleanName), newIcon, newWorkspaceType)
        if (updated != null) {
            _profiles.value = profileManager.getProfiles()
            if (_activeProfile.value.id == id) {
                _activeProfile.value = updated
            }
            if (updated.isBusinessOrWorkWorkspace()) {
                viewModelScope.launch(Dispatchers.IO) {
                    PocketDatabase.cleanupUntouchedFamilySeedsForBusiness(getApplication(), updated)
                }
            }
            showToast("Workspace updated to ${updated.name}")
        }
    }

    fun switchProfile(id: String) {
        if (_activeProfile.value.id == id) return
        val switched = profileManager.switchProfile(id)
        if (switched != null) {
            _profiles.value = profileManager.getProfiles()
            _activeProfile.value = switched
            _pinnedWidgetChecklistId.value = ChecklistWidgetPrefs.getPinnedChecklistId(getApplication(), switched.dbName)
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            showToast("Switched to ${switched.name} profile")
        }
    }

    fun deleteProfile(id: String) {
        val all = profileManager.getProfiles()
        if (all.size <= 1) {
            showToast("Cannot delete the last remaining profile", ToastKind.ERROR)
            return
        }
        val targetName = all.find { it.id == id }?.name ?: "Profile"
        val deleted = profileManager.deleteProfile(id)
        if (deleted) {
            _profiles.value = profileManager.getProfiles()
            val active = profileManager.getActiveProfile()
            _activeProfile.value = active
            _pinnedWidgetChecklistId.value = ChecklistWidgetPrefs.getPinnedChecklistId(getApplication(), active.dbName)
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            showToast("$targetName deleted")
        }
    }

    fun openSettingsSection(section: SettingsSection) {
        _activeSettingsSection.value = section
    }

    fun closeSettingsSection() {
        _activeSettingsSection.value = null
    }

    fun setFeatureFlag(key: FeatureFlagKey, enabled: Boolean) {
        val profileId = _activeProfile.value.id
        val updated = featureFlagsStore.setFlag(profileId, key, enabled)
        _featureFlags.value = updated
        // If current screen was just turned OFF, return safely to Dashboard
        if (!updated.isScreenEnabled(_currentScreen.value)) {
            _currentScreen.value = AppScreen.DASHBOARD
            _screenBackstack.value = _screenBackstack.value.filter { updated.isScreenEnabled(it) }
        } else {
            _screenBackstack.value = _screenBackstack.value.filter { updated.isScreenEnabled(it) }
        }
        showToast(
            if (enabled) "${key.title} turned ON" else "${key.title} hidden — saved data kept safely",
            ToastKind.INFO
        )
    }

    fun resetFeatureFlagsToDefault() {
        val profileId = _activeProfile.value.id
        _featureFlags.value = featureFlagsStore.resetAll(profileId)
        showToast("All features reset to Default (All ON)", ToastKind.SUCCESS)
    }

    fun openCustomizeFeatures() {
        _activeSettingsSection.value = SettingsSection.CUSTOMIZE_FEATURES
        if (_currentScreen.value != AppScreen.SETTINGS) {
            _screenBackstack.value = (_screenBackstack.value + _currentScreen.value).takeLast(14)
            _currentScreen.value = AppScreen.SETTINGS
        }
    }

    fun openGeminiAiSettings() {
        _activeSettingsSection.value = SettingsSection.GEMINI_AI
        if (_currentScreen.value != AppScreen.SETTINGS) {
            _screenBackstack.value = (_screenBackstack.value + _currentScreen.value).takeLast(14)
            _currentScreen.value = AppScreen.SETTINGS
        }
    }

    fun appendAssistantMessage(message: com.example.domain.aiimport.AssistantChatMessage) {
        _assistantMessages.update { (it + message).takeLast(20) }
    }

    fun updateAssistantMessage(
        messageId: String,
        transform: (com.example.domain.aiimport.AssistantChatMessage) -> com.example.domain.aiimport.AssistantChatMessage
    ) {
        _assistantMessages.update { list ->
            list.map { msg -> if (msg.id == messageId) transform(msg) else msg }
        }
    }

    fun clearAssistantChat() {
        _assistantMessages.value = emptyList()
    }

    fun executeAssistantCommand(
        command: com.example.domain.aiimport.AssistantCommand,
        accountOverrideId: Int?,
        onComplete: (com.example.domain.aiimport.AssistantCommandOutcome) -> Unit
    ) {
        val workspaceName = _activeProfile.value.name
        val currentState = uiState.value
        viewModelScope.launch {
            val outcome = PocketAssistantCommandDispatcher.execute(
                app = getApplication(),
                db = activeDatabaseInternal(),
                workspaceName = workspaceName,
                state = currentState,
                command = command,
                accountOverrideId = accountOverrideId,
                onNavigate = { target -> navigateTo(target) },
                onRecalculateDebt = { debtId -> recalculateDebtStatus(debtId) },
                onRecalculateGoal = { goalId -> recalculateGoalStatus(goalId) }
            )
            onComplete(outcome)
        }
    }

    fun undoAssistantCommand(
        undoData: com.example.domain.aiimport.AssistantCommandUndo,
        onComplete: (Boolean) -> Unit
    ) {
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            val ok = PocketAssistantCommandDispatcher.undo(
                app = getApplication(),
                db = activeDatabaseInternal(),
                workspaceName = workspaceName,
                undoData = undoData,
                onRecalculateDebt = { debtId -> recalculateDebtStatus(debtId) },
                onRecalculateGoal = { goalId -> recalculateGoalStatus(goalId) }
            )
            onComplete(ok)
        }
    }

    fun navigateTo(screen: AppScreen) {
        if (!_featureFlags.value.isScreenEnabled(screen)) {
            _currentScreen.value = AppScreen.DASHBOARD
            showToast("${screen.label} is hidden in Customize Features", ToastKind.INFO)
            return
        }
        val current = _currentScreen.value
        if (screen == AppScreen.SETTINGS && current == AppScreen.SETTINGS) {
            _activeSettingsSection.value = null
            return
        }
        if (current != screen) {
            if (current == AppScreen.SETTINGS) {
                _activeSettingsSection.value = null
            }
            _screenBackstack.value = (_screenBackstack.value + current).takeLast(14)
            _currentScreen.value = screen
        }
    }

    fun navigateBack(): Boolean {
        if (_currentScreen.value == AppScreen.SETTINGS && _activeSettingsSection.value != null) {
            _activeSettingsSection.value = null
            return true
        }
        val stack = _screenBackstack.value
        return if (stack.isNotEmpty()) {
            val prev = stack.last()
            _screenBackstack.value = stack.dropLast(1)
            _currentScreen.value = prev
            true
        } else if (_currentScreen.value != AppScreen.DASHBOARD) {
            _currentScreen.value = AppScreen.DASHBOARD
            true
        } else {
            false
        }
    }

    fun openQuickAdd(
        mode: QuickMode = QuickMode.EXPENSE,
        prefillPersonId: Int? = null,
        initialScope: String = "individual"
    ) {
        _quickAddEditTx.value = null
        _quickAddMode.value = mode
        _quickAddInitialScope.value = if (mode == QuickMode.EXPENSE && initialScope == "split") "split" else "individual"
        _quickAddPrefillPersonId.value = prefillPersonId
        _quickAddOpen.value = true
    }

    fun openEditTransaction(tx: TxRow) {
        _quickAddPrefillPersonId.value = null
        _quickAddInitialScope.value = "individual"
        _quickAddEditTx.value = tx
        _quickAddMode.value = when (tx.type) {
            "income" -> QuickMode.INCOME
            "transfer" -> QuickMode.TRANSFER
            else -> QuickMode.EXPENSE
        }
        _quickAddOpen.value = true
    }

    fun closeQuickAdd() {
        _quickAddOpen.value = false
        _quickAddInitialScope.value = "individual"
        _quickAddPrefillPersonId.value = null
        _quickAddEditTx.value = null
    }

    fun openTransactionDetail(tx: TxRow) {
        _selectedDetailTx.value = tx
    }

    fun closeTransactionDetail() {
        _selectedDetailTx.value = null
    }

    fun handleWidgetAction(action: String?, detectedSmsId: Int? = null, checklistId: Int? = null) {
        val clean = action?.trim().orEmpty()
        if (clean.isBlank()) return
        _pendingWidgetAction.value = clean
        _pendingWidgetSmsId.value = detectedSmsId
        _pendingWidgetChecklistId.value = checklistId
        if (!uiState.value.loading && _isAppUnlocked.value && _userAuth.value.isRegistered) {
            executePendingWidgetActionIfReady()
        }
    }

    fun executePendingWidgetActionIfReady() {
        val action = _pendingWidgetAction.value ?: return
        val smsId = _pendingWidgetSmsId.value
        val checklistId = _pendingWidgetChecklistId.value
        _pendingWidgetAction.value = null
        _pendingWidgetSmsId.value = null
        _pendingWidgetChecklistId.value = null
        when (action) {
            WidgetContract.ACTION_ADD_EXPENSE -> {
                openQuickAdd(QuickMode.EXPENSE, initialScope = "individual")
            }
            WidgetContract.ACTION_ADD_INCOME -> {
                openQuickAdd(QuickMode.INCOME)
            }
            WidgetContract.ACTION_ADD_SPLIT -> {
                if (uiState.value.groups.isNotEmpty()) {
                    openQuickAdd(QuickMode.EXPENSE, initialScope = "split")
                } else {
                    navigateTo(AppScreen.SPLIT)
                    showToast("Create a split group first to add a split expense", ToastKind.INFO)
                }
            }
            WidgetContract.ACTION_ADD_NOTE -> {
                navigateTo(AppScreen.NOTES)
                _pendingOpenAddNoteModal.value = true
            }
            WidgetContract.ACTION_OPEN_SPLIT -> {
                navigateTo(AppScreen.SPLIT)
            }
            WidgetContract.ACTION_OPEN_DEBTS -> {
                navigateTo(AppScreen.DEBTS)
            }
            WidgetContract.ACTION_OPEN_CHECKLISTS -> {
                navigateTo(AppScreen.CHECKLISTS)
                if (checklistId != null && checklistId > 0) {
                    _pendingOpenChecklistId.value = checklistId
                }
            }
            WidgetContract.ACTION_OPEN_NOTES -> {
                navigateTo(AppScreen.NOTES)
            }
            WidgetContract.ACTION_OPEN_REMINDERS -> {
                navigateTo(AppScreen.REMINDERS)
            }
            WidgetContract.ACTION_OPEN_SMS_REVIEW -> {
                navigateTo(AppScreen.DASHBOARD)
                val targetSms = smsId?.let { id -> uiState.value.detectedPayments.find { it.id == id } }
                    ?: uiState.value.detectedPayments.firstOrNull()
                if (targetSms != null) {
                    openSmsReviewWizard(targetSms)
                }
            }
            WidgetContract.ACTION_OPEN_DASHBOARD -> {
                navigateTo(AppScreen.DASHBOARD)
            }
        }
    }

    fun consumePendingOpenAddNoteModal() {
        _pendingOpenAddNoteModal.value = false
    }

    fun openGlobalSearch() {
        _globalSearchOpen.value = true
    }

    fun closeGlobalSearch() {
        _globalSearchOpen.value = false
    }

    fun openAccountFromSearch(accountId: Int) {
        _searchOpenAccountId.value = accountId
        navigateTo(AppScreen.ACCOUNTS)
    }

    fun consumeSearchOpenAccountId(): Int? {
        val id = _searchOpenAccountId.value
        _searchOpenAccountId.value = null
        return id
    }

    fun openDebtFromSearch(debtId: Int) {
        _searchOpenDebtId.value = debtId
        navigateTo(AppScreen.DEBTS)
    }

    fun consumeSearchOpenDebtId(): Int? {
        val id = _searchOpenDebtId.value
        _searchOpenDebtId.value = null
        return id
    }

    fun openNoteFromSearch(noteId: Int) {
        _searchOpenNoteId.value = noteId
        navigateTo(AppScreen.NOTES)
    }

    fun consumeSearchOpenNoteId(): Int? {
        val id = _searchOpenNoteId.value
        _searchOpenNoteId.value = null
        return id
    }

    fun openGoalFromSearch(goalId: Int) {
        _searchOpenGoalId.value = goalId
        navigateTo(AppScreen.GOALS)
    }

    fun consumeSearchOpenGoalId(): Int? {
        val id = _searchOpenGoalId.value
        _searchOpenGoalId.value = null
        return id
    }

    fun openRecurringFromSearch(recurringId: Int) {
        _searchOpenRecurringId.value = recurringId
        navigateTo(AppScreen.RECURRING)
    }

    fun consumeSearchOpenRecurringId(): Int? {
        val id = _searchOpenRecurringId.value
        _searchOpenRecurringId.value = null
        return id
    }

    fun openClientFromSearch(clientId: Int) {
        clientProjectController.selectedProjectId.value = null
        clientProjectController.selectedClientId.value = clientId
        navigateTo(AppScreen.CLIENT_PROJECTS)
    }

    fun openProjectFromSearch(clientId: Int, projectId: Int) {
        clientProjectController.selectedClientId.value = clientId
        clientProjectController.selectedProjectId.value = projectId
        navigateTo(AppScreen.CLIENT_PROJECTS)
    }

    fun openNotificationCenter() {
        _notificationCenterOpen.value = true
    }

    fun closeNotificationCenter() {
        _notificationCenterOpen.value = false
    }

    fun showToast(text: String, kind: ToastKind = ToastKind.SUCCESS) {
        val msg = ToastMessage(text = text, kind = kind)
        _toasts.value = (_toasts.value + msg).takeLast(4)
        viewModelScope.launch {
            kotlinx.coroutines.delay(4000)
            dismissToast(msg.id)
        }
    }

    fun dismissToast(id: Long) {
        _toasts.value = _toasts.value.filterNot { it.id == id }
    }

    private fun capFirst(s: String): String =
        s.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

    private data class LedgerCore(
        val accounts: List<AccountEntity>,
        val categories: List<CategoryEntity>,
        val txs: List<TransactionEntity>,
        val people: List<PersonEntity>,
        val recurring: List<RecurringPaymentEntity>,
        val familyMembers: List<FamilyMemberEntity>
    )

    private data class PlansCore(
        val budgets: List<BudgetEntity>,
        val budgetItems: List<BudgetItemEntity>,
        val goals: List<GoalEntity>,
        val goalTxns: List<GoalTransactionEntity>
    )

    private data class SocialCore(
        val groups: List<SplitGroupEntity>,
        val groupParts: List<GroupParticipantEntity>,
        val groupExps: List<GroupExpenseEntity>,
        val settlements: List<SettlementEntity>,
        val debts: List<DebtEntity>,
        val debtPays: List<DebtPaymentEntity>,
        val smsLogs: List<SmsLogEntity>
    )

    private data class PersonalCore(
        val reminders: List<ReminderEntity>,
        val todos: List<TodoEntity>,
        val notes: List<NoteEntity>,
        val checklists: List<ChecklistEntity>,
        val checklistItems: List<ChecklistItemEntity>,
        val detectedPayments: List<DetectedPaymentEntity>,
        val settingEntity: AppSettingEntity?
    )

    private val ledgerFlow = _activeProfile.flatMapLatest { profile ->
        val activeDao = PocketDatabase.getDatabase(getApplication(), profile.dbName).pocketDao()
        combine(
            combine(
                activeDao.observeAccounts(),
                activeDao.observeCategories(),
                activeDao.observeTransactions()
            ) { a, c, t -> Triple(a, c, t) },
            combine(
                activeDao.observePeople(),
                activeDao.observeRecurringPayments(),
                activeDao.observeFamilyMembers()
            ) { p, r, fm -> Triple(p, r, fm) }
        ) { t1, t2 ->
            LedgerCore(t1.first, t1.second, t1.third, t2.first, t2.second, t2.third)
        }
    }

    private val plansFlow = _activeProfile.flatMapLatest { profile ->
        val activeDao = PocketDatabase.getDatabase(getApplication(), profile.dbName).pocketDao()
        combine(
            activeDao.observeBudgets(),
            activeDao.observeBudgetItems(),
            activeDao.observeGoals(),
            activeDao.observeGoalTransactions()
        ) { b, bi, g, gt -> PlansCore(b, bi, g, gt) }
    }

    private val socialFlow = _activeProfile.flatMapLatest { profile ->
        val activeDao = PocketDatabase.getDatabase(getApplication(), profile.dbName).pocketDao()
        combine(
            combine(
                activeDao.observeSplitGroups(),
                activeDao.observeGroupParticipants(),
                activeDao.observeGroupExpenses(),
                activeDao.observeSettlements()
            ) { g, gp, ge, s -> Quadruple(g, gp, ge, s) },
            combine(
                activeDao.observeDebts(),
                activeDao.observeDebtPayments(),
                activeDao.observeSmsLogs()
            ) { d, dp, sl -> Triple(d, dp, sl) }
        ) { q, t ->
            SocialCore(q.first, q.second, q.third, q.fourth, t.first, t.second, t.third)
        }
    }

    private val personalFlow = _activeProfile.flatMapLatest { profile ->
        val activeDao = PocketDatabase.getDatabase(getApplication(), profile.dbName).pocketDao()
        combine(
            combine(
                activeDao.observeReminders(),
                activeDao.observeTodos(),
                activeDao.observeNotes(),
                activeDao.observeSettings()
            ) { rem, td, nt, st -> Quadruple(rem, td, nt, st) },
            combine(
                activeDao.observeChecklists(),
                activeDao.observeChecklistItems(),
                activeDao.observePendingDetectedPayments()
            ) { cl, ci, dp -> Triple(cl, ci, dp) }
        ) { q, t ->
            PersonalCore(q.first, q.second, q.third, t.first, t.second, t.third, q.fourth)
        }
    }

    private val uiMetaFlow = combine(
        combine(_toasts, _profiles, _activeProfile, _userAuth, _featureFlags) { toasts, profiles, active, auth, flags ->
            UiMeta(toasts, profiles, active, auth, flags)
        },
        _goalPinVersion
    ) { meta, _ -> meta }

    val uiState: StateFlow<AppUiState> = combine(
        ledgerFlow,
        plansFlow,
        socialFlow,
        personalFlow,
        uiMetaFlow
    ) { ledger, plans, social, personal, meta ->
        val (toasts, profilesList, activeProf, authState, activeFlags) = meta
        val settingsModel = ExportBackupManager.parseSettingsJson(personal.settingEntity?.value)
        FormatUtils.setConfig(settingsModel.currency, settingsModel.digits)

        val accountBalances = FinanceEngine.computeAccounts(
            accts = ledger.accounts,
            txs = ledger.txs,
            goalTxns = plans.goalTxns,
            debtPays = social.debtPays,
            debts = social.debts,
            stls = social.settlements,
            gexps = social.groupExps,
            groupParts = social.groupParts
        )
        val catTree = FinanceEngine.buildCategoryTree(ledger.categories)
        val txRows = FinanceEngine.computeTransactions(
            txs = ledger.txs,
            accts = ledger.accounts,
            cats = ledger.categories,
            people = ledger.people,
            familyMembers = ledger.familyMembers
        )
        val goalsDetail = FinanceEngine.computeGoals(
            goals = plans.goals,
            txns = plans.goalTxns,
            accts = ledger.accounts,
            cats = ledger.categories
        )
        val debtsDetail = FinanceEngine.computeDebts(
            debts = social.debts,
            pays = social.debtPays,
            logs = social.smsLogs,
            accts = ledger.accounts
        )
        val budgetsDetail = FinanceEngine.computeBudgets(
            budgets = plans.budgets,
            items = plans.budgetItems,
            txs = ledger.txs,
            cats = ledger.categories,
            gexps = social.groupExps,
            groupParts = social.groupParts
        )
        val groupsDetail = FinanceEngine.computeGroups(
            groups = social.groups,
            parts = social.groupParts,
            exps = social.groupExps,
            stls = social.settlements,
            accts = ledger.accounts,
            cats = ledger.categories
        )
        val peopleRows = FinanceEngine.computePeople(
            people = ledger.people,
            txs = ledger.txs,
            debts = debtsDetail
        )
        val recurringDetail = FinanceEngine.computeRecurring(
            rows = ledger.recurring,
            accts = ledger.accounts,
            cats = ledger.categories,
            people = ledger.people
        )
        val checklistsDetail = FinanceEngine.computeChecklists(
            checklists = personal.checklists,
            items = personal.checklistItems
        )
        val unifiedAlerts = FinanceEngine.computeUnifiedAlerts(
            reminders = personal.reminders,
            recurring = recurringDetail,
            budgets = budgetsDetail,
            debts = debtsDetail,
            todos = personal.todos,
            detectedPayments = personal.detectedPayments
        )
        val dashData = FinanceEngine.computeDashboard(
            accts = accountBalances,
            txs = ledger.txs,
            txRows = txRows,
            goals = goalsDetail,
            debts = debtsDetail,
            budgets = budgetsDetail,
            groups = groupsDetail,
            cats = ledger.categories,
            gexps = social.groupExps,
            groupParts = social.groupParts,
            pinnedGoalId = com.example.domain.GoalPinPrefs.getPinnedGoalId(getApplication(), activeProf.dbName)
        )

        AppUiState(
            loading = false,
            profiles = profilesList,
            activeProfile = activeProf,
            userAuth = authState,
            dash = dashData,
            accounts = accountBalances,
            categories = catTree,
            allCategoriesFlat = ledger.categories,
            txs = txRows,
            people = peopleRows,
            familyMembers = ledger.familyMembers,
            budgets = budgetsDetail,
            groups = groupsDetail,
            debts = debtsDetail,
            goals = goalsDetail,
            recurringPayments = recurringDetail,
            reminders = personal.reminders,
            todos = personal.todos,
            notes = personal.notes,
            checklists = checklistsDetail,
            detectedPayments = personal.detectedPayments,
            unifiedAlerts = unifiedAlerts,
            settings = settingsModel,
            featureFlags = activeFlags,
            toasts = toasts
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppUiState(
            loading = true,
            profiles = _profiles.value,
            activeProfile = _activeProfile.value,
            userAuth = _userAuth.value,
            featureFlags = _featureFlags.value
        )
    )

    // ---------------- Accounts Mutations ----------------
    fun saveAccount(
        editId: Int?,
        name: String,
        type: String,
        institution: String,
        openingBalance: Double,
        color: String,
        icon: String,
        creditLimit: Double = 0.0,
        statementDate: Int? = null,
        dueDate: Int? = null
    ) {
        if (name.isBlank()) {
            showToast("Enter the account name", ToastKind.ERROR)
            return
        }
        val isCard = type.equals("card", ignoreCase = true)
        val cleanLimit = if (isCard) maxOf(0.0, creditLimit) else 0.0
        val cleanStmtDay = if (isCard) statementDate?.takeIf { it in 1..31 } else null
        val cleanDueDay = if (isCard) dueDate?.takeIf { it in 1..31 } else null
        viewModelScope.launch {
            if (editId != null) {
                val existing = dao.getAccountsList().find { it.id == editId }
                dao.updateAccount(
                    AccountEntity(
                        id = editId,
                        name = capFirst(name),
                        type = type,
                        institution = institution.trim().ifBlank { null }?.let { capFirst(it) },
                        openingBalance = openingBalance,
                        color = color,
                        icon = icon,
                        isArchived = existing?.isArchived ?: false,
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        creditLimit = cleanLimit,
                        statementDate = cleanStmtDay,
                        dueDate = cleanDueDay
                    )
                )
                showToast("Account updated")
            } else {
                dao.insertAccount(
                    AccountEntity(
                        name = capFirst(name),
                        type = type,
                        institution = institution.trim().ifBlank { null }?.let { capFirst(it) },
                        openingBalance = openingBalance,
                        color = color,
                        icon = icon,
                        creditLimit = cleanLimit,
                        statementDate = cleanStmtDay,
                        dueDate = cleanDueDay
                    )
                )
                showToast(if (isCard) "Credit card added" else "New account added")
            }
        }
    }

    private suspend fun ensureExpenseCategoryId(
        targetDao: PocketDao,
        preferredNames: List<String>,
        createName: String,
        colorHex: String = "#334155",
        iconName: String = "receipt"
    ): Int {
        val cats = targetDao.getCategoriesList()
        val match = cats.firstOrNull { cat ->
            cat.kind.equals("expense", true) &&
                preferredNames.any { p -> cat.name.equals(p, ignoreCase = true) }
        }
        if (match != null) return match.id
        val parent = cats.firstOrNull {
            it.kind.equals("expense", true) && it.parentId == null &&
                (it.name.contains("EMI", true) || it.name.contains("Tax", true) || it.name.contains("Other", true))
        }
        return targetDao.insertCategory(
            CategoryEntity(
                name = createName,
                kind = "expense",
                parentId = parent?.id,
                color = colorHex,
                icon = iconName
            )
        ).toInt()
    }

    private suspend fun recordFeeEntryInternal(
        targetDao: PocketDao,
        feeAmountPaise: Long,
        feeBearer: String, // "self" or "recoverable"
        accountId: Int,
        date: String,
        feePartyName: String,
        feePersonId: Int?,
        reasonLabel: String,
        feeKind: String = "card_fee",
        linkedDebtId: Int? = null
    ) {
        if (feeAmountPaise <= 0L) return
        val feeAmt = feeAmountPaise / 100.0
        if (feeBearer == "recoverable") {
            val cleanParty = capFirst(feePartyName).ifBlank { "Recoverable Fee" }
            targetDao.insertDebt(
                DebtEntity(
                    partyName = cleanParty,
                    personId = feePersonId,
                    kind = "receivable",
                    amount = feeAmt,
                    accountId = accountId,
                    reason = "Recoverable fee · $reasonLabel",
                    status = "open",
                    alertEnabled = false,
                    affectAccountBalance = true,
                    linkedDebtId = linkedDebtId
                )
            )
        } else {
            val catId = ensureExpenseCategoryId(
                targetDao = targetDao,
                preferredNames = listOf("Bank Charges & Tax", "Bank Charges & Fees", "Bank Charges"),
                createName = "Bank Charges & Fees",
                colorHex = "#334155",
                iconName = "receipt"
            )
            targetDao.insertTransaction(
                TransactionEntity(
                    type = "expense",
                    amount = feeAmt,
                    accountId = accountId,
                    categoryId = catId,
                    personId = feePersonId,
                    party = feePartyName.trim().ifBlank { null }?.let { capFirst(it) },
                    note = "Processing / Convenience Fee · $reasonLabel",
                    date = date,
                    feeAmount = feeAmt,
                    feeBearer = "self",
                    feeKind = feeKind,
                    linkedDebtId = linkedDebtId
                )
            )
        }
    }

    fun payCreditCardBill(
        cardAccountId: Int,
        fromAccountId: Int,
        amount: Double,
        date: String = FormatUtils.todayStr(),
        feeAmount: Double = 0.0,
        feeBearer: String = "self",
        feePartyName: String = "",
        note: String = "",
        onSuccess: () -> Unit = {}
    ) {
        val amtPaise = MemberExpenseReportEngine.toMinorUnits(amount)
        val feePaise = MemberExpenseReportEngine.toMinorUnits(feeAmount)
        if (amtPaise <= 0L) {
            showToast("Enter a valid bill payment amount", ToastKind.ERROR)
            return
        }
        if (fromAccountId <= 0 || fromAccountId == cardAccountId) {
            showToast("Select a different bank/source account", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val cleanDate = date.ifBlank { FormatUtils.todayStr() }
            val cardName = dao.getAccountsList().find { it.id == cardAccountId }?.name ?: "Credit Card"
            val cleanNote = note.trim().ifBlank { "Credit card bill payment · $cardName" }
            dao.insertTransaction(
                TransactionEntity(
                    type = "transfer",
                    amount = amtPaise / 100.0,
                    accountId = fromAccountId,
                    toAccountId = cardAccountId,
                    party = cardName,
                    note = cleanNote,
                    date = cleanDate,
                    feeAmount = if (feePaise > 0L) feePaise / 100.0 else 0.0,
                    feeBearer = if (feePaise > 0L) feeBearer else null,
                    feeKind = "card_bill_payment"
                )
            )
            if (feePaise > 0L) {
                recordFeeEntryInternal(
                    targetDao = dao,
                    feeAmountPaise = feePaise,
                    feeBearer = feeBearer,
                    accountId = fromAccountId,
                    date = cleanDate,
                    feePartyName = feePartyName.ifBlank { cardName },
                    feePersonId = null,
                    reasonLabel = "$cardName bill payment",
                    feeKind = "card_fee"
                )
            }
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            showToast("${MemberExpenseReportEngine.formatMinorUnits(amtPaise)} card bill paid (recorded as transfer)")
            onSuccess()
        }
    }

    fun deleteAccount(id: Int) {
        viewModelScope.launch {
            dao.deleteTransactionsByAccount(id)
            dao.clearDebtAccountRefs(id)
            dao.clearDebtPaymentAccountRefs(id)
            dao.clearGoalTxnFromAccountRefs(id)
            dao.clearGoalTxnToAccountRefs(id)
            dao.clearGoalAccountRefs(id)
            dao.clearSettlementAccountRefs(id)
            dao.clearGroupExpenseAccountRefs(id)
            dao.clearRecurringAccountRefs(id)
            dao.deleteAccount(id)
            showToast("Account deleted")
        }
    }

    // ---------------- Family Members / Business Allocation Targets Mutations ----------------
    fun addFamilyMember(
        name: String,
        relationship: String = "Other",
        onCreated: (Int) -> Unit = {}
    ) {
        val isBusiness = _activeProfile.value.isBusinessOrWorkWorkspace()
        val sectionLabel = if (isBusiness) "Staff, Assets & Projects" else "Family Members"
        val cleanName = capFirst(name)
        if (cleanName.isBlank()) {
            showToast(if (isBusiness) "Enter a name" else "Enter the family member's name", ToastKind.ERROR)
            return
        }
        val cleanRel = capFirst(relationship).ifBlank { "Other" }
        val workspaceKey = _activeProfile.value.dbName
        viewModelScope.launch {
            val existing = dao.getFamilyMembersList().find {
                it.name.trim().equals(cleanName, ignoreCase = true)
            }
            if (existing != null) {
                if (!existing.isActive) {
                    dao.updateFamilyMember(existing.copy(relationship = cleanRel, isActive = true))
                    showToast("$cleanName reactivated in $sectionLabel")
                } else {
                    showToast("$cleanName is already in $sectionLabel", ToastKind.INFO)
                }
                onCreated(existing.id)
                return@launch
            }
            val newId = dao.insertFamilyMember(
                FamilyMemberEntity(
                    workspaceId = workspaceKey,
                    name = cleanName,
                    relationship = cleanRel,
                    isActive = true,
                    createdAt = System.currentTimeMillis()
                )
            ).toInt()
            showToast("$cleanName added to $sectionLabel")
            onCreated(newId)
        }
    }

    fun updateFamilyMember(
        id: Int,
        name: String,
        relationship: String
    ) {
        val isBusiness = _activeProfile.value.isBusinessOrWorkWorkspace()
        val cleanName = capFirst(name)
        if (cleanName.isBlank()) {
            showToast(if (isBusiness) "Enter a name" else "Enter the family member's name", ToastKind.ERROR)
            return
        }
        val cleanRel = capFirst(relationship).ifBlank { "Other" }
        viewModelScope.launch {
            val existing = dao.getFamilyMembersList().find { it.id == id } ?: return@launch
            dao.updateFamilyMember(
                existing.copy(
                    name = cleanName,
                    relationship = cleanRel
                )
            )
            showToast(if (isBusiness) "Entry updated" else "Family member updated")
        }
    }

    fun toggleFamilyMemberActive(id: Int, isActive: Boolean) {
        val isBusiness = _activeProfile.value.isBusinessOrWorkWorkspace()
        viewModelScope.launch {
            dao.setFamilyMemberActive(id = id, isActive = isActive)
            val entityWord = if (isBusiness) "Item" else "Member"
            showToast(if (isActive) "$entityWord activated" else "$entityWord deactivated (history preserved)")
        }
    }

    // ---------------- Transactions & Split-Expense Mutations ----------------
    fun addTransaction(
        type: String,
        amount: Double,
        accountId: Int?,
        toAccountId: Int? = null,
        categoryId: Int? = null,
        personId: Int? = null,
        party: String = "",
        note: String = "",
        date: String = FormatUtils.todayStr(),
        splitGroupId: Int? = null,
        splitPaidByParticipantId: Int? = null,
        splitAffectAccountBalance: Boolean = true,
        beneficiaryMemberId: Int? = null,
        feeAmount: Double = 0.0,
        feeBearer: String = "self",
        feePartyName: String = "",
        linkedNoteId: Int? = null,
        budgetPlanKey: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (amount <= 0) {
            showToast("Enter a valid amount", ToastKind.ERROR)
            return
        }
        val feePaise = MemberExpenseReportEngine.toMinorUnits(feeAmount)
        val isSplitExpense = type == "expense" && splitGroupId != null && splitGroupId > 0
        val splitGroup = if (isSplitExpense) uiState.value.groups.find { it.id == splitGroupId } else null
        val chosenSplitPayer = if (isSplitExpense) {
            splitGroup?.participants?.find { it.id == splitPaidByParticipantId }
                ?: splitGroup?.participants?.find { it.isSelf }
        } else null
        val isSplitPaidBySelf = if (isSplitExpense) (chosenSplitPayer?.isSelf ?: true) else true
        val requiresAccount = !isSplitExpense || (isSplitPaidBySelf && splitAffectAccountBalance)

        if (requiresAccount && (accountId == null || accountId <= 0)) {
            showToast("Pick an account", ToastKind.ERROR)
            return
        }
        if (type == "transfer" && (toAccountId == null || toAccountId == accountId)) {
            showToast("Choose a different destination account", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val cleanDate = date.ifBlank { FormatUtils.todayStr() }
            val cleanParty = party.trim().ifBlank { null }?.let { capFirst(it) }
            val cleanNote = note.trim().ifBlank { null }?.let { capFirst(it) }

            if (isSplitExpense && splitGroupId != null) {
                val dbParticipants = dao.getParticipantsByGroup(splitGroupId)
                val dbSelf = dbParticipants.find { it.isSelf }
                val dbPayer = dbParticipants.find { it.id == splitPaidByParticipantId } ?: dbSelf
                val paidBySelf = dbPayer?.isSelf ?: true
                val effectiveAffect = paidBySelf && splitAffectAccountBalance && accountId != null && accountId > 0
                val effectiveAccountId = if (effectiveAffect) accountId else null
                val catName = uiState.value.allCategoriesFlat.find { it.id == categoryId }?.name
                val exTitle = cleanParty ?: cleanNote ?: catName ?: "Shared Expense"
                dao.insertGroupExpense(
                    GroupExpenseEntity(
                        groupId = splitGroupId,
                        title = exTitle,
                        amount = amount,
                        paidByParticipantId = splitPaidByParticipantId ?: dbSelf?.id,
                        accountId = effectiveAccountId,
                        affectAccountBalance = effectiveAffect,
                        categoryId = categoryId,
                        date = cleanDate,
                        note = cleanNote
                    )
                )
                val toastMsg = when {
                    !paidBySelf -> "${FormatUtils.money(amount)} split across group (paid by ${dbPayer?.name ?: "member"} — your accounts unchanged)"
                    !effectiveAffect -> "${FormatUtils.money(amount)} split across group (your accounts unchanged)"
                    else -> "${FormatUtils.money(amount)} split across group & deducted from account"
                }
                showToast(toastMsg)
            } else {
                val txAccountId = accountId ?: return@launch
                val txAmtPaise = MemberExpenseReportEngine.toMinorUnits(amount)
                dao.insertTransaction(
                    TransactionEntity(
                        type = type,
                        amount = txAmtPaise / 100.0,
                        accountId = txAccountId,
                        toAccountId = if (type == "transfer") toAccountId else null,
                        categoryId = categoryId,
                        personId = personId,
                        party = cleanParty,
                        note = cleanNote,
                        date = cleanDate,
                        beneficiaryMemberId = if (type == "expense") beneficiaryMemberId else null,
                        feeAmount = if (feePaise > 0L) feePaise / 100.0 else 0.0,
                        feeBearer = if (feePaise > 0L) feeBearer else null,
                        linkedNoteId = linkedNoteId,
                        budgetPlanKey = if (type == "expense") budgetPlanKey?.takeIf { it.isNotBlank() } else null
                    )
                )

                if (feePaise > 0L) {
                    val effectiveFeeParty = feePartyName.trim()
                        .ifBlank { cleanParty ?: "" }
                        .ifBlank { "Recoverable Fee" }
                    recordFeeEntryInternal(
                        targetDao = dao,
                        feeAmountPaise = feePaise,
                        feeBearer = feeBearer,
                        accountId = txAccountId,
                        date = cleanDate,
                        feePartyName = effectiveFeeParty,
                        feePersonId = personId,
                        reasonLabel = cleanParty ?: cleanNote ?: type.replaceFirstChar { it.uppercase() },
                        feeKind = "card_fee"
                    )
                }

                // Check if this expense pushes any active budget over 80% or 100%
                if (type == "expense") {
                    checkBudgetThresholdAfterSpend(
                        categoryId = categoryId,
                        addedAmount = amount,
                        date = cleanDate,
                        budgetPlanKey = budgetPlanKey?.takeIf { it.isNotBlank() }
                    )
                } else {
                    val msg = if (type == "income") {
                        "${FormatUtils.money(amount)} income recorded"
                    } else {
                        "${FormatUtils.money(amount)} transferred between accounts"
                    }
                    showToast(msg)
                }
            }
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            onSuccess()
        }
    }

    fun updateTransaction(
        txId: Int,
        type: String,
        amount: Double,
        accountId: Int?,
        toAccountId: Int? = null,
        categoryId: Int? = null,
        personId: Int? = null,
        party: String = "",
        note: String = "",
        date: String = FormatUtils.todayStr(),
        beneficiaryMemberId: Int? = null,
        updateLinkedNote: Boolean = false,
        linkedNoteId: Int? = null,
        updateBudgetPlanKey: Boolean = false,
        budgetPlanKey: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (amount <= 0) {
            showToast("Enter a valid amount", ToastKind.ERROR)
            return
        }
        if (accountId == null || accountId <= 0) {
            showToast("Pick an account", ToastKind.ERROR)
            return
        }
        if (type == "transfer" && (toAccountId == null || toAccountId == accountId)) {
            showToast("Choose a different destination account", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val existing = dao.getTransactionById(txId) ?: return@launch
            val cleanDate = date.ifBlank { existing.date }
            val cleanParty = party.trim().ifBlank { null }?.let { capFirst(it) }
            val cleanNote = note.trim().ifBlank { null }?.let { capFirst(it) }
            val effectiveNoteId = if (updateLinkedNote) linkedNoteId else existing.linkedNoteId
            val effectiveBudgetPlanKey = when {
                type != "expense" -> null
                updateBudgetPlanKey -> budgetPlanKey?.takeIf { it.isNotBlank() }
                else -> existing.budgetPlanKey
            }

            dao.updateTransaction(
                existing.copy(
                    type = type,
                    amount = amount,
                    accountId = accountId,
                    toAccountId = if (type == "transfer") toAccountId else null,
                    categoryId = if (type == "transfer") null else categoryId,
                    personId = if (type == "transfer") null else personId,
                    party = cleanParty,
                    note = cleanNote,
                    date = cleanDate,
                    beneficiaryMemberId = if (type == "expense") beneficiaryMemberId else null,
                    linkedNoteId = effectiveNoteId,
                    budgetPlanKey = effectiveBudgetPlanKey
                )
            )
            refreshSelectedDetailTxNoteLink(txId, effectiveNoteId)
            showToast("Transaction updated")

            // Category Learning Loop: prompt only after real single-transaction edit saves cleanly
            val changedKeyField = existing.type != type ||
                existing.categoryId != (if (type == "transfer") null else categoryId) ||
                existing.toAccountId != (if (type == "transfer") toAccountId else null) ||
                existing.party != cleanParty
            if (changedKeyField) {
                val sourceLabel = cleanParty?.takeIf { it.isNotBlank() } ?: cleanNote?.takeIf { it.isNotBlank() }
                if (sourceLabel != null) {
                    val cleaned = com.example.domain.statement.StatementNarrationCleaner.clean(sourceLabel)
                    val mKey = cleaned.merchantKey.trim().lowercase()
                    val genericKeys = setOf(
                        "cash", "misc", "other", "others", "unknown",
                        "transaction", "expense", "income", "transfer", "payment", "refund", "test"
                    )
                    if (mKey.length >= 3 && mKey !in genericKeys) {
                        val effTo = if (type == "transfer") toAccountId else null
                        val effCat = if (type == "transfer") null else categoryId
                        val store = com.example.domain.statement.MerchantRulesStore(getApplication<Application>())
                        val existingRule = store.findMatchingRule(mKey, cleaned.scrubbedNarration)
                        val alreadyMatchesExact = existingRule != null &&
                            existingRule.txType == type &&
                            existingRule.categoryId == effCat &&
                            existingRule.toAccountId == effTo &&
                            existingRule.feeKind == existing.feeKind
                        if (!alreadyMatchesExact) {
                            _pendingMerchantRuleSuggestion.value = MerchantRuleLearningSuggestion(
                                merchantKey = mKey,
                                displayMerchant = cleaned.displayMerchant.ifBlank { sourceLabel.take(36) },
                                txType = type,
                                categoryId = effCat,
                                toAccountId = effTo,
                                feeKind = existing.feeKind,
                                markRefund = type == "income" && cleanNote?.startsWith("[Refund]", ignoreCase = true) == true
                            )
                        }
                    }
                }
            }

            onSuccess()
        }
    }

    private fun checkBudgetThresholdAfterSpend(
        categoryId: Int?,
        addedAmount: Double,
        date: String,
        budgetPlanKey: String? = null
    ) {
        val state = uiState.value
        val activeBudgets = state.budgets.filter { b ->
            if (date !in b.startDate..b.endDate) return@filter false
            if (budgetPlanKey != null) {
                b.planKey == budgetPlanKey
            } else {
                !com.example.domain.BudgetPlanKeys.isEventBudget(b.entity)
            }
        }
        for (b in activeBudgets) {
            val parentId = state.allCategoriesFlat.find { it.id == categoryId }?.parentId
            val matchesBudget = b.categoryId == null || b.categoryId == categoryId || b.categoryId == parentId ||
                b.items.any { it.subCategoryId == categoryId }
            if (matchesBudget) {
                val projectedSpent = b.spent + addedAmount
                val projectedPct = if (b.amount > 0) (projectedSpent / b.amount) * 100.0 else 0.0
                if (projectedPct > 100.0) {
                    showToast(
                        "⚠️ Over Budget Alert: \"${b.name}\" exceeded by ${FormatUtils.money(projectedSpent - b.amount)}!",
                        ToastKind.WARN
                    )
                    return
                } else if (projectedPct >= 80.0) {
                    showToast(
                        "Budget Warning: \"${b.name}\" is now ${FormatUtils.pct(projectedPct)} used",
                        ToastKind.WARN
                    )
                    return
                }
            }
        }
        showToast("${FormatUtils.money(addedAmount)} expense recorded")
    }

    fun deleteTransaction(id: Int) {
        viewModelScope.launch {
            val tx = dao.getTransactionById(id)
            if (tx?.recurringPaymentId != null) {
                val plan = dao.getRecurringPaymentById(tx.recurringPaymentId)
                if (plan != null) {
                    val newPaidInstallments = (plan.paidInstallments - 1).coerceAtLeast(0)
                    val steppedBack = FormatUtils.stepBackDate(plan.nextDueDate, plan.frequency, plan.intervalCount)
                    val newNextDueDate = when {
                        newPaidInstallments == 0 && !plan.startDate.isNullOrBlank() && tx.date < plan.nextDueDate -> plan.startDate
                        tx.date < steppedBack -> tx.date
                        else -> steppedBack
                    }
                    val shouldReactivate = (plan.status == "completed" || !plan.isActive) &&
                        (plan.totalInstallments == null || newPaidInstallments < plan.totalInstallments)
                    val newStatus = if (shouldReactivate) "active" else plan.status
                    val newIsActive = if (shouldReactivate) true else plan.isActive
                    dao.updateRecurringPayment(
                        plan.copy(
                            paidInstallments = newPaidInstallments,
                            nextDueDate = newNextDueDate,
                            status = newStatus,
                            isActive = newIsActive,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            dao.deleteTransaction(id)
            if (_selectedDetailTx.value?.id == id) {
                _selectedDetailTx.value = null
            }
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            showToast("Transaction deleted")
        }
    }

    fun convertTransactionToSplitExpense(
        txId: Int,
        groupId: Int,
        paidByParticipantId: Int?,
        affectAccountBalance: Boolean = true,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val db = PocketDatabase.getDatabase(getApplication(), _activeProfile.value.dbName)
            val activeDao = db.pocketDao()
            val errorMsg: String? = db.withTransaction {
                val tx = activeDao.getTransactionById(txId)
                    ?: return@withTransaction "Transaction no longer exists"
                if (tx.type != "expense") {
                    return@withTransaction "Only standalone Expense transactions can be converted to Split"
                }
                if (tx.linkedDebtId != null) {
                    return@withTransaction "Linked loan/debt transactions cannot be converted to Split"
                }
                val participants = activeDao.getGroupParticipantsList().filter { it.groupId == groupId }
                if (participants.isEmpty()) {
                    return@withTransaction "Selected split group has no members"
                }
                val selfPart = participants.find { it.isSelf }
                val chosenPayer = participants.find { it.id == paidByParticipantId }
                    ?: selfPart
                    ?: participants.first()
                val isPaidBySelf = chosenPayer.isSelf
                val exactPaise = MemberExpenseReportEngine.toMinorUnits(tx.amount)
                if (exactPaise <= 0L) {
                    return@withTransaction "Transaction amount must be positive"
                }
                val exactAmount = exactPaise / 100.0
                val effectiveAffectAccount = isPaidBySelf && affectAccountBalance
                val resolvedTitle = listOfNotNull(
                    tx.party?.takeIf { it.isNotBlank() },
                    tx.note?.takeIf { it.isNotBlank() }?.take(48)
                ).firstOrNull() ?: "Converted Expense"

                activeDao.insertGroupExpense(
                    GroupExpenseEntity(
                        groupId = groupId,
                        title = capFirst(resolvedTitle),
                        amount = exactAmount,
                        paidByParticipantId = chosenPayer.id,
                        accountId = if (effectiveAffectAccount) tx.accountId else null,
                        categoryId = tx.categoryId,
                        date = tx.date,
                        note = tx.note?.takeIf { it.isNotBlank() },
                        splitMode = "equal",
                        splitSharesJson = null,
                        affectAccountBalance = effectiveAffectAccount
                    )
                )
                activeDao.deleteTransaction(tx.id)
                null
            }
            if (errorMsg != null) {
                showToast(errorMsg, ToastKind.ERROR)
                return@launch
            }
            if (_selectedDetailTx.value?.id == txId) {
                _selectedDetailTx.value = null
            }
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            showToast("Converted to Split Expense")
            onSuccess()
        }
    }

    // ---------------- Auto-Detected SMS / Notification Review Queue & 4-Step Wizard ----------------
    fun openSmsReviewWizard(detected: DetectedPaymentEntity) {
        _processingSmsPayment.value = detected
        loadSmsWizardWorkspace(_activeProfile.value.id)
    }

    fun closeSmsReviewWizard() {
        _processingSmsPayment.value = null
        _smsWizardContext.value = null
    }

    fun loadSmsWizardWorkspace(profileId: String) {
        val targetProfile = profileManager.getProfiles().find { it.id == profileId }
            ?: _activeProfile.value
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val targetDb = PocketDatabase.getDatabase(getApplication(), targetProfile.dbName)
                val targetDao = targetDb.pocketDao()
                PocketDatabase.seedInitialDataIfEmpty(
                    dao = targetDao,
                    isNewProfileDb = targetProfile.id != ProfileMetadata.DEFAULT_ID
                )
                if (targetProfile.isBusinessOrWorkWorkspace()) {
                    PocketDatabase.cleanupUntouchedFamilySeedsForBusiness(getApplication(), targetProfile)
                } else {
                    PocketDatabase.seedDefaultFamilyMembersIfEmpty(targetDao, targetProfile.id)
                }
                _smsWizardContext.value = buildSmsWizardContext(targetProfile, targetDao)
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun buildSmsWizardContext(
        targetProfile: ProfileMetadata,
        targetDao: PocketDao
    ): SmsWizardWorkspaceContext {
        val accounts = targetDao.getAccountsList()
        val cats = targetDao.getCategoriesList()
        val members = targetDao.getFamilyMembersList().filter { it.isActive }
        val debts = FinanceEngine.computeDebts(
            debts = targetDao.getDebtsList(),
            pays = targetDao.getDebtPaymentsList(),
            logs = targetDao.getSmsLogsList(),
            accts = accounts
        ).filter { MemberExpenseReportEngine.toMinorUnits(it.remaining) > 0L }
        return SmsWizardWorkspaceContext(
            profile = targetProfile,
            accounts = accounts,
            categories = FinanceEngine.buildCategoryTree(cats),
            allCategoriesFlat = cats,
            activeMembers = members,
            activeDebts = debts
        )
    }

    fun addMemberForSmsWizardWorkspace(
        profileId: String,
        name: String,
        relationship: String = "Other",
        onCreated: ((Int) -> Unit)? = null
    ) {
        val cleanName = capFirst(name.trim())
        if (cleanName.isBlank()) {
            showToast("Enter a name", ToastKind.ERROR)
            return
        }
        val cleanRel = relationship.trim().ifBlank { "Other" }
        val targetProfile = profileManager.getProfiles().find { it.id == profileId }
            ?: _activeProfile.value
        viewModelScope.launch(Dispatchers.IO) {
            val targetDao = PocketDatabase.getDatabase(getApplication(), targetProfile.dbName).pocketDao()
            val newId = targetDao.insertFamilyMember(
                FamilyMemberEntity(
                    workspaceId = targetProfile.id,
                    name = cleanName,
                    relationship = cleanRel,
                    isActive = true,
                    createdAt = System.currentTimeMillis()
                )
            ).toInt()
            _smsWizardContext.value = buildSmsWizardContext(targetProfile, targetDao)
            withContext(Dispatchers.Main) {
                showToast("$cleanName added to ${targetProfile.name}")
                onCreated?.invoke(newId)
            }
        }
    }

    fun addCategoryForSmsWizardWorkspace(
        profileId: String,
        name: String,
        kind: String,
        parentId: Int? = null,
        onCreated: ((Int) -> Unit)? = null
    ) {
        val cleanName = capFirst(name.trim())
        if (cleanName.isBlank()) {
            showToast("Enter a category name", ToastKind.ERROR)
            return
        }
        val targetProfile = profileManager.getProfiles().find { it.id == profileId }
            ?: _activeProfile.value
        viewModelScope.launch(Dispatchers.IO) {
            val targetDao = PocketDatabase.getDatabase(getApplication(), targetProfile.dbName).pocketDao()
            val existingList = targetDao.getCategoriesList()
            val parent = parentId?.let { pid -> existingList.firstOrNull { it.id == pid } }
            val resolvedKind = parent?.kind ?: if (kind.equals("income", ignoreCase = true)) "income" else "expense"
            val duplicate = existingList.firstOrNull {
                it.parentId == parentId &&
                    it.kind.equals(resolvedKind, ignoreCase = true) &&
                    it.name.trim().equals(cleanName, ignoreCase = true)
            }
            val resultId = if (duplicate != null) {
                duplicate.id
            } else {
                val maxOrder = existingList.maxOfOrNull { it.sortOrder } ?: 0
                val defaultColor = parent?.color ?: if (resolvedKind == "income") "#0B6B54" else "#2563EB"
                val defaultIcon = parent?.icon ?: if (resolvedKind == "income") "wallet" else "tag"
                targetDao.insertCategory(
                    CategoryEntity(
                        name = cleanName,
                        kind = resolvedKind,
                        parentId = parentId,
                        color = defaultColor,
                        icon = defaultIcon,
                        sortOrder = maxOrder + 1
                    )
                ).toInt()
            }
            _smsWizardContext.value = buildSmsWizardContext(targetProfile, targetDao)
            withContext(Dispatchers.Main) {
                val toastText = if (duplicate != null) {
                    "Selected existing category '${duplicate.name}'"
                } else if (parentId != null) {
                    "Sub-category '$cleanName' added to ${targetProfile.name}"
                } else {
                    "Category '$cleanName' added to ${targetProfile.name}"
                }
                showToast(toastText)
                onCreated?.invoke(resultId)
            }
        }
    }

    fun processPendingSmsTransaction(
        detected: DetectedPaymentEntity,
        targetProfileId: String,
        type: String,
        accountId: Int,
        categoryId: Int?,
        beneficiaryMemberId: Int?,
        note: String,
        date: String = detected.date,
        feeAmount: Double = 0.0,
        feeBearer: String = "self",
        feePartyName: String = ""
    ) {
        val amountPaise = MemberExpenseReportEngine.toMinorUnits(detected.amount)
        val feePaise = MemberExpenseReportEngine.toMinorUnits(feeAmount)
        if (amountPaise <= 0L) {
            showToast("Invalid SMS transaction amount", ToastKind.ERROR)
            return
        }
        val exactAmount = amountPaise / 100.0
        val cleanType = if (type.equals("income", ignoreCase = true)) "income" else "expense"
        val targetProfile = profileManager.getProfiles().find { it.id == targetProfileId }
            ?: _activeProfile.value
        val cleanNote = note.trim().ifBlank {
            detected.partyOrMerchant.ifBlank { detected.senderOrApp }
        }
        val cleanDate = date.trim().ifBlank { FormatUtils.todayStr() }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val targetDao = PocketDatabase.getDatabase(getApplication(), targetProfile.dbName).pocketDao()
                targetDao.insertTransaction(
                    TransactionEntity(
                        type = cleanType,
                        amount = exactAmount,
                        accountId = accountId,
                        categoryId = categoryId,
                        party = detected.partyOrMerchant.ifBlank { detected.senderOrApp },
                        note = cleanNote,
                        date = cleanDate,
                        beneficiaryMemberId = if (cleanType == "expense") beneficiaryMemberId else null,
                        feeAmount = if (feePaise > 0L) feePaise / 100.0 else 0.0,
                        feeBearer = if (feePaise > 0L) feeBearer else null
                    )
                )
                if (feePaise > 0L) {
                    recordFeeEntryInternal(
                        targetDao = targetDao,
                        feeAmountPaise = feePaise,
                        feeBearer = feeBearer,
                        accountId = accountId,
                        date = cleanDate,
                        feePartyName = feePartyName.ifBlank { detected.partyOrMerchant },
                        feePersonId = null,
                        reasonLabel = cleanNote,
                        feeKind = "card_fee"
                    )
                }
                // Remove from active queue permanently without duplicating
                dao.updateDetectedPayment(detected.copy(isImported = true))
                PocketWidgetUpdater.refreshAllWidgets(getApplication())
                if (targetProfile.id == _activeProfile.value.id) {
                    onLocalDatabaseMutated(targetProfile.id)
                } else {
                    DriveSyncPrefs.setLocalLastModified(getApplication(), targetProfile.id, System.currentTimeMillis())
                }
                withContext(Dispatchers.Main) {
                    _processingSmsPayment.value = null
                    _smsWizardContext.value = null
                    showToast(
                        "Saved ${MemberExpenseReportEngine.formatMinorUnits(amountPaise)} to ${targetProfile.name}!",
                        ToastKind.SUCCESS
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast("Failed to save SMS transaction: ${e.localizedMessage ?: "Error"}", ToastKind.ERROR)
                }
            }
        }
    }

    fun processPendingSmsAsDebt(
        detected: DetectedPaymentEntity,
        targetProfileId: String,
        debtAction: String, // "new_receivable", "new_payable", "repay_existing"
        accountId: Int,
        existingDebtId: Int?,
        partyName: String,
        phone: String,
        reason: String,
        dueDate: String?,
        date: String = detected.date
    ) {
        val amountPaise = MemberExpenseReportEngine.toMinorUnits(detected.amount)
        if (amountPaise <= 0L) {
            showToast("Invalid SMS transaction amount", ToastKind.ERROR)
            return
        }
        val exactAmount = amountPaise / 100.0
        val targetProfile = profileManager.getProfiles().find { it.id == targetProfileId }
            ?: _activeProfile.value
        val cleanDate = date.trim().ifBlank { FormatUtils.todayStr() }
        val cleanReason = reason.trim().ifBlank { null }?.let { capFirst(it) }
        val cleanPhone = phone.trim().ifBlank { null }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val targetDao = PocketDatabase.getDatabase(getApplication(), targetProfile.dbName).pocketDao()
                val formattedAmt = MemberExpenseReportEngine.formatMinorUnits(amountPaise)
                val toastMsg: String

                if (debtAction == "repay_existing" && existingDebtId != null) {
                    val debt = targetDao.getDebtById(existingDebtId)
                        ?: throw IllegalStateException("Selected open debt was not found")
                    targetDao.insertDebtPayment(
                        DebtPaymentEntity(
                            debtId = debt.id,
                            amount = exactAmount,
                            method = "bank",
                            accountId = accountId,
                            date = cleanDate,
                            note = cleanReason ?: "SMS payment · ${detected.senderOrApp}"
                        )
                    )
                    val totalPaidPaise = targetDao.getPaymentsByDebt(debt.id)
                        .sumOf { MemberExpenseReportEngine.toMinorUnits(it.amount) }
                    val debtTotalPaise = MemberExpenseReportEngine.toMinorUnits(debt.amount)
                    val newStatus = when {
                        totalPaidPaise >= debtTotalPaise -> "paid"
                        totalPaidPaise > 0L -> "partial"
                        else -> "open"
                    }
                    if (debt.status != newStatus) {
                        targetDao.updateDebt(debt.copy(status = newStatus))
                    }
                    toastMsg = "Recorded $formattedAmt repayment for ${debt.partyName}!"
                } else {
                    val cleanParty = capFirst(partyName.trim().ifBlank {
                        detected.partyOrMerchant.ifBlank { "Contact" }
                    })
                    val kind = if (debtAction == "new_payable") "payable" else "receivable"
                    val cleanDue = dueDate?.trim()?.takeIf { it.isNotBlank() }
                    targetDao.insertDebt(
                        DebtEntity(
                            partyName = cleanParty,
                            personId = null,
                            phone = cleanPhone,
                            kind = kind,
                            amount = exactAmount,
                            accountId = accountId,
                            reason = cleanReason ?: "From SMS · ${detected.senderOrApp}",
                            dueDate = cleanDue,
                            status = "open",
                            alertEnabled = true,
                            alertDaysBefore = 3,
                            affectAccountBalance = true
                        )
                    )
                    val kindLabel = if (kind == "payable") "payable debt" else "receivable"
                    toastMsg = "Saved $formattedAmt $kindLabel ($cleanParty) to Debts & Dues!"
                }

                dao.updateDetectedPayment(detected.copy(isImported = true))
                PocketWidgetUpdater.refreshAllWidgets(getApplication())
                if (targetProfile.id == _activeProfile.value.id) {
                    onLocalDatabaseMutated(targetProfile.id)
                } else {
                    DriveSyncPrefs.setLocalLastModified(getApplication(), targetProfile.id, System.currentTimeMillis())
                }
                withContext(Dispatchers.Main) {
                    _processingSmsPayment.value = null
                    _smsWizardContext.value = null
                    showToast(toastMsg, ToastKind.SUCCESS)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast("Failed to save debt entry: ${e.localizedMessage ?: "Error"}", ToastKind.ERROR)
                }
            }
        }
    }

    fun processPendingSmsAsTransfer(
        detected: DetectedPaymentEntity,
        targetProfileId: String,
        fromAccountId: Int,
        toAccountId: Int,
        note: String,
        date: String = detected.date
    ) {
        val amountPaise = MemberExpenseReportEngine.toMinorUnits(detected.amount)
        if (amountPaise <= 0L) {
            showToast("Invalid SMS transaction amount", ToastKind.ERROR)
            return
        }
        if (fromAccountId == toAccountId) {
            showToast("From Account and To Account must be different", ToastKind.ERROR)
            return
        }
        val exactAmount = amountPaise / 100.0
        val targetProfile = profileManager.getProfiles().find { it.id == targetProfileId }
            ?: _activeProfile.value
        val cleanDate = date.trim().ifBlank { FormatUtils.todayStr() }
        val cleanNote = note.trim().ifBlank {
            "Self transfer · ${detected.senderOrApp}"
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val targetDao = PocketDatabase.getDatabase(getApplication(), targetProfile.dbName).pocketDao()
                targetDao.insertTransaction(
                    TransactionEntity(
                        type = "transfer",
                        amount = exactAmount,
                        accountId = fromAccountId,
                        toAccountId = toAccountId,
                        categoryId = null,
                        party = detected.partyOrMerchant.ifBlank { "Self Transfer" },
                        note = cleanNote,
                        date = cleanDate,
                        beneficiaryMemberId = null
                    )
                )
                dao.updateDetectedPayment(detected.copy(isImported = true))
                PocketWidgetUpdater.refreshAllWidgets(getApplication())
                if (targetProfile.id == _activeProfile.value.id) {
                    onLocalDatabaseMutated(targetProfile.id)
                } else {
                    DriveSyncPrefs.setLocalLastModified(getApplication(), targetProfile.id, System.currentTimeMillis())
                }
                withContext(Dispatchers.Main) {
                    _processingSmsPayment.value = null
                    _smsWizardContext.value = null
                    showToast(
                        "Saved ${MemberExpenseReportEngine.formatMinorUnits(amountPaise)} self transfer to ${targetProfile.name}!",
                        ToastKind.SUCCESS
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast("Failed to save transfer: ${e.localizedMessage ?: "Error"}", ToastKind.ERROR)
                }
            }
        }
    }

    fun confirmDetectedPayment(
        detected: DetectedPaymentEntity,
        accountId: Int,
        categoryId: Int? = null
    ) {
        // Redirect any legacy call into the guided 4-step review wizard so nothing is saved blindly
        openSmsReviewWizard(detected)
    }

    fun declineDetectedPayment(detected: DetectedPaymentEntity) {
        viewModelScope.launch {
            dao.updateDetectedPayment(detected.copy(isDismissed = true))
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            if (_processingSmsPayment.value?.id == detected.id) {
                _processingSmsPayment.value = null
                _smsWizardContext.value = null
            }
            showToast("SMS declined and removed from review queue", ToastKind.INFO)
        }
    }

    fun dismissDetectedPayment(detected: DetectedPaymentEntity) {
        declineDetectedPayment(detected)
    }

    fun simulateOrParseSmsToQueue(rawSms: String, sender: String = "Bank SMS") {
        val parsed = SmartSmsParser.parsePaymentText(rawSms, sender)
        if (parsed == null) {
            showToast("Could not detect a valid amount and debit/credit keyword in this text", ToastKind.ERROR)
            return
        }
        val exactPaise = MemberExpenseReportEngine.toMinorUnits(parsed.amount)
        if (exactPaise <= 0L) {
            showToast("Could not detect a valid amount in this text", ToastKind.ERROR)
            return
        }
        val friendlySender = SmartSmsParser.resolveFriendlySender(sender)
        val today = FormatUtils.todayStr()
        viewModelScope.launch {
            val existing = dao.getDetectedPaymentsList()
            val duplicate = existing.any { row ->
                !row.isDismissed &&
                    !row.isImported &&
                    row.date == today &&
                    MemberExpenseReportEngine.toMinorUnits(row.amount) == exactPaise &&
                    row.rawMessage.equals(parsed.rawText, ignoreCase = true)
            }
            if (duplicate) {
                showToast("This SMS is already waiting in the Pending SMS Review Queue", ToastKind.INFO)
                return@launch
            }
            val insertedId = dao.insertDetectedPayment(
                DetectedPaymentEntity(
                    senderOrApp = friendlySender,
                    rawMessage = parsed.rawText,
                    detectedType = parsed.type,
                    amount = exactPaise / 100.0,
                    partyOrMerchant = parsed.partyOrMerchant,
                    accountHint = parsed.accountHint,
                    date = today,
                    isImported = false,
                    isDismissed = false,
                    receivedAt = System.currentTimeMillis()
                )
            ).toInt()
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            PocketNotificationManager.showDetectedSmsNotification(
                context = getApplication(),
                detectedId = insertedId,
                senderOrApp = friendlySender,
                partyOrMerchant = parsed.partyOrMerchant,
                amountPaise = exactPaise,
                detectedType = parsed.type,
                rawMessage = parsed.rawText
            )
            showToast("Queued ${MemberExpenseReportEngine.formatMinorUnits(exactPaise)} for review — tap Approve & Process to save!")
        }
    }

    // ---------------- Checklists Mutations ----------------
    fun saveChecklist(
        editId: Int?,
        title: String,
        category: String,
        color: String,
        icon: String,
        trackCost: Boolean
    ) {
        if (title.isBlank()) {
            showToast("Enter a checklist title", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            if (editId != null) {
                val existing = uiState.value.checklists.find { it.id == editId }?.entity
                dao.updateChecklist(
                    ChecklistEntity(
                        id = editId,
                        title = capFirst(title),
                        category = category,
                        color = color,
                        icon = icon,
                        trackCost = trackCost,
                        isArchived = existing?.isArchived ?: false,
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                showToast("Checklist updated")
                PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
            } else {
                dao.insertChecklist(
                    ChecklistEntity(
                        title = capFirst(title),
                        category = category,
                        color = color,
                        icon = icon,
                        trackCost = trackCost
                    )
                )
                showToast("New checklist created")
                PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
            }
        }
    }

    fun consumePendingOpenChecklistId() {
        _pendingOpenChecklistId.value = null
    }

    fun togglePinChecklistToWidget(checklistId: Int, checklistTitle: String) {
        val app = getApplication<Application>()
        val dbName = _activeProfile.value.dbName
        val currentPinned = _pinnedWidgetChecklistId.value
        val nextPinned = if (currentPinned == checklistId) null else checklistId
        ChecklistWidgetPrefs.setPinnedChecklistId(app, dbName, nextPinned)
        _pinnedWidgetChecklistId.value = nextPinned
        PocketWidgetUpdater.refreshChecklistWidgets(app)
        if (nextPinned != null) {
            showToast(app.getString(R.string.checklist_widget_pinned_toast, checklistTitle))
        } else {
            showToast(app.getString(R.string.checklist_widget_unpinned_toast), ToastKind.INFO)
        }
    }

    fun deleteChecklist(id: Int) {
        viewModelScope.launch {
            dao.deleteItemsByChecklist(id)
            dao.deleteChecklist(id)
            val app = getApplication<Application>()
            if (_pinnedWidgetChecklistId.value == id) {
                ChecklistWidgetPrefs.setPinnedChecklistId(app, _activeProfile.value.dbName, null)
                _pinnedWidgetChecklistId.value = null
            }
            PocketWidgetUpdater.refreshChecklistWidgets(app)
            showToast("Checklist deleted")
        }
    }

    fun addChecklistItem(
        checklistId: Int,
        title: String,
        quantity: String,
        estimatedCost: Double
    ) {
        if (title.isBlank()) {
            showToast("Enter an item name", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            dao.insertChecklistItem(
                ChecklistItemEntity(
                    checklistId = checklistId,
                    title = capFirst(title),
                    quantity = quantity.trim(),
                    estimatedCost = max(0.0, estimatedCost)
                )
            )
            dao.getChecklistById(checklistId)?.let { parent ->
                dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
            }
            PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
        }
    }

    fun updateChecklistItem(
        itemId: Int,
        title: String,
        quantity: String,
        estimatedCostPaise: Long,
        onSuccess: () -> Unit = {}
    ) {
        if (title.isBlank()) {
            showToast(getApplication<Application>().getString(R.string.checklist_edit_item_name_err), ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val existing = dao.getChecklistItemById(itemId) ?: return@launch
            val safePaise = estimatedCostPaise.coerceAtLeast(0L)
            dao.updateChecklistItem(
                existing.copy(
                    title = capFirst(title),
                    quantity = quantity.trim(),
                    estimatedCost = FinanceEngine.fromPaise(safePaise)
                )
            )
            dao.getChecklistById(existing.checklistId)?.let { parent ->
                dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
            }
            PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
            showToast(getApplication<Application>().getString(R.string.checklist_toast_item_updated))
            onSuccess()
        }
    }

    fun toggleChecklistItem(item: ChecklistItemEntity) {
        viewModelScope.launch {
            dao.updateChecklistItem(item.copy(isChecked = !item.isChecked))
            dao.getChecklistById(item.checklistId)?.let { parent ->
                dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
            }
            PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
        }
    }

    fun deleteChecklistItem(itemId: Int) {
        viewModelScope.launch {
            val existing = dao.getChecklistItemById(itemId)
            dao.deleteChecklistItem(itemId)
            if (existing != null) {
                dao.getChecklistById(existing.checklistId)?.let { parent ->
                    dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                }
            }
            PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
        }
    }

    fun convertChecklistToExpense(
        checklist: ChecklistDetail,
        accountId: Int,
        categoryId: Int?,
        overrideAmount: Double? = null
    ) {
        val defaultPaise = if (FinanceEngine.toPaise(checklist.checkedCost) > 0L) {
            FinanceEngine.toPaise(checklist.checkedCost)
        } else {
            FinanceEngine.toPaise(checklist.totalEstimatedCost)
        }
        val finalPaise = overrideAmount?.let { FinanceEngine.toPaise(it) } ?: defaultPaise
        if (finalPaise <= 0L) {
            showToast("Add item prices first to record as an expense", ToastKind.WARN)
            return
        }
        addTransaction(
            type = "expense",
            amount = FinanceEngine.fromPaise(finalPaise),
            accountId = accountId,
            categoryId = categoryId,
            party = checklist.title,
            note = "Checklist items (${checklist.checkedCount}/${checklist.totalCount} checked)"
        )
    }

    fun importAiChecklists(
        selected: List<ParsedImportChecklist>,
        onComplete: (List<Int>) -> Unit = {}
    ) {
        if (selected.isEmpty()) {
            onComplete(emptyList())
            return
        }
        viewModelScope.launch {
            val insertedIds = mutableListOf<Int>()
            val now = System.currentTimeMillis()
            val db = activeDatabaseInternal()
            val targetDao = db.pocketDao()
            db.withTransaction {
                selected.forEach { parsed ->
                    val newId = targetDao.insertChecklist(
                        ChecklistEntity(
                            id = 0,
                            title = capFirst(parsed.title),
                            category = parsed.category,
                            color = parsed.color,
                            icon = parsed.icon,
                            trackCost = parsed.trackCost,
                            isArchived = false,
                            createdAt = now,
                            updatedAt = now
                        )
                    ).toInt()
                    insertedIds.add(newId)
                    if (parsed.items.isNotEmpty()) {
                        val entities = parsed.items.mapIndexed { index, item ->
                            ChecklistItemEntity(
                                id = 0,
                                checklistId = newId,
                                title = capFirst(item.title),
                                quantity = item.quantity,
                                estimatedCost = item.estimatedCost.coerceAtLeast(0.0),
                                isChecked = item.isChecked,
                                sortOrder = index,
                                createdAt = now
                            )
                        }
                        targetDao.insertChecklistItems(entities)
                    }
                }
            }
            PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
            onComplete(insertedIds)
        }
    }

    fun deleteChecklistsByIds(
        ids: List<Int>,
        onComplete: () -> Unit = {}
    ) {
        if (ids.isEmpty()) {
            onComplete()
            return
        }
        viewModelScope.launch {
            val db = activeDatabaseInternal()
            val targetDao = db.pocketDao()
            db.withTransaction {
                ids.forEach { id ->
                    targetDao.deleteItemsByChecklist(id)
                    targetDao.deleteChecklist(id)
                }
            }
            PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
            showToast(getApplication<Application>().getString(R.string.ai_import_undone_toast))
            onComplete()
        }
    }

    fun importAiBatch(
        payload: SelectedAiImportPayload,
        onComplete: (ImportedBatchIds) -> Unit = {}
    ) {
        if (
            payload.checklists.isEmpty() &&
            payload.transactions.isEmpty() &&
            payload.notes.isEmpty() &&
            payload.reminders.isEmpty() &&
            payload.budgetPlans.isEmpty() &&
            payload.debts.isEmpty()
        ) {
            onComplete(ImportedBatchIds())
            return
        }
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            val checklistIds = mutableListOf<Int>()
            val transactionIds = mutableListOf<Int>()
            val noteIds = mutableListOf<Int>()
            val reminderIds = mutableListOf<Int>()
            val budgetIds = mutableListOf<Int>()
            val createdTemplateIds = mutableListOf<Int>()
            val debtIds = mutableListOf<Int>()
            val createdPersonIds = mutableListOf<Int>()
            val scheduledReminders = mutableListOf<ReminderEntity>()
            val now = System.currentTimeMillis()
            val db = activeDatabaseInternal()
            val targetDao = db.pocketDao()
            val tplDao = db.templateAndInvestmentDao()

            db.withTransaction {
                payload.checklists.forEach { parsed ->
                    val newId = targetDao.insertChecklist(
                        ChecklistEntity(
                            id = 0,
                            title = capFirst(parsed.title),
                            category = parsed.category,
                            color = parsed.color,
                            icon = parsed.icon,
                            trackCost = parsed.trackCost,
                            isArchived = false,
                            createdAt = now,
                            updatedAt = now
                        )
                    ).toInt()
                    checklistIds.add(newId)
                    if (parsed.items.isNotEmpty()) {
                        val entities = parsed.items.mapIndexed { index, item ->
                            ChecklistItemEntity(
                                id = 0,
                                checklistId = newId,
                                title = capFirst(item.title),
                                quantity = item.quantity,
                                estimatedCost = item.estimatedCost.coerceAtLeast(0.0),
                                isChecked = item.isChecked,
                                sortOrder = index,
                                createdAt = now
                            )
                        }
                        targetDao.insertChecklistItems(entities)
                    }
                }

                payload.transactions.forEach { tx ->
                    val accId = tx.resolvedAccountId ?: return@forEach
                    val isTransfer = tx.type == "transfer"
                    val destId = if (isTransfer) tx.resolvedToAccountId else null
                    if (isTransfer && (destId == null || destId == accId)) return@forEach
                    if (tx.amountPaise <= 0L) return@forEach
                    val newTxId = targetDao.insertTransaction(
                        TransactionEntity(
                            id = 0,
                            type = tx.type,
                            amount = tx.amount,
                            accountId = accId,
                            toAccountId = destId,
                            categoryId = if (isTransfer) null else tx.resolvedCategoryId,
                            party = tx.party?.trim()?.ifBlank { null },
                            note = tx.note?.trim()?.ifBlank { null },
                            date = tx.date,
                            createdAt = now,
                            budgetPlanKey = null
                        )
                    ).toInt()
                    transactionIds.add(newTxId)
                }

                payload.notes.forEach { note ->
                    val cleanTags = note.tagsCsv
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(20)
                        .joinToString(",")
                    val newNoteId = targetDao.insertNote(
                        NoteEntity(
                            id = 0,
                            title = note.title.trim().ifBlank { "Untitled note" }.let { capFirst(it) },
                            content = note.content.let { if (it.isNotBlank()) capFirst(it) else it },
                            tagsCsv = cleanTags,
                            color = note.color.ifBlank { "#ffffff" },
                            isPinned = note.isPinned,
                            isArchived = false,
                            createdAt = now,
                            updatedAt = now
                        )
                    ).toInt()
                    noteIds.add(newNoteId)
                }

                payload.reminders.forEach { rem ->
                    val draft = ReminderEntity(
                        id = 0,
                        title = capFirst(rem.title),
                        description = rem.description?.trim()?.ifBlank { null }?.let { capFirst(it) },
                        remindAt = rem.remindAt,
                        recurrence = rem.recurrence,
                        intervalCount = max(1, rem.intervalCount),
                        advanceMinutes = max(0, rem.advanceMinutes),
                        isDone = false,
                        createdAt = now,
                        updatedAt = now
                    )
                    val newRemId = targetDao.insertReminder(draft).toInt()
                    reminderIds.add(newRemId)
                    scheduledReminders.add(draft.copy(id = newRemId))
                }

                // 5. Budget Plans / Event Plans
                payload.budgetPlans.forEach { plan ->
                    val validCats = plan.categories.filter { it.amountPaise > 0L }
                    if (validCats.isEmpty()) return@forEach
                    val iconKey = plan.iconKey?.ifBlank { null }
                        ?: if (plan.period == "event") "event" else "folder"
                    val templateId: Int? = if (plan.shouldGroupWithTemplate) {
                        val newTplId = tplDao.insertBudgetTemplate(
                            BudgetTemplateEntity(
                                id = 0,
                                name = capFirst(plan.name),
                                iconKey = iconKey,
                                period = plan.period,
                                isDefault = false,
                                note = plan.note?.trim()?.ifBlank { null },
                                createdAt = now
                            )
                        ).toInt()
                        createdTemplateIds.add(newTplId)
                        val seenCatIds = mutableSetOf<Int>()
                        val tplItems = validCats.mapNotNull { cat ->
                            val cid = cat.resolvedCategoryId ?: return@mapNotNull null
                            if (!seenCatIds.add(cid)) return@mapNotNull null
                            BudgetTemplateItemEntity(
                                id = 0,
                                templateId = newTplId,
                                categoryId = cid,
                                defaultAmountPaise = cat.amountPaise,
                                sortOrder = seenCatIds.size - 1
                            )
                        }
                        if (tplItems.isNotEmpty()) {
                            tplDao.insertBudgetTemplateItems(tplItems)
                        }
                        newTplId
                    } else {
                        null
                    }

                    validCats.forEachIndexed { idx, cat ->
                        val rowName = if (templateId != null) {
                            capFirst(cat.categoryNameHint.ifBlank { plan.name })
                        } else {
                            capFirst(plan.name)
                        }
                        val newBudgetId = targetDao.insertBudget(
                            BudgetEntity(
                                id = 0,
                                name = rowName,
                                period = plan.period,
                                categoryId = cat.resolvedCategoryId,
                                amount = budgetPaiseToExactDouble(cat.amountPaise),
                                startDate = plan.startDate,
                                endDate = plan.endDate,
                                note = cat.note?.trim()?.ifBlank { null } ?: plan.note?.trim()?.ifBlank { null },
                                isLocked = false,
                                createdAt = now + idx,
                                iconKey = iconKey,
                                templateId = templateId
                            )
                        ).toInt()
                        budgetIds.add(newBudgetId)
                        if (cat.items.isNotEmpty()) {
                            val subItems = cat.items.map { item ->
                                BudgetItemEntity(
                                    id = 0,
                                    budgetId = newBudgetId,
                                    subCategoryId = null,
                                    label = capFirst(item.label),
                                    planned = budgetPaiseToExactDouble(item.plannedPaise),
                                    note = item.note?.trim()?.ifBlank { null }
                                )
                            }
                            targetDao.insertBudgetItems(subItems)
                        }
                    }
                }

                // 6. Borrow / Lend (Debts) with shared contact deduplication
                if (payload.debts.isNotEmpty()) {
                    val personIdByNormName = targetDao.getPeopleList()
                        .associate { AiImportDuplicateDetector.normalizeText(it.name) to it.id }
                        .toMutableMap()

                    payload.debts.forEach { debt ->
                        if (debt.amountPaise <= 0L) return@forEach
                        if (debt.affectAccountBalance && debt.resolvedAccountId == null) return@forEach

                        val normName = AiImportDuplicateDetector.normalizeText(debt.partyName)
                        val resolvedPersonId = debt.matchedPersonId
                            ?: personIdByNormName[normName]
                            ?: run {
                                val newPid = targetDao.insertPerson(
                                    PersonEntity(
                                        id = 0,
                                        name = capFirst(debt.partyName),
                                        kind = "person",
                                        phone = debt.phone?.trim()?.ifBlank { null },
                                        createdAt = now,
                                        updatedAt = now
                                    )
                                ).toInt()
                                createdPersonIds.add(newPid)
                                personIdByNormName[normName] = newPid
                                newPid
                            }

                        val effectiveAccId = if (debt.affectAccountBalance) debt.resolvedAccountId else null
                        val newDebtId = targetDao.insertDebt(
                            DebtEntity(
                                id = 0,
                                partyName = capFirst(debt.partyName),
                                personId = resolvedPersonId,
                                phone = debt.phone?.trim()?.ifBlank { null },
                                kind = debt.kind,
                                amount = FinanceEngine.fromPaise(debt.amountPaise),
                                accountId = effectiveAccId,
                                reason = debt.reason?.trim()?.ifBlank { null }?.let { capFirst(it) },
                                dueDate = debt.dueDate,
                                status = "open",
                                alertEnabled = debt.dueDate != null,
                                alertDaysBefore = 3,
                                createdAt = now,
                                affectAccountBalance = debt.affectAccountBalance,
                                hasInterest = debt.hasInterest,
                                lenderType = if (debt.hasInterest) debt.lenderType else null,
                                interestRate = if (debt.hasInterest) debt.interestRate else 0.0,
                                ratePeriod = debt.ratePeriod,
                                interestMethod = debt.interestMethod,
                                durationMonths = if (debt.hasInterest) debt.durationMonths else null,
                                isMediatorLoan = false,
                                linkedDebtId = null,
                                borrowerName = null
                            )
                        ).toInt()
                        debtIds.add(newDebtId)
                    }
                }
            }

            if (checklistIds.isNotEmpty()) {
                PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
            }
            if (transactionIds.isNotEmpty() || budgetIds.isNotEmpty() || debtIds.isNotEmpty()) {
                PocketWidgetUpdater.refreshAllWidgets(getApplication())
            }
            scheduledReminders.forEach { reminder ->
                PocketNotificationManager.scheduleReminder(getApplication(), reminder, workspaceName)
            }
            onComplete(
                ImportedBatchIds(
                    checklistIds = checklistIds,
                    transactionIds = transactionIds,
                    noteIds = noteIds,
                    reminderIds = reminderIds,
                    budgetIds = budgetIds,
                    createdTemplateIds = createdTemplateIds,
                    debtIds = debtIds,
                    createdPersonIds = createdPersonIds
                )
            )
        }
    }

    fun undoAiImportBatch(
        batchIds: ImportedBatchIds,
        onComplete: () -> Unit = {}
    ) {
        if (batchIds.isEmpty) {
            onComplete()
            return
        }
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            val db = activeDatabaseInternal()
            val targetDao = db.pocketDao()
            val tplDao = db.templateAndInvestmentDao()
            db.withTransaction {
                batchIds.checklistIds.forEach { id ->
                    targetDao.deleteItemsByChecklist(id)
                    targetDao.deleteChecklist(id)
                }
                batchIds.transactionIds.forEach { id ->
                    targetDao.deleteTransaction(id)
                }
                batchIds.noteIds.forEach { id ->
                    targetDao.clearTransactionLinkedNoteId(id)
                    targetDao.deleteNote(id)
                }
                batchIds.reminderIds.forEach { id ->
                    targetDao.deleteReminder(id)
                }
                batchIds.budgetIds.forEach { budgetId ->
                    targetDao.deleteBudgetItemsByBudget(budgetId)
                    targetDao.deleteBudget(budgetId)
                }
                batchIds.createdTemplateIds.forEach { templateId ->
                    if (targetDao.countBudgetsByTemplateId(templateId) == 0) {
                        tplDao.deleteBudgetItemsByTemplate(templateId)
                        tplDao.deleteBudgetTemplate(templateId)
                    }
                }
                batchIds.debtIds.forEach { debtId ->
                    targetDao.deletePaymentsByDebt(debtId)
                    targetDao.deleteSmsByDebt(debtId)
                    targetDao.deleteDebt(debtId)
                }
                batchIds.createdPersonIds.forEach { personId ->
                    if (targetDao.countDebtsByPersonId(personId) == 0 &&
                        targetDao.countTransactionsByPersonId(personId) == 0
                    ) {
                        targetDao.deletePerson(personId)
                    }
                }
            }
            if (batchIds.checklistIds.isNotEmpty()) {
                PocketWidgetUpdater.refreshChecklistWidgets(getApplication())
            }
            if (batchIds.transactionIds.isNotEmpty() || batchIds.budgetIds.isNotEmpty() || batchIds.debtIds.isNotEmpty()) {
                PocketWidgetUpdater.refreshAllWidgets(getApplication())
            }
            batchIds.reminderIds.forEach { id ->
                PocketNotificationManager.cancelReminder(getApplication(), id, workspaceName)
            }
            showToast(getApplication<Application>().getString(R.string.ai_import_undone_toast))
            onComplete()
        }
    }

    fun importStatementBatch(
        rows: List<com.example.domain.statement.StatementDraftRow>,
        optionalDueReminder: Pair<String, String>? = null, // title to remindAt (YYYY-MM-DDTHH:mm)
        onComplete: (com.example.domain.statement.ImportedStatementBatchIds) -> Unit = {}
    ) {
        val toInsert = rows.filter {
            it.selected && it.inferredKind != com.example.domain.statement.StatementRowKind.NON_TRANSACTION_SUMMARY
        }
        if (toInsert.isEmpty() && optionalDueReminder == null) {
            onComplete(com.example.domain.statement.ImportedStatementBatchIds())
            return
        }
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            val db = activeDatabaseInternal()
            val targetDao = db.pocketDao()
            val transactionIds = mutableListOf<Int>()
            val reminderIds = mutableListOf<Int>()
            var scheduledReminder: ReminderEntity? = null
            val validAccountIds = targetDao.getAccountsList().map { it.id }.toSet()
            val now = System.currentTimeMillis()

            db.withTransaction {
                toInsert.forEach { row ->
                    if (row.amountPaise <= 0L) return@forEach
                    if (row.sourceAccountId !in validAccountIds) return@forEach
                    val isTransfer = row.txType == "transfer"
                    val destId = if (isTransfer) row.toAccountId else null
                    if (isTransfer && (destId == null || destId == row.sourceAccountId || destId !in validAccountIds)) {
                        return@forEach
                    }
                    val newTxId = targetDao.insertTransaction(
                        TransactionEntity(
                            id = 0,
                            type = row.txType,
                            amount = FinanceEngine.fromPaise(row.amountPaise),
                            accountId = row.sourceAccountId,
                            toAccountId = destId,
                            categoryId = if (isTransfer) null else row.categoryId,
                            party = row.displayMerchant.trim().ifBlank { null },
                            note = row.note.trim().ifBlank { null },
                            date = row.date,
                            createdAt = now,
                            feeKind = row.feeKind,
                            budgetPlanKey = null
                        )
                    ).toInt()
                    transactionIds.add(newTxId)
                }

                if (optionalDueReminder != null) {
                    val (title, remindAt) = optionalDueReminder
                    if (title.isNotBlank() && remindAt.isNotBlank()) {
                        val draft = ReminderEntity(
                            title = capFirst(title.trim()),
                            remindAt = remindAt.trim(),
                            recurrence = "none",
                            intervalCount = 1,
                            advanceMinutes = 0,
                            updatedAt = now
                        )
                        val newRemId = targetDao.insertReminder(draft).toInt()
                        reminderIds.add(newRemId)
                        scheduledReminder = draft.copy(id = newRemId)
                    }
                }
            }

            if (transactionIds.isNotEmpty()) {
                PocketWidgetUpdater.refreshAllWidgets(getApplication())
            }
            scheduledReminder?.let { reminder ->
                PocketNotificationManager.scheduleReminder(getApplication(), reminder, workspaceName)
            }
            onComplete(
                com.example.domain.statement.ImportedStatementBatchIds(
                    transactionIds = transactionIds,
                    reminderIds = reminderIds
                )
            )
        }
    }

    fun undoStatementImportBatch(
        ids: com.example.domain.statement.ImportedStatementBatchIds,
        onComplete: () -> Unit = {}
    ) {
        if (ids.isEmpty) {
            onComplete()
            return
        }
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            val db = activeDatabaseInternal()
            val targetDao = db.pocketDao()
            db.withTransaction {
                ids.transactionIds.forEach { txId ->
                    targetDao.deleteTransaction(txId)
                }
                ids.reminderIds.forEach { remId ->
                    targetDao.deleteReminder(remId)
                }
            }
            if (ids.transactionIds.isNotEmpty()) {
                PocketWidgetUpdater.refreshAllWidgets(getApplication())
            }
            ids.reminderIds.forEach { remId ->
                PocketNotificationManager.cancelReminder(getApplication(), remId, workspaceName)
            }
            showToast(getApplication<Application>().getString(R.string.ai_import_undone_toast))
            onComplete()
        }
    }

    // ---------------- Categories Mutations ----------------
    fun addCategory(
        name: String,
        kind: String,
        parentId: Int?,
        color: String,
        icon: String
    ) {
        saveCategory(
            editId = null,
            name = name,
            kind = kind,
            parentId = parentId,
            color = color,
            icon = icon
        )
    }

    fun saveCategory(
        editId: Int?,
        name: String,
        kind: String,
        parentId: Int?,
        color: String,
        icon: String
    ) {
        val cleanName = capFirst(name.trim())
        if (cleanName.isBlank()) {
            showToast("Enter a category name", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val existingList = dao.getCategoriesList()
            val resolvedKind = if (parentId != null) {
                existingList.firstOrNull { it.id == parentId }?.kind ?: kind
            } else {
                kind
            }
            val duplicate = existingList.firstOrNull {
                it.id != editId &&
                    it.parentId == parentId &&
                    it.kind.equals(resolvedKind, ignoreCase = true) &&
                    it.name.trim().equals(cleanName, ignoreCase = true)
            }
            if (duplicate != null) {
                showToast("Category '$cleanName' already exists", ToastKind.WARN)
                return@launch
            }

            if (editId != null) {
                val target = existingList.firstOrNull { it.id == editId }
                if (target != null) {
                    val safeParentId = if (parentId == editId) null else parentId
                    dao.updateCategory(
                        target.copy(
                            name = cleanName,
                            kind = resolvedKind,
                            parentId = safeParentId,
                            color = color,
                            icon = icon
                        )
                    )
                    if (safeParentId == null) {
                        val children = existingList.filter { it.parentId == editId }
                        for (child in children) {
                            dao.updateCategory(
                                child.copy(
                                    kind = resolvedKind,
                                    color = color
                                )
                            )
                        }
                    }
                    showToast(if (safeParentId != null) "Sub-category updated" else "Main category updated")
                }
            } else {
                val maxOrder = existingList.maxOfOrNull { it.sortOrder } ?: 0
                dao.insertCategory(
                    CategoryEntity(
                        name = cleanName,
                        kind = resolvedKind,
                        parentId = parentId,
                        color = color,
                        icon = icon,
                        sortOrder = maxOrder + 1
                    )
                )
                showToast(if (parentId != null) "Sub-category added" else "Main category added")
            }
        }
    }

    fun deleteCategory(id: Int) {
        viewModelScope.launch {
            val all = dao.getCategoriesList()
            val children = all.filter { it.parentId == id }
            for (child in children) {
                PocketDatabase.clearAllCategoryReferences(dao, child.id)
            }
            PocketDatabase.clearAllCategoryReferences(dao, id)
            dao.deleteCategoryAndChildren(id)
            showToast("Category deleted")
        }
    }

    // ---------------- People Mutations ----------------
    fun savePerson(
        editId: Int?,
        name: String,
        kind: String,
        phone: String,
        email: String,
        company: String,
        notes: String
    ) {
        if (name.isBlank()) {
            showToast("Enter a contact name", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            if (editId != null) {
                dao.updatePerson(
                    PersonEntity(
                        id = editId,
                        name = capFirst(name),
                        kind = kind,
                        phone = phone.trim().ifBlank { null },
                        email = email.trim().ifBlank { null },
                        company = company.trim().ifBlank { null }?.let { capFirst(it) },
                        notes = notes.trim().ifBlank { null }?.let { capFirst(it) },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                showToast("Contact updated")
            } else {
                dao.insertPerson(
                    PersonEntity(
                        name = capFirst(name),
                        kind = kind,
                        phone = phone.trim().ifBlank { null },
                        email = email.trim().ifBlank { null },
                        company = company.trim().ifBlank { null }?.let { capFirst(it) },
                        notes = notes.trim().ifBlank { null }?.let { capFirst(it) }
                    )
                )
                showToast("Contact created")
            }
        }
    }

    fun deletePerson(id: Int) {
        viewModelScope.launch {
            dao.deletePerson(id)
            showToast("Contact profile deleted")
        }
    }

    // ---------------- Budgets Mutations ----------------
    data class BudgetItemInput(val label: String, val subCategoryId: Int?, val planned: Double)

    fun createBudget(
        name: String,
        period: String,
        categoryId: Int?,
        amount: Double,
        startDate: String,
        endDate: String,
        note: String,
        items: List<BudgetItemInput>
    ) {
        val itemSum = items.sumOf { it.planned }
        val finalAmount = if (itemSum > 0 && amount <= 0) itemSum else if (amount > 0) amount else itemSum
        if (name.isBlank() || finalAmount <= 0) {
            showToast("Enter a budget name and amount", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val budgetId = dao.insertBudget(
                BudgetEntity(
                    name = capFirst(name),
                    period = period,
                    categoryId = categoryId,
                    amount = finalAmount,
                    startDate = startDate,
                    endDate = if (endDate < startDate) startDate else endDate,
                    note = note.trim().ifBlank { null }?.let { capFirst(it) }
                )
            ).toInt()

            val validItems = items.filter { it.label.isNotBlank() }.map {
                BudgetItemEntity(
                    budgetId = budgetId,
                    subCategoryId = it.subCategoryId,
                    label = capFirst(it.label),
                    planned = it.planned
                )
            }
            if (validItems.isNotEmpty()) {
                dao.insertBudgetItems(validItems)
            }
            showToast("Budget created")
        }
    }

    fun deleteBudget(id: Int) {
        viewModelScope.launch {
            dao.deleteBudgetItemsByBudget(id)
            dao.deleteBudget(id)
            showToast("Budget deleted")
        }
    }

    // ---------------- Goals Mutations ----------------
    fun createGoal(
        name: String,
        targetAmount: Double,
        deadline: String?,
        color: String,
        icon: String,
        fulfillmentPlan: String,
        note: String,
        initialDeposit: Double,
        fromAccountId: Int?
    ) {
        if (name.isBlank() || targetAmount <= 0) {
            showToast("Enter a goal name and target amount", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val goalId = dao.insertGoal(
                GoalEntity(
                    name = capFirst(name),
                    targetAmount = targetAmount,
                    deadline = deadline?.takeIf { it.isNotBlank() },
                    color = color,
                    icon = icon,
                    fulfillmentPlan = fulfillmentPlan,
                    note = note.trim().ifBlank { null }?.let { capFirst(it) }
                )
            ).toInt()

            if (initialDeposit > 0 && fromAccountId != null) {
                dao.insertGoalTransaction(
                    GoalTransactionEntity(
                        goalId = goalId,
                        type = "deposit",
                        amount = initialDeposit,
                        fromAccountId = fromAccountId,
                        note = note.trim().ifBlank { "Opening deposit for the goal" },
                        date = FormatUtils.todayStr()
                    )
                )
                recalculateGoalStatus(goalId)
            }
            showToast("New goal created")
        }
    }

    internal suspend fun recalculateGoalStatusInternal(goalId: Int) = recalculateGoalStatus(goalId)

    private suspend fun recalculateGoalStatus(goalId: Int) {
        val goal = dao.getGoalById(goalId) ?: return
        // Preserve manually paused or completed goals instead of silently flipping them back to active.
        if (goal.status == "paused" || goal.isCompleted) return
        val txns = dao.getGoalTransactionsByGoal(goalId)
        val depositedPaise = txns.filter { it.type == "deposit" }.sumOf { FinanceEngine.toPaise(it.amount) }
        val withdrawnPaise = txns.filter { it.type == "withdraw" }.sumOf { FinanceEngine.toPaise(it.amount) }
        val spentPaise = txns.filter { it.type == "spend" }.sumOf { FinanceEngine.toPaise(it.amount) }
        val savedPaise = depositedPaise - withdrawnPaise - spentPaise
        val targetPaise = FinanceEngine.toPaise(goal.targetAmount)
        val achieved = targetPaise > 0L && savedPaise >= targetPaise
        if (achieved) {
            dao.updateGoal(goal.copy(status = "achieved", isCompleted = true))
            com.example.domain.GoalPinPrefs.clearPinnedGoalIfMatches(
                getApplication(),
                _activeProfile.value.dbName,
                goalId
            )
            bumpGoalPinVersionInternal()
        }
    }

    fun recordGoalTransaction(
        goalId: Int,
        mode: String,
        amount: Double,
        accountId: Int?,
        categoryId: Int?,
        date: String,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        if (amount <= 0) {
            showToast("Enter a valid amount", ToastKind.ERROR)
            return
        }
        val state = uiState.value
        val goal = state.goals.find { it.id == goalId } ?: return
        if (mode == "deposit") {
            if (accountId == null) {
                showToast("Choose the account to deposit from", ToastKind.ERROR)
                return
            }
            val acc = state.accounts.find { it.id == accountId }
            if (acc != null && acc.balance < amount) {
                showToast("\"${acc.name}\" does not have enough balance (available ${FormatUtils.money(acc.balance)})", ToastKind.ERROR)
                return
            }
        } else if (mode == "withdraw") {
            if (accountId == null) {
                showToast("Choose the account to withdraw into", ToastKind.ERROR)
                return
            }
            if (amount > goal.saved) {
                showToast("Only ${FormatUtils.money(goal.saved)} is saved in this goal", ToastKind.ERROR)
                return
            }
        } else if (mode == "spend") {
            if (amount > goal.saved) {
                showToast("Only ${FormatUtils.money(goal.saved)} is saved in this goal", ToastKind.ERROR)
                return
            }
        }

        viewModelScope.launch {
            dao.insertGoalTransaction(
                GoalTransactionEntity(
                    goalId = goalId,
                    type = mode,
                    amount = amount,
                    fromAccountId = if (mode == "deposit") accountId else null,
                    toAccountId = if (mode == "withdraw") accountId else null,
                    categoryId = if (mode == "spend") categoryId else null,
                    note = note.trim().ifBlank {
                        when (mode) {
                            "withdraw" -> "Moved back to an account"
                            "spend" -> "Spent directly on the goal"
                            else -> null
                        }
                    },
                    date = date.ifBlank { FormatUtils.todayStr() }
                )
            )
            recalculateGoalStatus(goalId)
            val label = when (mode) {
                "deposit" -> "deposited into your goal"
                "withdraw" -> "withdrawn to account"
                else -> "goal spend recorded"
            }
            showToast("${FormatUtils.money(amount)} $label")
            onSuccess()
        }
    }

    fun toggleGoalComplete(goal: GoalDetail) {
        viewModelScope.launch {
            val nextCompleted = !goal.isCompleted
            val nextStatus = if (nextCompleted) "achieved" else "active"
            dao.updateGoal(goal.entity.copy(isCompleted = nextCompleted, status = nextStatus))
            showToast(if (goal.isCompleted) "Goal reactivated" else "Marked as complete")
        }
    }

    fun deleteGoalTransaction(txId: Int, goalId: Int) {
        viewModelScope.launch {
            dao.deleteGoalTransaction(txId)
            recalculateGoalStatus(goalId)
            showToast("Goal transaction deleted")
        }
    }

    fun deleteGoalTxn(txnId: Int, goalId: Int = 0) {
        if (goalId > 0) {
            deleteGoalTransaction(txnId, goalId)
        } else {
            viewModelScope.launch {
                val allGoals = uiState.value.goals
                val parentGoalId = allGoals.find { g -> g.txns.any { it.id == txnId } }?.id
                dao.deleteGoalTransaction(txnId)
                if (parentGoalId != null) {
                    recalculateGoalStatus(parentGoalId)
                }
                showToast("Goal transaction deleted")
            }
        }
    }

    fun deleteGoal(goalId: Int) {
        viewModelScope.launch {
            dao.deleteGoalTransactionsByGoal(goalId)
            dao.deleteGoal(goalId)
            showToast("Goal deleted")
        }
    }

    // ---------------- Debts & Native SMS/WhatsApp Mutations ----------------
    private suspend fun recalculateDebtStatus(debtId: Int) {
        val debt = dao.getDebtById(debtId) ?: return
        val payments = dao.getPaymentsByDebt(debtId)
        val principalPaidPaise = payments.sumOf { p ->
            if (p.principalPaid != null) MemberExpenseReportEngine.toMinorUnits(p.principalPaid)
            else MemberExpenseReportEngine.toMinorUnits(p.amount)
        }
        var extraRecoverablePaise = 0L
        if (debt.kind == "receivable" && debt.linkedDebtId != null) {
            val linkedPays = dao.getPaymentsByDebt(debt.linkedDebtId)
            for (lp in linkedPays) {
                if (lp.paidOnBehalfOfBorrower) {
                    extraRecoverablePaise += MemberExpenseReportEngine.toMinorUnits(lp.interestPaid) +
                        MemberExpenseReportEngine.toMinorUnits(lp.lateFeePaid)
                }
            }
        }
        val effectiveDuePaise = MemberExpenseReportEngine.toMinorUnits(debt.amount) + extraRecoverablePaise
        val newStatus = when {
            effectiveDuePaise > 0L && principalPaidPaise >= effectiveDuePaise -> "paid"
            principalPaidPaise > 0L -> "partial"
            else -> "open"
        }
        if (debt.status != newStatus) {
            dao.updateDebt(debt.copy(status = newStatus))
        }
    }

    fun saveDebt(
        editId: Int?,
        partyName: String,
        personId: Int?,
        phone: String,
        kind: String,
        amount: Double,
        reason: String,
        dueDate: String?,
        alertEnabled: Boolean,
        alertDaysBefore: Int,
        accountId: Int? = null,
        affectAccountBalance: Boolean = true,
        hasInterest: Boolean = false,
        lenderType: String? = null,
        interestRate: Double = 0.0,
        ratePeriod: String = "yearly",
        interestMethod: String = "reducing",
        durationMonths: Int? = null,
        isMediatorLoan: Boolean = false,
        linkedDebtId: Int? = null,
        borrowerName: String = "",
        borrowerPhone: String = "",
        createLinkedBorrowerLoan: Boolean = false
    ) {
        if (partyName.isBlank() || amount <= 0) {
            showToast("Enter a party name and amount", ToastKind.ERROR)
            return
        }
        val amtPaise = MemberExpenseReportEngine.toMinorUnits(amount)
        val cleanAmt = amtPaise / 100.0
        val effectiveAccountId = if (affectAccountBalance) accountId else null
        val cleanBorrower = borrowerName.trim().ifBlank { null }?.let { capFirst(it) }
        viewModelScope.launch {
            if (editId != null) {
                val existing = dao.getDebtById(editId)
                dao.updateDebt(
                    DebtEntity(
                        id = editId,
                        partyName = capFirst(partyName),
                        personId = personId,
                        phone = phone.trim().ifBlank { null },
                        kind = kind,
                        amount = cleanAmt,
                        accountId = effectiveAccountId,
                        reason = reason.trim().ifBlank { null }?.let { capFirst(it) },
                        dueDate = dueDate?.takeIf { it.isNotBlank() },
                        status = existing?.status ?: "open",
                        alertEnabled = alertEnabled,
                        alertDaysBefore = alertDaysBefore,
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        affectAccountBalance = affectAccountBalance,
                        hasInterest = hasInterest,
                        lenderType = if (hasInterest) lenderType else null,
                        interestRate = if (hasInterest) maxOf(0.0, interestRate) else 0.0,
                        ratePeriod = ratePeriod,
                        interestMethod = interestMethod,
                        durationMonths = if (hasInterest) durationMonths?.takeIf { it > 0 } else null,
                        isMediatorLoan = isMediatorLoan,
                        linkedDebtId = linkedDebtId ?: existing?.linkedDebtId,
                        borrowerName = cleanBorrower ?: existing?.borrowerName
                    )
                )
                recalculateDebtStatus(editId)
                showToast("Record updated")
            } else {
                val insertedId = dao.insertDebt(
                    DebtEntity(
                        partyName = capFirst(partyName),
                        personId = personId,
                        phone = phone.trim().ifBlank { null },
                        kind = kind,
                        amount = cleanAmt,
                        accountId = effectiveAccountId,
                        reason = reason.trim().ifBlank { null }?.let { capFirst(it) },
                        dueDate = dueDate?.takeIf { it.isNotBlank() },
                        status = "open",
                        alertEnabled = alertEnabled,
                        alertDaysBefore = alertDaysBefore,
                        affectAccountBalance = affectAccountBalance,
                        hasInterest = hasInterest,
                        lenderType = if (hasInterest) lenderType else null,
                        interestRate = if (hasInterest) maxOf(0.0, interestRate) else 0.0,
                        ratePeriod = ratePeriod,
                        interestMethod = interestMethod,
                        durationMonths = if (hasInterest) durationMonths?.takeIf { it > 0 } else null,
                        isMediatorLoan = isMediatorLoan,
                        linkedDebtId = linkedDebtId,
                        borrowerName = cleanBorrower
                    )
                ).toInt()

                if (isMediatorLoan && kind == "payable" && createLinkedBorrowerLoan && cleanBorrower != null) {
                    val borrowerDebtId = dao.insertDebt(
                        DebtEntity(
                            partyName = cleanBorrower,
                            phone = borrowerPhone.trim().ifBlank { null },
                            kind = "receivable",
                            amount = cleanAmt,
                            accountId = null,
                            reason = "Pass-through loan from ${capFirst(partyName)}" +
                                reason.trim().takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                            dueDate = dueDate?.takeIf { it.isNotBlank() },
                            status = "open",
                            alertEnabled = alertEnabled,
                            alertDaysBefore = alertDaysBefore,
                            affectAccountBalance = false,
                            hasInterest = hasInterest,
                            lenderType = lenderType,
                            interestRate = if (hasInterest) maxOf(0.0, interestRate) else 0.0,
                            ratePeriod = ratePeriod,
                            interestMethod = interestMethod,
                            durationMonths = if (hasInterest) durationMonths?.takeIf { it > 0 } else null,
                            isMediatorLoan = true,
                            linkedDebtId = insertedId,
                            borrowerName = cleanBorrower
                        )
                    ).toInt()
                    val parentDebt = dao.getDebtById(insertedId)
                    if (parentDebt != null) {
                        dao.updateDebt(parentDebt.copy(linkedDebtId = borrowerDebtId))
                    }
                    showToast("Mediator loan linked: ${capFirst(partyName)} (Payable) ↔ $cleanBorrower (Receivable)")
                } else {
                    if (linkedDebtId != null) {
                        val other = dao.getDebtById(linkedDebtId)
                        if (other != null && other.linkedDebtId == null) {
                            dao.updateDebt(other.copy(linkedDebtId = insertedId, isMediatorLoan = true))
                        }
                    }
                    showToast(
                        if (affectAccountBalance && effectiveAccountId != null) {
                            "New debt / receivable added & account updated"
                        } else {
                            "New debt / receivable added (ledger only)"
                        }
                    )
                }
            }
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
        }
    }

    fun toggleDebtAlert(debt: DebtDetail) {
        viewModelScope.launch {
            dao.updateDebt(debt.entity.copy(alertEnabled = !debt.alertEnabled))
            showToast(if (debt.alertEnabled) "SMS Alert turned off" else "SMS Alert turned on")
        }
    }

    fun recordDebtPayment(
        debtId: Int,
        amount: Double,
        method: String,
        accountId: Int?,
        date: String,
        note: String = "",
        principalPaid: Double? = null,
        interestPaid: Double = 0.0,
        lateFeePaid: Double = 0.0,
        paidOnBehalfOfBorrower: Boolean = false,
        forwardToAccountId: Int? = null,
        forwardAmount: Double? = null
    ) {
        val principalPaise = if (principalPaid != null) {
            MemberExpenseReportEngine.toMinorUnits(principalPaid)
        } else {
            MemberExpenseReportEngine.toMinorUnits(amount)
        }
        val interestPaise = MemberExpenseReportEngine.toMinorUnits(interestPaid)
        val lateFeePaise = MemberExpenseReportEngine.toMinorUnits(lateFeePaid)
        val totalCashPaise = principalPaise + interestPaise + lateFeePaise
        if (totalCashPaise <= 0L) {
            showToast("Enter a principal, interest, or late fee amount", ToastKind.ERROR)
            return
        }
        val requestedForwardPaise = if (forwardToAccountId != null) {
            if (forwardAmount != null) {
                MemberExpenseReportEngine.toMinorUnits(forwardAmount)
            } else {
                totalCashPaise
            }
        } else {
            0L
        }
        if (forwardToAccountId != null) {
            if (accountId == null || accountId <= 0) {
                showToast(getApplication<Application>().getString(com.example.R.string.forward_debt_no_source_account), ToastKind.ERROR)
                return
            }
            if (forwardToAccountId == accountId) {
                showToast(getApplication<Application>().getString(com.example.R.string.forward_debt_error_self_transfer), ToastKind.ERROR)
                return
            }
            if (requestedForwardPaise <= 0L || requestedForwardPaise > totalCashPaise) {
                showToast(getApplication<Application>().getString(com.example.R.string.forward_debt_error_invalid_amount), ToastKind.ERROR)
                return
            }
        }
        viewModelScope.launch {
            val db = activeDatabaseInternal()
            val txDao = db.pocketDao()
            val cleanDate = date.ifBlank { FormatUtils.todayStr() }
            val cleanNote = note.trim().ifBlank { null }?.let { capFirst(it) }
            val appCtx = getApplication<Application>()

            var recordedIsOnBehalf = false
            var recordedBorrowerName: String? = null
            var forwardedOutcome: ForwardDebtToLoanHelper.Outcome.Forwarded? = null

            try {
                db.withTransaction {
                    val debt = txDao.getDebtById(debtId) ?: return@withTransaction
                    val isOnBehalf = paidOnBehalfOfBorrower && debt.kind == "payable"
                    recordedIsOnBehalf = isOnBehalf
                    recordedBorrowerName = debt.borrowerName
                    // Exact double-entry rule:
                    // - On behalf of borrower (mediator loan): bank decreases by totalCashPaise inside debt_payments,
                    //   NO expense logged (Expense = ₹0), and linked borrower receivable absorbs interest + lateFee.
                    // - Normal loan: debt_payments stores ONLY principalPaise so account isn't double-deducted when
                    //   interest/lateFee are auto-logged as Loan Interest / Late Fee expense transactions!
                    val debtPayAmountStored = if (isOnBehalf) totalCashPaise / 100.0 else principalPaise / 100.0

                    txDao.insertDebtPayment(
                        DebtPaymentEntity(
                            debtId = debtId,
                            amount = debtPayAmountStored,
                            method = method,
                            accountId = accountId,
                            date = cleanDate,
                            note = cleanNote,
                            principalPaid = principalPaise / 100.0,
                            interestPaid = interestPaise / 100.0,
                            lateFeePaid = lateFeePaise / 100.0,
                            paidOnBehalfOfBorrower = isOnBehalf
                        )
                    )

                    if (!isOnBehalf && debt.kind == "payable" && accountId != null && accountId > 0) {
                        if (interestPaise > 0L) {
                            val intCatId = ensureExpenseCategoryId(
                                targetDao = txDao,
                                preferredNames = listOf("Loan Interest", "Interest Paid"),
                                createName = "Loan Interest",
                                colorHex = "#b45309",
                                iconName = "percent"
                            )
                            txDao.insertTransaction(
                                TransactionEntity(
                                    type = "expense",
                                    amount = interestPaise / 100.0,
                                    accountId = accountId,
                                    categoryId = intCatId,
                                    personId = debt.personId,
                                    party = debt.partyName,
                                    note = "Loan Interest · ${debt.partyName}" + (cleanNote?.let { " · $it" } ?: ""),
                                    date = cleanDate,
                                    feeKind = "loan_interest",
                                    linkedDebtId = debtId
                                )
                            )
                        }
                        if (lateFeePaise > 0L) {
                            val feeCatId = ensureExpenseCategoryId(
                                targetDao = txDao,
                                preferredNames = listOf("Bank Charges & Tax", "Bank Charges & Fees", "Late Fees"),
                                createName = "Bank Charges & Fees",
                                colorHex = "#e2574c",
                                iconName = "receipt"
                            )
                            txDao.insertTransaction(
                                TransactionEntity(
                                    type = "expense",
                                    amount = lateFeePaise / 100.0,
                                    accountId = accountId,
                                    categoryId = feeCatId,
                                    personId = debt.personId,
                                    party = debt.partyName,
                                    note = "Late Fee · ${debt.partyName}" + (cleanNote?.let { " · $it" } ?: ""),
                                    date = cleanDate,
                                    feeKind = "late_fee",
                                    linkedDebtId = debtId
                                )
                            )
                        }
                    }

                    if (debt.kind == "receivable" && forwardToAccountId != null) {
                        val notePrefix = appCtx.getString(
                            com.example.R.string.forward_debt_transfer_note_prefix,
                            debt.partyName
                        )
                        when (
                            val outcome = ForwardDebtToLoanHelper.executeInsideTransaction(
                                dao = txDao,
                                debt = debt,
                                sourceAccountId = accountId,
                                targetAccountId = forwardToAccountId,
                                forwardPaise = requestedForwardPaise,
                                maxCollectedPaise = totalCashPaise,
                                date = cleanDate,
                                note = cleanNote,
                                notePrefix = notePrefix
                            )
                        ) {
                            is ForwardDebtToLoanHelper.Outcome.Forwarded -> {
                                forwardedOutcome = outcome
                            }
                            is ForwardDebtToLoanHelper.Outcome.Rejected -> {
                                throw ForwardTransferRollbackException(outcome.message)
                            }
                        }
                    }

                    recalculateDebtStatus(debtId)
                    debt.linkedDebtId?.let { recalculateDebtStatus(it) }
                }
            } catch (e: ForwardTransferRollbackException) {
                showToast(e.userMessage, ToastKind.ERROR)
                return@launch
            }

            PocketWidgetUpdater.refreshAllWidgets(getApplication())

            val fwd = forwardedOutcome
            val toastMsg = when {
                fwd != null -> appCtx.getString(
                    com.example.R.string.forward_debt_toast_forwarded,
                    MemberExpenseReportEngine.formatMinorUnits(totalCashPaise),
                    MemberExpenseReportEngine.formatMinorUnits(fwd.forwardedPaise),
                    fwd.targetAccountName
                )
                recordedIsOnBehalf -> "Paid ${MemberExpenseReportEngine.formatMinorUnits(totalCashPaise)} on behalf of ${recordedBorrowerName ?: "borrower"} (Expense ₹0)"
                interestPaise > 0L && principalPaise == 0L -> "Interest-only ${MemberExpenseReportEngine.formatMinorUnits(interestPaise)} logged as Loan Interest expense"
                interestPaise > 0L -> "${MemberExpenseReportEngine.formatMinorUnits(principalPaise)} principal + ${MemberExpenseReportEngine.formatMinorUnits(interestPaise)} interest recorded"
                else -> "${MemberExpenseReportEngine.formatMinorUnits(totalCashPaise)} payment recorded"
            }
            showToast(toastMsg)
        }
    }

    fun deleteDebtPayment(paymentId: Int, debtId: Int) {
        viewModelScope.launch {
            val linkedId = dao.getDebtById(debtId)?.linkedDebtId
            dao.deleteDebtPayment(paymentId)
            recalculateDebtStatus(debtId)
            if (linkedId != null) {
                recalculateDebtStatus(linkedId)
            }
            PocketWidgetUpdater.refreshAllWidgets(getApplication())
            showToast("Payment deleted")
        }
    }

    fun deleteDebt(debtId: Int) {
        viewModelScope.launch {
            dao.deletePaymentsByDebt(debtId)
            dao.deleteSmsByDebt(debtId)
            dao.deleteDebt(debtId)
            showToast("Record deleted")
        }
    }

    fun sendNativeReminder(
        context: Context,
        debt: DebtDetail,
        message: String,
        viaWhatsApp: Boolean,
        overridePhone: String? = null
    ) {
        val phone = overridePhone?.trim()?.takeIf { it.isNotBlank() } ?: debt.phone?.trim().orEmpty()
        if (phone.isBlank()) {
            showToast("Please enter a mobile number to send reminder", ToastKind.ERROR)
            return
        }
        val sender = ReminderTemplates.resolveSenderIdentity(
            activeProfile = _activeProfile.value,
            userAuth = _userAuth.value,
            settings = uiState.value.settings
        )
        val isSettled = debt.remaining < 0.5
        val settledAmt = if (debt.paid > 0.0) debt.paid else debt.amount
        val settledDate = debt.payments.maxByOrNull { it.date }?.date ?: FormatUtils.todayStr()
        val fallbackDraft = ReminderDraftContext(
            recipientName = debt.partyName,
            phone = phone,
            amount = if (isSettled) settledAmt else debt.remaining,
            dueDate = debt.dueDate,
            purpose = debt.reason,
            isOverdue = if (isSettled) false else debt.isOverdue,
            isDueToday = if (isSettled) false else debt.daysLeft == 0,
            isPayable = debt.kind != "receivable",
            debtId = debt.id,
            isSettled = isSettled,
            settledAmount = settledAmt,
            settledDate = if (isSettled) settledDate else null
        )
        val cleanMessage = message.trim().ifBlank {
            ReminderTemplates.renderBuiltIn(
                language = _lastReminderLanguage.value,
                style = ReminderTemplates.recommendedStyle(fallbackDraft, sender),
                draft = fallbackDraft,
                senderIdentity = sender
            )
        }
        dispatchReminderIntent(
            context = context,
            phone = phone,
            message = cleanMessage,
            viaWhatsApp = viaWhatsApp,
            debtId = debt.id,
            recipientLabel = debt.partyName
        )
    }

    fun sendSplitReminder(
        context: Context,
        groupName: String,
        memberName: String,
        phone: String,
        message: String,
        viaWhatsApp: Boolean
    ) {
        val cleanPhone = phone.trim()
        if (cleanPhone.isBlank()) {
            showToast("Please enter a mobile number for $memberName", ToastKind.ERROR)
            return
        }
        val cleanMessage = message.trim()
        if (cleanMessage.isBlank()) {
            showToast("Reminder message cannot be empty", ToastKind.ERROR)
            return
        }
        dispatchReminderIntent(
            context = context,
            phone = cleanPhone,
            message = cleanMessage,
            viaWhatsApp = viaWhatsApp,
            debtId = null,
            recipientLabel = "$memberName ($groupName)"
        )
    }

    private fun dispatchReminderIntent(
        context: Context,
        phone: String,
        message: String,
        viaWhatsApp: Boolean,
        debtId: Int?,
        recipientLabel: String
    ) {
        val providerName = if (viaWhatsApp) "WhatsApp" else "Native SMS"
        try {
            if (viaWhatsApp) {
                val digitsOnly = phone.filter { it.isDigit() || it == '+' }.trimStart('+')
                val encoded = URLEncoder.encode(message, "UTF-8")
                val uri = Uri.parse("https://wa.me/$digitsOnly?text=$encoded")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } else {
                val uri = Uri.parse("smsto:$phone")
                val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                    putExtra("sms_body", message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
            viewModelScope.launch {
                dao.insertSmsLog(
                    SmsLogEntity(
                        debtId = debtId,
                        phone = phone,
                        message = message,
                        status = "sent",
                        provider = providerName
                    )
                )
                showToast("$providerName reminder opened for $recipientLabel")
            }
        } catch (_: Exception) {
            viewModelScope.launch {
                dao.insertSmsLog(
                    SmsLogEntity(
                        debtId = debtId,
                        phone = phone,
                        message = message,
                        status = "sent",
                        provider = "$providerName (Logged)"
                    )
                )
                showToast("Reminder logged for $recipientLabel", ToastKind.INFO)
            }
        }
    }

    fun setDefaultReminderLanguage(language: ReminderLanguage) {
        ReminderTemplatePrefs.setDefaultLanguage(getApplication(), language)
        _lastReminderLanguage.value = language
        updateSettings { it.copy(defaultReminderLanguage = language.code) }
        showToast("Default reminder language set to ${language.displayLabel}")
    }

    fun setLastUsedReminderLanguage(language: ReminderLanguage) {
        ReminderTemplatePrefs.setLastUsedLanguage(getApplication(), language)
        _lastReminderLanguage.value = language
    }

    fun saveCustomReminderTemplate(
        name: String,
        language: ReminderLanguage,
        body: String
    ): CustomReminderTemplate? {
        val cleanName = capFirst(name.trim())
        val cleanBody = body.trim()
        if (cleanName.isBlank()) {
            showToast("Enter a name for your custom template", ToastKind.ERROR)
            return null
        }
        if (cleanBody.isBlank()) {
            showToast("Template message cannot be empty", ToastKind.ERROR)
            return null
        }
        val existing = ReminderTemplatePrefs.mergeCustomTemplates(
            _customReminderTemplates.value,
            uiState.value.settings.customReminderTemplates
        )
        val duplicateIdx = existing.indexOfFirst {
            it.name.equals(cleanName, ignoreCase = true) && it.languageCode == language.code
        }
        val saved = if (duplicateIdx >= 0) {
            existing[duplicateIdx].copy(name = cleanName, body = cleanBody)
        } else {
            CustomReminderTemplate(
                id = "ct_${java.util.UUID.randomUUID().toString().replace("-", "").take(10)}",
                name = cleanName,
                languageCode = language.code,
                body = cleanBody
            )
        }
        val updated = if (duplicateIdx >= 0) {
            existing.mapIndexed { idx, item -> if (idx == duplicateIdx) saved else item }
        } else {
            existing + saved
        }
        ReminderTemplatePrefs.saveCustomTemplates(getApplication(), updated)
        _customReminderTemplates.value = updated
        updateSettings { it.copy(customReminderTemplates = updated) }
        showToast("Saved custom template '$cleanName'")
        return saved
    }

    fun deleteCustomReminderTemplate(templateId: String) {
        val existing = ReminderTemplatePrefs.mergeCustomTemplates(
            _customReminderTemplates.value,
            uiState.value.settings.customReminderTemplates
        )
        val target = existing.find { it.id == templateId }
        val updated = existing.filterNot { it.id == templateId }
        ReminderTemplatePrefs.saveCustomTemplates(getApplication(), updated)
        _customReminderTemplates.value = updated
        updateSettings { it.copy(customReminderTemplates = updated) }
        showToast("Deleted template${target?.let { " '${it.name}'" } ?: ""}")
    }

    private suspend fun syncRestoredReminderSettingsFromDao(targetDao: PocketDao) {
        try {
            val raw = targetDao.getSettingsList().firstOrNull { it.key == "app" }?.value
            val restoredSettings = ExportBackupManager.parseSettingsJson(raw)
            val appCtx = getApplication<Application>()
            if (restoredSettings.customReminderTemplates.isNotEmpty()) {
                val merged = ReminderTemplatePrefs.mergeCustomTemplates(
                    restoredSettings.customReminderTemplates,
                    ReminderTemplatePrefs.getCustomTemplates(appCtx)
                )
                ReminderTemplatePrefs.saveCustomTemplates(appCtx, merged)
                _customReminderTemplates.value = merged
            }
            if (restoredSettings.defaultReminderLanguage.isNotBlank()) {
                val lang = ReminderLanguage.fromCode(restoredSettings.defaultReminderLanguage)
                ReminderTemplatePrefs.setDefaultLanguage(appCtx, lang)
                _lastReminderLanguage.value = lang
            }
        } catch (_: Exception) {
        }
    }

    // ---------------- Split Groups Mutations ----------------
    data class ParticipantInput(
        val name: String,
        val phone: String,
        val sharePercent: Double,
        val isSelf: Boolean,
        val id: Int = 0,
        val initialPaid: Double = 0.0
    )

    fun saveGroup(
        editId: Int?,
        name: String,
        type: String,
        eventDate: String,
        description: String,
        participants: List<ParticipantInput>
    ) {
        val validPeople = participants.filter { it.name.isNotBlank() }
        if (name.isBlank() || validPeople.size < 2) {
            showToast("Enter a group name and at least 2 members", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            if (editId != null && editId > 0) {
                val existingGroup = uiState.value.groups.find { it.id == editId }?.entity
                dao.updateSplitGroup(
                    SplitGroupEntity(
                        id = editId,
                        name = capFirst(name),
                        type = type,
                        description = description.trim().ifBlank { null }?.let { capFirst(it) },
                        eventDate = eventDate.ifBlank { FormatUtils.todayStr() },
                        createdAt = existingGroup?.createdAt ?: System.currentTimeMillis()
                    )
                )

                val existingParticipants = dao.getParticipantsByGroup(editId)
                val existingById = existingParticipants.associateBy { it.id }
                val existingIds = existingById.keys
                val keptIds = validPeople.mapNotNull { p -> p.id.takeIf { it > 0 && it in existingIds } }.toSet()

                // Remove only participants whose id is no longer present in the updated list
                for (old in existingParticipants) {
                    if (old.id !in keptIds) {
                        dao.clearExpensePaidByParticipant(old.id)
                        dao.deleteSettlementsByParticipant(old.id)
                        dao.deleteGroupParticipant(old.id)
                    }
                }

                // Update existing participants in place (preserving IDs) and insert newly added members
                for (p in validPeople) {
                    val matchedExisting = p.id.takeIf { it > 0 }?.let { existingById[it] }
                    val entity = GroupParticipantEntity(
                        id = matchedExisting?.id ?: 0,
                        groupId = editId,
                        name = capFirst(p.name),
                        phone = p.phone.trim().ifBlank { null },
                        sharePercent = p.sharePercent,
                        isSelf = p.isSelf,
                        initialPaid = if (p.initialPaid != 0.0) p.initialPaid else (matchedExisting?.initialPaid ?: 0.0)
                    )
                    if (entity.id > 0) {
                        dao.updateGroupParticipant(entity)
                    } else {
                        dao.insertGroupParticipant(entity)
                    }
                }
                showToast("Group updated")
            } else {
                val groupId = dao.insertSplitGroup(
                    SplitGroupEntity(
                        name = capFirst(name),
                        type = type,
                        description = description.trim().ifBlank { null }?.let { capFirst(it) },
                        eventDate = eventDate.ifBlank { FormatUtils.todayStr() }
                    )
                ).toInt()

                for (p in validPeople) {
                    dao.insertGroupParticipant(
                        GroupParticipantEntity(
                            id = 0,
                            groupId = groupId,
                            name = capFirst(p.name),
                            phone = p.phone.trim().ifBlank { null },
                            sharePercent = p.sharePercent,
                            isSelf = p.isSelf,
                            initialPaid = p.initialPaid
                        )
                    )
                }
                showToast("Group created — next add its expenses")
            }
        }
    }

    fun createSplitGroup(
        name: String,
        type: String,
        eventDate: String,
        description: String,
        participants: List<ParticipantInput>,
        editId: Int? = null
    ) {
        saveGroup(
            editId = editId,
            name = name,
            type = type,
            eventDate = eventDate,
            description = description,
            participants = participants
        )
    }

    fun addGroupExpense(
        groupId: Int,
        title: String,
        amount: Double,
        paidByParticipantId: Int?,
        accountId: Int?,
        categoryId: Int?,
        note: String,
        splitMode: String = "equal",
        splitSharesJson: String? = null,
        affectAccountBalance: Boolean = true
    ) {
        saveGroupExpense(
            editId = null,
            groupId = groupId,
            title = title,
            amount = amount,
            paidByParticipantId = paidByParticipantId,
            accountId = accountId,
            categoryId = categoryId,
            note = note,
            splitMode = splitMode,
            splitSharesJson = splitSharesJson,
            affectAccountBalance = affectAccountBalance
        )
    }

    fun saveGroupExpense(
        editId: Int?,
        groupId: Int,
        title: String,
        amount: Double,
        paidByParticipantId: Int?,
        accountId: Int?,
        categoryId: Int?,
        note: String,
        splitMode: String = "equal",
        splitSharesJson: String? = null,
        affectAccountBalance: Boolean = true
    ) {
        if (title.isBlank() || amount <= 0) {
            showToast("Enter an expense title and amount", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val participants = dao.getParticipantsByGroup(groupId)
            val selfParticipant = participants.find { it.isSelf }
            val resolvedPayer = participants.find { it.id == paidByParticipantId } ?: selfParticipant
            val isPaidBySelf = resolvedPayer?.isSelf ?: true
            // Account Balance Rule: ONLY deduct from user's account when Paid By is "Me" AND affectAccountBalance is enabled
            val effectiveAffect = isPaidBySelf && affectAccountBalance && accountId != null && accountId > 0
            val effectiveAccountId = if (effectiveAffect) accountId else null
            val resolvedPaidById = paidByParticipantId ?: selfParticipant?.id

            if (editId != null) {
                val existing = dao.getGroupExpenseById(editId)
                dao.updateGroupExpense(
                    GroupExpenseEntity(
                        id = editId,
                        groupId = groupId,
                        title = capFirst(title),
                        amount = amount,
                        paidByParticipantId = resolvedPaidById,
                        accountId = effectiveAccountId,
                        affectAccountBalance = effectiveAffect,
                        categoryId = categoryId,
                        date = existing?.date ?: FormatUtils.todayStr(),
                        note = note.trim().ifBlank { null }?.let { capFirst(it) },
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        splitMode = splitMode,
                        splitSharesJson = splitSharesJson
                    )
                )
                showToast("Expense updated — member shares recalculated")
            } else {
                dao.insertGroupExpense(
                    GroupExpenseEntity(
                        groupId = groupId,
                        title = capFirst(title),
                        amount = amount,
                        paidByParticipantId = resolvedPaidById,
                        accountId = effectiveAccountId,
                        affectAccountBalance = effectiveAffect,
                        categoryId = categoryId,
                        date = FormatUtils.todayStr(),
                        note = note.trim().ifBlank { null }?.let { capFirst(it) },
                        splitMode = splitMode,
                        splitSharesJson = splitSharesJson
                    )
                )
                val msg = if (!isPaidBySelf) {
                    "${FormatUtils.money(amount)} added (paid by ${resolvedPayer?.name ?: "member"} — your accounts unchanged)"
                } else {
                    "${FormatUtils.money(amount)} expense added — member shares updated"
                }
                showToast(msg)
            }
        }
    }

    fun deleteGroupExpense(id: Int) {
        viewModelScope.launch {
            dao.deleteGroupExpense(id)
            showToast("Expense deleted")
        }
    }

    fun recordGroupSettlement(
        groupId: Int,
        participantId: Int,
        amount: Double,
        direction: String,
        method: String,
        accountId: Int?,
        toParticipantId: Int? = null,
        note: String? = null
    ) {
        if (amount <= 0) {
            showToast("Enter the settlement amount", ToastKind.ERROR)
            return
        }
        val isPeer = direction == "peer"
        if (isPeer && (toParticipantId == null || toParticipantId == participantId)) {
            showToast("Choose two different group members", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            dao.insertSettlement(
                SettlementEntity(
                    groupId = groupId,
                    participantId = participantId,
                    toParticipantId = if (isPeer) toParticipantId else null,
                    amount = amount,
                    direction = direction,
                    method = method,
                    accountId = if (isPeer) null else accountId,
                    date = FormatUtils.todayStr(),
                    note = note?.trim()?.ifBlank { null }
                )
            )
            showToast(
                if (isPeer) "Peer settlement recorded — your accounts unchanged"
                else "Settlement recorded"
            )
        }
    }

    fun deleteSettlement(id: Int) {
        viewModelScope.launch {
            dao.deleteSettlement(id)
            showToast("Settlement deleted")
        }
    }

    fun updateGroupShares(shares: List<Pair<Int, Double>>) {
        viewModelScope.launch {
            for ((id, pct) in shares) {
                dao.updateParticipantShare(id, pct)
            }
            showToast("Share percentages updated")
        }
    }

    fun addGroupParticipant(
        groupId: Int,
        name: String,
        phone: String,
        sharePercent: Double,
        isSelf: Boolean
    ) {
        if (name.isBlank()) {
            showToast("Enter the member name", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            dao.insertGroupParticipant(
                GroupParticipantEntity(
                    groupId = groupId,
                    name = capFirst(name),
                    phone = phone.trim().ifBlank { null },
                    sharePercent = sharePercent,
                    isSelf = isSelf
                )
            )
            showToast("New member added")
        }
    }

    fun deleteSplitGroup(groupId: Int) {
        viewModelScope.launch {
            dao.deleteSettlementsByGroup(groupId)
            dao.deleteExpensesByGroup(groupId)
            dao.deleteParticipantsByGroup(groupId)
            dao.deleteSplitGroup(groupId)
            showToast("Group deleted")
        }
    }

    // ---------------- Recurring Payments Mutations ----------------
    fun saveRecurringPayment(
        editId: Int?,
        name: String,
        kind: String,
        amount: Double,
        frequency: String,
        intervalCount: Int,
        nextDueDate: String,
        dueTime: String,
        alertDaysBefore: Int,
        accountId: Int?,
        categoryId: Int?,
        personId: Int?,
        totalInstallments: Int?,
        note: String
    ) {
        if (name.isBlank() || amount <= 0) {
            showToast("Enter a name and a valid amount", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            if (editId != null) {
                val existing = dao.getRecurringById(editId)
                dao.updateRecurring(
                    RecurringPaymentEntity(
                        id = editId,
                        name = capFirst(name),
                        kind = kind,
                        amount = amount,
                        frequency = frequency,
                        intervalCount = max(1, intervalCount),
                        startDate = existing?.startDate ?: nextDueDate.take(10),
                        nextDueDate = nextDueDate.take(10),
                        dueTime = dueTime.ifBlank { "09:00" },
                        alertDaysBefore = max(0, alertDaysBefore),
                        accountId = accountId,
                        categoryId = categoryId,
                        personId = personId,
                        totalInstallments = totalInstallments?.takeIf { it > 0 },
                        paidInstallments = existing?.paidInstallments ?: 0,
                        status = existing?.status ?: "active",
                        isActive = existing?.isActive ?: true,
                        note = note.trim().ifBlank { null }?.let { capFirst(it) },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                showToast("Payment schedule updated")
            } else {
                dao.insertRecurring(
                    RecurringPaymentEntity(
                        name = capFirst(name),
                        kind = kind,
                        amount = amount,
                        frequency = frequency,
                        intervalCount = max(1, intervalCount),
                        startDate = nextDueDate.take(10),
                        nextDueDate = nextDueDate.take(10),
                        dueTime = dueTime.ifBlank { "09:00" },
                        alertDaysBefore = max(0, alertDaysBefore),
                        accountId = accountId,
                        categoryId = categoryId,
                        personId = personId,
                        totalInstallments = totalInstallments?.takeIf { it > 0 },
                        status = "active",
                        isActive = true,
                        note = note.trim().ifBlank { null }?.let { capFirst(it) }
                    )
                )
                showToast("Recurring payment added")
            }
        }
    }

    fun mutateRecurringSchedule(id: Int, action: String) {
        viewModelScope.launch {
            val plan = dao.getRecurringById(id) ?: return@launch
            when (action) {
                "pause", "resume" -> {
                    val active = action == "resume"
                    val nextStatus = if (active) "active" else "paused"
                    dao.updateRecurring(plan.copy(isActive = active, status = nextStatus, updatedAt = System.currentTimeMillis()))
                    showToast(if (action == "pause") "Schedule paused" else "Schedule resumed")
                }
                "skip" -> {
                    val nextDate = FormatUtils.advanceDate(plan.nextDueDate, plan.frequency, plan.intervalCount)
                    dao.updateRecurring(plan.copy(nextDueDate = nextDate, updatedAt = System.currentTimeMillis()))
                    showToast("Next due date skipped")
                }
            }
        }
    }

    fun recordRecurringPayment(id: Int, amount: Double, accountId: Int?, note: String) {
        if (amount <= 0 || accountId == null) {
            showToast("Choose an account and enter an amount", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val db = activeDatabaseInternal()
            val tplDao = db.templateAndInvestmentDao()
            val pocketDao = db.pocketDao()
            val appCtx = appContextInternal()
            val today = FormatUtils.todayStr()
            val now = System.currentTimeMillis()
            val amtPaise = MemberExpenseReportEngine.toMinorUnits(amount)

            var toastText: String? = null
            var didExecute = false

            db.withTransaction {
                val plan = pocketDao.getRecurringById(id) ?: return@withTransaction
                val linkedInvestments = tplDao.getInvestmentsList().filter { it.recurringPaymentId == plan.id }
                val targetAccountId = plan.toAccountId?.takeIf { it != accountId }
                val isSipOrTransfer = targetAccountId != null || linkedInvestments.isNotEmpty()
                val txNote = note.trim().ifBlank {
                    if (isSipOrTransfer) "${plan.name} SIP / transfer" else "${plan.name} payment"
                }

                val validCategoryId = plan.categoryId?.takeIf { cid ->
                    pocketDao.getCategoriesList().any { it.id == cid }
                }

                pocketDao.insertTransaction(
                    TransactionEntity(
                        type = if (isSipOrTransfer) "transfer" else "expense",
                        amount = if (isSipOrTransfer) InvestmentEngine.paiseToExactDouble(amtPaise) else amount,
                        accountId = accountId,
                        toAccountId = targetAccountId,
                        categoryId = if (isSipOrTransfer) null else validCategoryId,
                        personId = plan.personId,
                        recurringPaymentId = plan.id,
                        party = plan.name,
                        note = txNote,
                        date = today,
                        createdAt = now
                    )
                )

                if (linkedInvestments.isNotEmpty() && amtPaise > 0L) {
                    linkedInvestments.forEach { inv ->
                        val newInvested = inv.investedPaise + amtPaise
                        val newValue = inv.currentValuePaise + amtPaise
                        tplDao.updateInvestment(
                            inv.copy(
                                investedPaise = newInvested,
                                currentValuePaise = newValue,
                                lastValuationDate = today,
                                updatedAt = now
                            )
                        )
                        tplDao.insertInvestmentValuation(
                            InvestmentValuationEntity(
                                investmentId = inv.id,
                                date = today,
                                valuePaise = newValue,
                                investedPaise = newInvested,
                                note = txNote,
                                createdAt = now
                            )
                        )
                    }
                }

                val paidInstallments = plan.paidInstallments + 1
                val complete = plan.totalInstallments != null && paidInstallments >= plan.totalInstallments
                val nextDueDate = FormatUtils.advanceDate(plan.nextDueDate, plan.frequency, plan.intervalCount)
                pocketDao.updateRecurringPayment(
                    plan.copy(
                        paidInstallments = paidInstallments,
                        nextDueDate = nextDueDate,
                        status = if (complete) "completed" else "active",
                        isActive = !complete,
                        updatedAt = now
                    )
                )

                toastText = when {
                    linkedInvestments.isNotEmpty() -> appCtx.getString(
                        com.example.R.string.inv_sip_recorded_toast,
                        InvestmentEngine.formatPaise(amtPaise),
                        linkedInvestments.first().name
                    )
                    targetAccountId != null && complete -> "Final transfer recorded — plan complete"
                    targetAccountId != null -> "Transfer recorded without counting as expense"
                    complete -> "Final installment recorded — plan complete"
                    else -> "Payment recorded as an expense"
                }
                didExecute = true
            }

            if (didExecute) {
                PocketWidgetUpdater.refreshAllWidgets(appCtx)
                toastText?.let { showToast(it) }
            }
        }
    }

    fun deleteRecurringPayment(id: Int) {
        viewModelScope.launch {
            dao.clearTransactionRecurringId(id)
            dao.deleteRecurringPayment(id)
            showToast("Payment schedule deleted")
        }
    }

    // ---------------- Reminders Mutations ----------------
    fun saveReminder(
        editId: Int?,
        title: String,
        description: String,
        remindAt: String,
        recurrence: String,
        intervalCount: Int,
        advanceMinutes: Int
    ) {
        if (title.isBlank() || remindAt.isBlank()) {
            showToast("Enter a title and date/time", ToastKind.ERROR)
            return
        }
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            if (editId != null) {
                val existing = dao.getReminderById(editId)
                val updated = ReminderEntity(
                    id = editId,
                    title = capFirst(title),
                    description = description.trim().ifBlank { null }?.let { capFirst(it) },
                    remindAt = remindAt,
                    recurrence = recurrence,
                    intervalCount = max(1, intervalCount),
                    advanceMinutes = max(0, advanceMinutes),
                    isDone = existing?.isDone ?: false,
                    updatedAt = System.currentTimeMillis()
                )
                dao.updateReminder(updated)
                PocketNotificationManager.scheduleReminder(getApplication(), updated, workspaceName)
                showToast("Reminder updated & scheduled")
            } else {
                val draft = ReminderEntity(
                    title = capFirst(title),
                    description = description.trim().ifBlank { null }?.let { capFirst(it) },
                    remindAt = remindAt,
                    recurrence = recurrence,
                    intervalCount = max(1, intervalCount),
                    advanceMinutes = max(0, advanceMinutes)
                )
                val newId = dao.insertReminder(draft).toInt()
                PocketNotificationManager.scheduleReminder(
                    getApplication(),
                    draft.copy(id = newId),
                    workspaceName
                )
                showToast("Reminder created & scheduled")
            }
        }
    }

    fun completeReminder(reminder: ReminderEntity) {
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            dao.updateReminder(
                reminder.copy(
                    isDone = true,
                    completedAt = FormatUtils.nowDateTimeStr(),
                    updatedAt = System.currentTimeMillis()
                )
            )
            PocketNotificationManager.cancelReminder(getApplication(), reminder.id, workspaceName)
            if (reminder.recurrence != "none") {
                val nextAt = FormatUtils.advanceReminderDateTime(reminder.remindAt, reminder.recurrence, reminder.intervalCount)
                val nextDraft = ReminderEntity(
                    title = reminder.title,
                    description = reminder.description,
                    remindAt = nextAt,
                    recurrence = reminder.recurrence,
                    intervalCount = reminder.intervalCount,
                    advanceMinutes = reminder.advanceMinutes,
                    relatedType = reminder.relatedType,
                    relatedId = reminder.relatedId
                )
                val nextId = dao.insertReminder(nextDraft).toInt()
                PocketNotificationManager.scheduleReminder(
                    getApplication(),
                    nextDraft.copy(id = nextId),
                    workspaceName
                )
                showToast("Completed — next occurrence scheduled")
            } else {
                showToast("Reminder completed")
            }
        }
    }

    fun snoozeReminder(reminder: ReminderEntity, minutes: Int = 15) {
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            val nextTime = java.util.Date(System.currentTimeMillis() + minutes * 60_000L)
            val snoozed = reminder.copy(
                remindAt = FormatUtils.nowDateTimeStr(nextTime),
                advanceMinutes = 0,
                isDone = false,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateReminder(snoozed)
            PocketNotificationManager.scheduleReminder(getApplication(), snoozed, workspaceName)
            showToast("Reminder snoozed for $minutes min")
        }
    }

    fun reopenReminder(reminder: ReminderEntity) {
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            val reopened = reminder.copy(
                isDone = false,
                completedAt = null,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateReminder(reopened)
            PocketNotificationManager.scheduleReminder(getApplication(), reopened, workspaceName)
            showToast(getApplication<Application>().getString(R.string.assistant_cmd_toast_reopened))
        }
    }

    fun deleteReminder(id: Int) {
        val workspaceName = _activeProfile.value.name
        viewModelScope.launch {
            dao.deleteReminder(id)
            PocketNotificationManager.cancelReminder(getApplication(), id, workspaceName)
            showToast("Reminder deleted")
        }
    }

    // ---------------- Tasks (To-do) Mutations ----------------
    fun saveTodo(
        editId: Int?,
        title: String,
        description: String,
        dueAt: String?,
        priority: String,
        reminderEnabled: Boolean
    ) {
        if (title.isBlank()) {
            showToast("Enter a task title", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            if (editId != null) {
                val existing = uiState.value.todos.find { it.id == editId }
                dao.updateTodo(
                    TodoEntity(
                        id = editId,
                        title = capFirst(title),
                        description = description.trim().ifBlank { null }?.let { capFirst(it) },
                        dueAt = dueAt?.takeIf { it.isNotBlank() },
                        priority = priority,
                        reminderEnabled = reminderEnabled,
                        isDone = existing?.isDone ?: false,
                        completedAt = existing?.completedAt,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                showToast("Task updated")
            } else {
                dao.insertTodo(
                    TodoEntity(
                        title = capFirst(title),
                        description = description.trim().ifBlank { null }?.let { capFirst(it) },
                        dueAt = dueAt?.takeIf { it.isNotBlank() },
                        priority = priority,
                        reminderEnabled = reminderEnabled
                    )
                )
                showToast("Task added")
            }
        }
    }

    fun toggleTodo(todo: TodoEntity) {
        viewModelScope.launch {
            val nextDone = !todo.isDone
            dao.updateTodo(
                todo.copy(
                    isDone = nextDone,
                    completedAt = if (nextDone) FormatUtils.nowDateTimeStr() else null,
                    updatedAt = System.currentTimeMillis()
                )
            )
            showToast(if (nextDone) "Task completed" else "Task reopened")
        }
    }

    fun deleteTodo(id: Int) {
        viewModelScope.launch {
            dao.deleteTodo(id)
            showToast("Task deleted")
        }
    }

    // ---------------- Notes Mutations ----------------
    fun saveNote(
        editId: Int?,
        title: String,
        content: String,
        tagsInput: String,
        color: String,
        isPinned: Boolean
    ) {
        val cleanTags = tagsInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(20).joinToString(",")
        viewModelScope.launch {
            if (editId != null) {
                val existing = uiState.value.notes.find { it.id == editId }
                dao.updateNote(
                    NoteEntity(
                        id = editId,
                        title = title.trim().ifBlank { "Untitled note" }.let { capFirst(it) },
                        content = content.let { if (it.isNotBlank()) capFirst(it) else it },
                        tagsCsv = cleanTags,
                        color = color,
                        isPinned = isPinned,
                        isArchived = existing?.isArchived ?: false,
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                showToast("Note updated")
            } else {
                dao.insertNote(
                    NoteEntity(
                        title = title.trim().ifBlank { "Untitled note" }.let { capFirst(it) },
                        content = content.let { if (it.isNotBlank()) capFirst(it) else it },
                        tagsCsv = cleanTags,
                        color = color,
                        isPinned = isPinned
                    )
                )
                showToast("Note saved")
            }
        }
    }

    fun toggleNotePin(note: NoteEntity) {
        viewModelScope.launch {
            dao.updateNote(note.copy(isPinned = !note.isPinned, updatedAt = System.currentTimeMillis()))
            showToast(if (note.isPinned) "Note unpinned" else "Note pinned")
        }
    }

    fun toggleNoteArchive(note: NoteEntity) {
        viewModelScope.launch {
            dao.updateNote(note.copy(isArchived = !note.isArchived, updatedAt = System.currentTimeMillis()))
            showToast(if (note.isArchived) "Note restored" else "Note archived")
        }
    }

    fun deleteNote(id: Int) {
        viewModelScope.launch {
            dao.clearTransactionLinkedNoteId(id)
            dao.deleteNote(id)
            val current = _selectedDetailTx.value
            if (current != null && current.linkedNoteId == id) {
                _selectedDetailTx.value = current.copy(entity = current.entity.copy(linkedNoteId = null))
            }
            showToast("Note deleted")
        }
    }

    // ---------------- Settings & Backup/Export/PDF Mutations ----------------
    fun updateSettings(transform: (AppSettingsModel) -> AppSettingsModel) {
        val updated = transform(uiState.value.settings)
        FormatUtils.setConfig(updated.currency, updated.digits)
        viewModelScope.launch {
            dao.insertSetting(
                AppSettingEntity(
                    key = "app",
                    value = ExportBackupManager.serializeSettingsJson(updated),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun addCustomDropdownOption(dropdownKey: String, rawLabel: String): String? {
        val clean = capFirst(rawLabel.trim())
        if (clean.isBlank()) {
            showToast("Enter a custom label", ToastKind.ERROR)
            return null
        }
        val currentMap = uiState.value.settings.customDropdownOptions
        val existingList = currentMap[dropdownKey].orEmpty()
        val matched = existingList.firstOrNull { it.equals(clean, ignoreCase = true) }
        if (matched != null) {
            showToast("Selected existing option '$matched'")
            return matched
        }
        val nextList = existingList + clean
        val nextMap = currentMap.toMutableMap().apply { put(dropdownKey, nextList) }
        updateSettings { it.copy(customDropdownOptions = nextMap) }
        showToast("Added '$clean'")
        return clean
    }

    fun removeCustomDropdownOption(dropdownKey: String, optionValue: String) {
        val currentMap = uiState.value.settings.customDropdownOptions
        val existingList = currentMap[dropdownKey].orEmpty()
        val nextList = existingList.filterNot { it.equals(optionValue, ignoreCase = true) }
        val nextMap = currentMap.toMutableMap().apply {
            if (nextList.isEmpty()) remove(dropdownKey) else put(dropdownKey, nextList)
        }
        updateSettings { it.copy(customDropdownOptions = nextMap) }
        showToast("Removed '$optionValue'")
    }

    fun addQuickCategory(
        name: String,
        kind: String,
        parentId: Int? = null,
        onCreated: (Int) -> Unit = {}
    ) {
        val cleanName = capFirst(name.trim())
        if (cleanName.isBlank()) {
            showToast("Enter a category name", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val existingList = dao.getCategoriesList()
            val parent = parentId?.let { pid -> existingList.firstOrNull { it.id == pid } }
            val resolvedKind = parent?.kind ?: kind
            val duplicate = existingList.firstOrNull {
                it.parentId == parentId &&
                    it.kind.equals(resolvedKind, ignoreCase = true) &&
                    it.name.trim().equals(cleanName, ignoreCase = true)
            }
            val resultId = if (duplicate != null) {
                showToast("Selected existing category '${duplicate.name}'")
                duplicate.id
            } else {
                val maxOrder = existingList.maxOfOrNull { it.sortOrder } ?: 0
                val defaultColor = parent?.color ?: if (resolvedKind == "income") "#0B6B54" else "#2563EB"
                val defaultIcon = parent?.icon ?: if (resolvedKind == "income") "wallet" else "tag"
                val newId = dao.insertCategory(
                    CategoryEntity(
                        name = cleanName,
                        kind = resolvedKind,
                        parentId = parentId,
                        color = defaultColor,
                        icon = defaultIcon,
                        sortOrder = maxOrder + 1
                    )
                ).toInt()
                showToast(if (parentId != null) "Sub-category '$cleanName' added" else "Category '$cleanName' added")
                newId
            }
            withContext(Dispatchers.Main) {
                onCreated(resultId)
            }
        }
    }

    fun addQuickPerson(
        name: String,
        phone: String = "",
        kind: String = "personal",
        onCreated: (id: Int, cleanName: String, cleanPhone: String) -> Unit = { _, _, _ -> }
    ) {
        val cleanName = capFirst(name.trim())
        val cleanPhone = phone.trim()
        if (cleanName.isBlank()) {
            showToast("Enter a person's name", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val existing = dao.getPeopleList().firstOrNull {
                it.name.trim().equals(cleanName, ignoreCase = true)
            }
            val (resultId, resolvedName, resolvedPhone) = if (existing != null) {
                if (cleanPhone.isNotBlank() && existing.phone.isNullOrBlank()) {
                    dao.updatePerson(existing.copy(phone = cleanPhone, updatedAt = System.currentTimeMillis()))
                }
                showToast("Selected existing contact '${existing.name}'")
                Triple(existing.id, existing.name, existing.phone ?: cleanPhone)
            } else {
                val newId = dao.insertPerson(
                    PersonEntity(
                        name = cleanName,
                        kind = kind,
                        phone = cleanPhone.ifBlank { null }
                    )
                ).toInt()
                showToast("Added '$cleanName' to People")
                Triple(newId, cleanName, cleanPhone)
            }
            withContext(Dispatchers.Main) {
                onCreated(resultId, resolvedName, resolvedPhone)
            }
        }
    }

    fun addQuickGroupMember(
        groupId: Int,
        name: String,
        phone: String = "",
        onCreated: (participantId: Int) -> Unit = {}
    ) {
        val cleanName = capFirst(name.trim())
        val cleanPhone = phone.trim()
        if (cleanName.isBlank()) {
            showToast("Enter a member name", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val existingMembers = dao.getParticipantsByGroup(groupId)
            val duplicate = existingMembers.firstOrNull {
                it.name.trim().equals(cleanName, ignoreCase = true)
            }
            val participantId = if (duplicate != null) {
                showToast("Selected existing member '${duplicate.name}'")
                duplicate.id
            } else {
                val newCount = existingMembers.size + 1
                val equalShare = FinanceEngine.round2(100.0 / newCount.coerceAtLeast(1))
                val newId = dao.insertGroupParticipant(
                    GroupParticipantEntity(
                        groupId = groupId,
                        name = cleanName,
                        phone = cleanPhone.ifBlank { null },
                        sharePercent = equalShare,
                        isSelf = false,
                        initialPaid = 0.0
                    )
                ).toInt()
                // Also ensure person exists in People directory for future reuse
                val existingPerson = dao.getPeopleList().firstOrNull {
                    it.name.trim().equals(cleanName, ignoreCase = true)
                }
                if (existingPerson == null) {
                    dao.insertPerson(
                        PersonEntity(
                            name = cleanName,
                            kind = "friend",
                            phone = cleanPhone.ifBlank { null }
                        )
                    )
                }
                showToast("Added '$cleanName' to group")
                newId
            }
            withContext(Dispatchers.Main) {
                onCreated(participantId)
            }
        }
    }

    fun shareReportPdf(context: Context, report: GeneratedReportData) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pdfFile = ReportPdfGenerator.generatePdfFile(context, report)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    pdfFile
                )
                withContext(Dispatchers.Main) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, pdfFile.name)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(
                        Intent.createChooser(shareIntent, "Download / Share PDF Report").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    showToast("PDF report generated: ${pdfFile.name}")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast(e.message ?: "Could not generate PDF", ToastKind.ERROR)
                }
            }
        }
    }

    fun shareReportCsv(context: Context, report: GeneratedReportData) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val csvContent = ReportPdfGenerator.exportReportCsv(report)
                val filename = "pocket-manager-${report.module.id}-${FormatUtils.todayStr()}.csv"
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportDir, filename)
                outFile.writeText(csvContent, Charsets.UTF_8)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                withContext(Dispatchers.Main) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, filename)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(
                        Intent.createChooser(shareIntent, "Export CSV Report").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    showToast("CSV report ready: $filename")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast(e.message ?: "CSV export failed", ToastKind.ERROR)
                }
            }
        }
    }

    fun shareExportFile(context: Context, kind: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val state = uiState.value
                val today = FormatUtils.todayStr()
                val (filename, mimeType, content) = when (kind) {
                    "debts" -> Triple(
                        "pocket-manager-debts-$today.csv",
                        "text/csv",
                        ExportBackupManager.exportDebtsCsv(state.debts)
                    )
                    "goals" -> Triple(
                        "pocket-manager-goals-$today.csv",
                        "text/csv",
                        ExportBackupManager.exportGoalsCsv(state.goals)
                    )
                    "ics" -> Triple(
                        "pocket-manager-$today.ics",
                        "text/calendar",
                        ExportBackupManager.exportCalendarIcs(
                            reminders = state.reminders,
                            payments = dao.getRecurringPaymentsList()
                        )
                    )
                    "backup" -> Triple(
                        "pocket-manager-backup-$today.json",
                        "application/json",
                        ExportBackupManager.exportBackupJson(
                            dao = dao,
                            clientProjectDao = activeDatabaseInternal().clientProjectDao(),
                            templateAndInvestmentDao = activeDatabaseInternal().templateAndInvestmentDao()
                        )
                    )
                    else -> Triple(
                        "pocket-manager-transactions-$today.csv",
                        "text/csv",
                        ExportBackupManager.exportTransactionsCsv(state.txs)
                    )
                }

                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportDir, filename)
                outFile.writeText(content, Charsets.UTF_8)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )

                withContext(Dispatchers.Main) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, filename)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(
                        Intent.createChooser(shareIntent, "Export $filename").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    showToast("$filename ready to save or share")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast(e.message ?: "Export failed", ToastKind.ERROR)
                }
            }
        }
    }

    fun sendBackupToEmail(context: Context, onMissingEmail: (() -> Unit)? = null) {
        val currentAuth = _userAuth.value
        val fallbackEmail = uiState.value.settings.profileEmail.trim()
        val targetEmail = currentAuth.backupEmail.trim().ifBlank { fallbackEmail }

        if (targetEmail.isBlank() || !UserAuthManager.isValidEmail(targetEmail)) {
            showToast("Please set a Backup Email first", ToastKind.WARN)
            onMissingEmail?.invoke()
            return
        }

        val activeProf = _activeProfile.value
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val today = FormatUtils.todayStr()
                val backupFile = ExportBackupManager.createEmailBackupFile(
                    cacheDir = context.cacheDir,
                    dao = dao,
                    profileName = activeProf.name,
                    today = today
                )
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    backupFile
                )
                val nowFormatted = ExportBackupManager.formatBackupTimestamp()

                withContext(Dispatchers.Main) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_EMAIL, arrayOf(targetEmail))
                        putExtra(Intent.EXTRA_SUBJECT, "Pocket Manager Backup (${activeProf.name}) - $today")
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "Attached is the JSON backup for your Pocket Manager profile (${activeProf.name}). Save this email to restore your records anytime."
                        )
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(
                        Intent.createChooser(intent, "Send Backup to Email").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    _userAuth.value = userAuthManager.updateLastBackupSentAt(nowFormatted)
                    showToast("Backup ready to send to $targetEmail")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast(e.message ?: "Could not launch email app", ToastKind.ERROR)
                }
            }
        }
    }

    fun writeBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = ExportBackupManager.exportBackupJson(
                    dao = dao,
                    clientProjectDao = activeDatabaseInternal().clientProjectDao(),
                    templateAndInvestmentDao = activeDatabaseInternal().templateAndInvestmentDao()
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                withContext(Dispatchers.Main) {
                    showToast("Backup JSON saved to device")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast(e.message ?: "Could not save backup", ToastKind.ERROR)
                }
            }
        }
    }

    fun restoreBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                } ?: throw IllegalArgumentException("Could not read backup file")
                val importedCount = withAutoBackupSuppressed {
                    ExportBackupManager.restoreBackupJson(
                        dao = dao,
                        jsonContent = json,
                        isBusinessWorkspace = _activeProfile.value.isBusinessOrWorkWorkspace(),
                        clientProjectDao = activeDatabaseInternal().clientProjectDao(),
                        templateAndInvestmentDao = activeDatabaseInternal().templateAndInvestmentDao()
                    )
                }
                syncRestoredReminderSettingsFromDao(dao)
                DriveSyncPrefs.setLocalLastModified(getApplication(), _activeProfile.value.id, System.currentTimeMillis())
                refreshDriveSyncStatus()
                withContext(Dispatchers.Main) {
                    showToast("Restore complete — ${FormatUtils.bn(importedCount)} records imported")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast(e.message ?: "Restore failed", ToastKind.ERROR)
                }
            }
        }
    }

    // ---------------- Google Drive Cloud Backup & Restore (appDataFolder) ----------------
    fun backupToGoogleDrive(
        context: Context,
        onAuthIntentNeeded: ((Intent) -> Unit)? = null
    ) {
        if (_isDriveSyncing.value) return
        val currentAuth = _userAuth.value
        if (!currentAuth.isGoogleConnected) {
            showToast("Please connect your Google Account first", ToastKind.WARN)
            return
        }

        val activeProf = _activeProfile.value
        _isDriveSyncing.value = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val nowMs = System.currentTimeMillis()
                val deviceId = DriveSyncPrefs.getOrCreateDeviceId(context)
                val deviceModel = DriveSyncPrefs.getDeviceModel()
                val jsonContent = ExportBackupManager.exportBackupJson(
                    dao = dao,
                    clientProjectDao = activeDatabaseInternal().clientProjectDao(),
                    templateAndInvestmentDao = activeDatabaseInternal().templateAndInvestmentDao()
                )
                val uploadedFile = GoogleDriveBackupManager.uploadProfileBackup(
                    context = context,
                    profileId = activeProf.id,
                    jsonContent = jsonContent,
                    fallbackEmail = currentAuth.googleEmail,
                    deviceId = deviceId,
                    deviceModel = deviceModel,
                    updatedAtMillis = nowMs
                )
                val syncedTs = uploadedFile.effectiveTimestampMillis.takeIf { it > 0L } ?: nowMs
                DriveSyncPrefs.setLastSyncedCloudMetadata(
                    context = context,
                    profileId = activeProf.id,
                    timestampMs = syncedTs,
                    deviceModel = deviceModel
                )
                val stamp = uploadedFile.friendlyTimeLabel.ifBlank {
                    GoogleDriveBackupManager.formatFriendlyTimestamp(syncedTs)
                }
                val updatedAuth = userAuthManager.updateLastDriveBackupAt(stamp)

                withContext(Dispatchers.Main) {
                    _userAuth.value = updatedAuth
                    _isDriveSyncing.value = false
                    refreshDriveSyncStatus(isBgSyncing = false)
                    showToast("Cloud backup saved to Google Drive (${activeProf.name} profile)")
                }
            } catch (e: DriveAuthPermissionException) {
                withContext(Dispatchers.Main) {
                    _isDriveSyncing.value = false
                    showToast(e.message ?: "Google Drive permission required", ToastKind.WARN)
                    e.recoveryIntent?.let { intent -> onAuthIntentNeeded?.invoke(intent) }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _isDriveSyncing.value = false
                    showToast(e.message ?: "Google Drive backup failed", ToastKind.ERROR)
                }
            }
        }
    }

    fun restoreFromGoogleDrive(
        context: Context,
        onAuthIntentNeeded: ((Intent) -> Unit)? = null
    ) {
        if (_isDriveSyncing.value) return
        val currentAuth = _userAuth.value
        if (!currentAuth.isGoogleConnected) {
            showToast("Please connect your Google Account first", ToastKind.WARN)
            return
        }

        val activeProf = _activeProfile.value
        _isDriveSyncing.value = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val found = GoogleDriveBackupManager.findProfileBackupFile(
                    context = context,
                    profileId = activeProf.id,
                    fallbackEmail = currentAuth.googleEmail
                )
                withContext(Dispatchers.Main) {
                    _isDriveSyncing.value = false
                    if (found == null) {
                        val expectedName = GoogleDriveBackupManager.backupFileName(activeProf.id)
                        showToast(
                            "No Google Drive backup found for '${activeProf.name}' profile ($expectedName)",
                            ToastKind.WARN
                        )
                    } else {
                        _pendingDriveRestoreFile.value = found
                    }
                }
            } catch (e: DriveAuthPermissionException) {
                withContext(Dispatchers.Main) {
                    _isDriveSyncing.value = false
                    showToast(e.message ?: "Google Drive permission required", ToastKind.WARN)
                    e.recoveryIntent?.let { intent -> onAuthIntentNeeded?.invoke(intent) }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _isDriveSyncing.value = false
                    showToast(e.message ?: "Could not check Google Drive backup", ToastKind.ERROR)
                }
            }
        }
    }

    fun confirmRestoreFromGoogleDrive(
        context: Context,
        onAuthIntentNeeded: ((Intent) -> Unit)? = null
    ) {
        val pendingFile = _pendingDriveRestoreFile.value
        _pendingDriveRestoreFile.value = null
        if (_isDriveSyncing.value) return

        val currentAuth = _userAuth.value
        val activeProf = _activeProfile.value
        _isDriveSyncing.value = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val jsonContent = GoogleDriveBackupManager.downloadProfileBackup(
                    context = context,
                    profileId = activeProf.id,
                    knownFileId = pendingFile?.id,
                    fallbackEmail = currentAuth.googleEmail
                )
                val (_, jsonDeviceModel, jsonUpdatedAt) =
                    GoogleDriveBackupManager.extractSyncMetadataFromJson(jsonContent)
                val importedCount = withAutoBackupSuppressed {
                    ExportBackupManager.restoreBackupJson(
                        dao = dao,
                        jsonContent = jsonContent,
                        isBusinessWorkspace = activeProf.isBusinessOrWorkWorkspace(),
                        clientProjectDao = activeDatabaseInternal().clientProjectDao(),
                        templateAndInvestmentDao = activeDatabaseInternal().templateAndInvestmentDao()
                    )
                }
                val syncedTs = maxOf(
                    pendingFile?.effectiveTimestampMillis ?: 0L,
                    jsonUpdatedAt,
                    System.currentTimeMillis()
                )
                val resolvedDevice = pendingFile?.deviceModel?.takeIf { it.isNotBlank() }
                    ?: jsonDeviceModel.ifBlank { "Google Drive" }
                DriveSyncPrefs.setLastSyncedCloudMetadata(
                    context = context,
                    profileId = activeProf.id,
                    timestampMs = syncedTs,
                    deviceModel = resolvedDevice
                )
                DriveSyncPrefs.setLocalLastModified(context, activeProf.id, syncedTs)
                val updatedAuth = userAuthManager.updateLastDriveBackupAt(
                    GoogleDriveBackupManager.formatFriendlyTimestamp(syncedTs)
                )

                syncRestoredReminderSettingsFromDao(dao)
                withContext(Dispatchers.Main) {
                    _userAuth.value = updatedAuth
                    _isDriveSyncing.value = false
                    refreshDriveSyncStatus()
                    showToast(
                        "Restored ${FormatUtils.bn(importedCount)} records from Google Drive into '${activeProf.name}' profile"
                    )
                }
            } catch (e: DriveAuthPermissionException) {
                withContext(Dispatchers.Main) {
                    _isDriveSyncing.value = false
                    showToast(e.message ?: "Google Drive permission required", ToastKind.WARN)
                    e.recoveryIntent?.let { intent -> onAuthIntentNeeded?.invoke(intent) }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _isDriveSyncing.value = false
                    showToast(e.message ?: "Google Drive restore failed", ToastKind.ERROR)
                }
            }
        }
    }

    fun dismissDriveRestoreDialog() {
        _pendingDriveRestoreFile.value = null
    }

    // ---------------- Data Management & Selective / Full Clear ----------------
    fun clearSpecificDataModule(moduleKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            when (moduleKey) {
                "transactions" -> {
                    dao.clearTransactions()
                    withContext(Dispatchers.Main) { showToast("All transactions cleared") }
                }
                "budgets" -> {
                    dao.clearBudgetItems()
                    dao.clearBudgets()
                    withContext(Dispatchers.Main) { showToast("All budgets cleared") }
                }
                "debts" -> {
                    dao.clearDebtPayments()
                    dao.clearSmsLogs()
                    dao.clearDebts()
                    withContext(Dispatchers.Main) { showToast("All debts, payments & SMS logs cleared") }
                }
                "groups" -> {
                    dao.clearSettlements()
                    dao.clearGroupExpenses()
                    dao.clearGroupParticipants()
                    dao.clearSplitGroups()
                    withContext(Dispatchers.Main) { showToast("All split groups, expenses & settlements cleared") }
                }
                "goals" -> {
                    dao.clearGoalTransactions()
                    dao.clearGoals()
                    withContext(Dispatchers.Main) { showToast("All savings goals & goal transactions cleared") }
                }
                "recurring" -> {
                    dao.clearAllTransactionRecurringRefs()
                    dao.clearRecurringPayments()
                    withContext(Dispatchers.Main) { showToast("All recurring payment schedules cleared") }
                }
                "personal" -> {
                    dao.clearChecklistItems()
                    dao.clearChecklists()
                    dao.clearNotes()
                    dao.clearTodos()
                    dao.clearReminders()
                    withContext(Dispatchers.Main) { showToast("All notes, todos, checklists & reminders cleared") }
                }
                "detected" -> {
                    dao.clearDetectedPayments()
                    withContext(Dispatchers.Main) { showToast("All detected payment alerts cleared") }
                }
                "people" -> {
                    dao.clearTransactionPersonRefs()
                    dao.clearDebtPersonRefs()
                    dao.clearRecurringPersonRefs()
                    dao.clearPeople()
                    withContext(Dispatchers.Main) { showToast("All contacts / people cleared") }
                }
            }
        }
    }

    fun clearAllAppData(reseedDefaults: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearDetectedPayments()
            dao.clearChecklistItems()
            dao.clearChecklists()
            dao.clearSmsLogs()
            dao.clearDebtPayments()
            dao.clearDebts()
            dao.clearSettlements()
            dao.clearGroupExpenses()
            dao.clearGroupParticipants()
            dao.clearSplitGroups()
            dao.clearGoalTransactions()
            dao.clearGoals()
            dao.clearBudgetItems()
            dao.clearBudgets()
            dao.clearTransactions()
            dao.clearRecurringPayments()
            dao.clearPeople()
            dao.clearReminders()
            dao.clearTodos()
            dao.clearNotes()
            dao.clearAccounts()
            dao.clearCategories()

            if (reseedDefaults) {
                PocketDatabase.seedInitialDataIfEmpty(dao, forceReseed = true)
                // Keep accounts at 0 opening balance on fresh reset while preserving default categories & starter accounts
                val seededAccounts = dao.getAccountsList()
                for (acc in seededAccounts) {
                    dao.updateAccount(acc.copy(openingBalance = 0.0))
                }
                dao.clearChecklistItems()
                dao.clearChecklists()
            }

            withContext(Dispatchers.Main) {
                showToast("All app data has been reset")
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
private data class UiMeta(
    val toasts: List<ToastMessage>,
    val profiles: List<ProfileMetadata>,
    val activeProfile: ProfileMetadata,
    val userAuth: UserAuthState,
    val featureFlags: FeatureFlags
)
