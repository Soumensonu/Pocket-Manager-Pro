package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.AppLockTimeout
import com.example.data.FamilyMemberEntity
import com.example.domain.AutoPaymentDetectorConfig
import com.example.domain.DigitStyle
import com.example.domain.FormatUtils
import com.example.domain.GitHubUpdateManager
import com.example.domain.GoogleDriveBackupManager
import com.example.domain.InstallLaunchResult
import com.example.domain.OtaUpdateState
import com.example.domain.ReminderLanguage
import com.example.domain.ReminderTemplates
import com.example.domain.aiimport.GeminiAiConfigStore
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppScreen
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.SettingsSection
import com.example.viewmodel.requestDeleteCategory

private val CAT_COLORS = listOf(
    "#0b6b54", "#12866a", "#2f9e7d", "#37d0a0", "#e8a33d", "#b45309",
    "#e2574c", "#be123c", "#7c3aed", "#0e7490", "#1d4ed8", "#334155"
)
private val CAT_ICONS = listOf(
    "folder", "tag", "party-popper", "shopping-basket", "shopping-bag",
    "car", "graduation-cap", "heart-pulse", "house", "laptop", "store", "coins", "gift", "utensils"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoriesScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    var modalOpen by remember { mutableStateOf(false) }
    var editCategoryId by remember { mutableStateOf<Int?>(null) }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("expense") }
    var parentId by remember { mutableStateOf<Int?>(null) }
    var color by remember { mutableStateOf("#0b6b54") }
    var icon by remember { mutableStateOf("folder") }

    val expenseTree = state.categories.filter { it.kind == "expense" }
    val incomeTree = state.categories.filter { it.kind == "income" }
    val totalSubs = state.categories.sumOf { it.children.size }

    val spendByCat = remember(state.txs) {
        val map = HashMap<Int, Double>()
        state.txs.filter { it.type == "expense" && it.categoryId != null }.forEach { t ->
            val id = t.categoryId!!
            map[id] = (map[id] ?: 0.0) + t.amount
        }
        map
    }

    val incomeByCat = remember(state.txs) {
        val map = HashMap<Int, Double>()
        state.txs.filter { it.type == "income" && it.categoryId != null }.forEach { t ->
            val id = t.categoryId!!
            map[id] = (map[id] ?: 0.0) + t.amount
        }
        map
    }

    PocketSpeedDialFab(
        fabTestTag = "categories_speed_dial_fab",
        contentDescription = "New category",
        actions = listOf(
            SpeedDialAction(
                label = "New Main Category",
                subLabel = "Create a top-level income or expense group",
                icon = Icons.Default.CreateNewFolder,
                accentColor = Color(0xFF0B6B54),
                testTag = "add_main_category_button",
                onClick = {
                    editCategoryId = null
                    name = ""; kind = "expense"; parentId = null; color = "#0b6b54"; icon = "folder"
                    modalOpen = true
                }
            ),
            SpeedDialAction(
                label = "New Sub-category",
                subLabel = "Add a bucket inside a main category",
                icon = Icons.Default.AccountTree,
                accentColor = Color(0xFF12866A),
                testTag = "add_sub_category_button",
                onClick = {
                    editCategoryId = null
                    name = ""; kind = "expense"; parentId = expenseTree.firstOrNull()?.id; color = "#12866a"; icon = "tag"
                    modalOpen = true
                }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Main categories",
                value = FormatUtils.bn(state.categories.size),
                sub = "Income & expense",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Sub-categories",
                value = FormatUtils.bn(totalSubs),
                sub = "Bucket level tracking",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
        }

        listOf(
            Triple("Expense categories", expenseTree, spendByCat),
            Triple("Income categories", incomeTree, incomeByCat)
        ).forEach { (sectionTitle, tree, totalsMap) ->
            Panel {
                PanelHead(
                    title = sectionTitle,
                    sub = "${FormatUtils.bn(tree.size)} main · ${FormatUtils.bn(tree.sumOf { it.children.size })} sub"
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    tree.forEach { main ->
                        val mainSum = (totalsMap[main.id] ?: 0.0) + main.children.sumOf { totalsMap[it.id] ?: 0.0 }
                        val catCol = parseHexColor(main.color)

                        WellBox(padding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(catCol),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PocketIco(name = main.icon, size = 16.dp, tint = Color.White)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(main.name, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.ink900)
                                    Text("Total ${FormatUtils.money(mainSum)}", fontFamily = SpaceGroteskFontFamily, fontSize = 11.5.sp, color = c.ink600)
                                }
                                IconButton(
                                    onClick = {
                                        editCategoryId = null
                                        name = ""; kind = main.kind; parentId = main.id; color = main.color; icon = "tag"
                                        modalOpen = true
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Add sub-category", tint = c.brand600, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        editCategoryId = main.id
                                        name = main.name; kind = main.kind; parentId = null; color = main.color; icon = main.icon
                                        modalOpen = true
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit category", tint = c.ink600, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.requestDeleteCategory(main.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete category", tint = c.coral, modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                main.children.forEach { sub ->
                                    val subAmt = totalsMap[sub.id] ?: 0.0
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(c.paper50)
                                            .border(1.dp, c.ink900.copy(alpha = 0.1f), CircleShape)
                                            .clickable {
                                                editCategoryId = sub.id
                                                name = sub.name
                                                kind = sub.kind
                                                parentId = sub.parentId
                                                color = sub.color
                                                icon = sub.icon
                                                modalOpen = true
                                            }
                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(parseHexColor(sub.color)))
                                        Text(sub.name, fontFamily = PlusJakartaFontFamily, fontSize = 11.sp, color = c.ink800)
                                        if (subAmt > 0) {
                                            Text(
                                                text = FormatUtils.money(subAmt, compact = true),
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                color = c.brand600
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove ${sub.name}",
                                            tint = c.ink600,
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clickable { viewModel.requestDeleteCategory(sub.id) }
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

    PocketModal(
        open = modalOpen,
        onClose = { modalOpen = false },
        title = when {
            editCategoryId != null && parentId != null -> "Edit sub-category"
            editCategoryId != null -> "Edit main category"
            parentId != null -> "New sub-category"
            else -> "New main category"
        },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { modalOpen = false })
            PocketBtn(
                text = if (editCategoryId != null) "Save" else "Add",
                onClick = {
                    viewModel.saveCategory(
                        editId = editCategoryId,
                        name = name,
                        kind = kind,
                        parentId = parentId,
                        color = color,
                        icon = icon
                    )
                    modalOpen = false
                }
            )
        }
    ) {
        if (parentId == null) {
            PocketField(label = "Type") {
                SegmentedControl(
                    value = kind,
                    onChange = { kind = it },
                    options = listOf(
                        SegmentOption("expense", "Expense"),
                        SegmentOption("income", "Income")
                    )
                )
            }
        }
        PocketField(label = "Parent category", hint = "Leave as Main to create a top-level category") {
            PocketSelect(
                value = parentId,
                onValueChange = { parentId = it },
                options = listOf(SelectOption<Int?>(null, "— Main category —")) +
                    state.categories
                        .filter { it.id != editCategoryId }
                        .map { SelectOption<Int?>(it.id, "${it.kind.uppercase()} · ${it.name}") }
            )
        }
        PocketField(label = "Name") {
            PocketInput(
                value = name,
                onValueChange = { name = it },
                placeholder = "e.g. Entertainment",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
            )
        }
        PocketField(label = "Colour") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CAT_COLORS.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(parseHexColor(hex))
                            .border(if (color == hex) 2.dp else 0.dp, c.ink900, RoundedCornerShape(8.dp))
                            .clickable { color = hex }
                    )
                }
            }
        }
        PocketField(label = "Icon") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CAT_ICONS.forEach { ic ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (icon == ic) c.brand50 else c.paper200)
                            .clickable { icon = ic },
                        contentAlignment = Alignment.Center
                    ) {
                        PocketIco(name = ic, size = 15.dp, tint = if (icon == ic) c.brand700 else c.ink600)
                    }
                }
            }
        }
    }
}

// ============================================================================
// SETTINGS & BACKUP SCREEN
// ============================================================================

private data class SettingsProfileIconOption(
    val key: String,
    val label: String,
    val vector: androidx.compose.ui.graphics.vector.ImageVector
)

private val SETTINGS_PROFILE_ICONS = listOf(
    SettingsProfileIconOption("person", "Personal", Icons.Default.Person),
    SettingsProfileIconOption("business", "Business", Icons.Default.Work),
    SettingsProfileIconOption("family", "Family", Icons.Default.Groups),
    SettingsProfileIconOption("store", "Store", Icons.Default.Storefront),
    SettingsProfileIconOption("wallet", "Wallet", Icons.Default.AccountBalanceWallet)
)

private fun resolveSettingsProfileIcon(iconKey: String): androidx.compose.ui.graphics.vector.ImageVector {
    return SETTINGS_PROFILE_ICONS.find { it.key == iconKey.lowercase().trim() }?.vector
        ?: Icons.Default.Person
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val context = LocalContext.current
    val st = state.settings

    val auth = state.userAuth
    val isDriveSyncing by viewModel.isDriveSyncing.collectAsState()
    val driveSyncStatus by viewModel.driveSyncStatus.collectAsState()
    val pendingDriveRestoreFile by viewModel.pendingDriveRestoreFile.collectAsState()
    val hasBiometricHw = remember { com.example.data.UserAuthManager.isBiometricHardwareAvailable(context) }
    val merchantRulesStore = remember(context) { com.example.domain.statement.MerchantRulesStore(context) }
    var merchantRulesOpen by remember { mutableStateOf(false) }
    var merchantRuleCount by remember(merchantRulesOpen) { mutableStateOf(merchantRulesStore.loadRules().size) }

    var name by remember(st.profileName, auth.userName) {
        mutableStateOf(auth.userName.ifBlank { st.profileName })
    }
    var email by remember(st.profileEmail, auth.backupEmail) {
        mutableStateOf(auth.backupEmail.ifBlank { st.profileEmail })
    }
    var phone by remember(st.profilePhone, auth.mobileNumber) {
        mutableStateOf(auth.mobileNumber.ifBlank { st.profilePhone })
    }
    var businessSubtitle by remember(st.businessSubtitle, state.activeProfile.id) {
        mutableStateOf(st.businessSubtitle)
    }
    val customTemplates by viewModel.customReminderTemplates.collectAsState()

    // User Identity & App Lock Modal States
    var editIdentityModalOpen by remember { mutableStateOf(false) }
    var editUserName by remember { mutableStateOf("") }
    var editUserMobile by remember { mutableStateOf("") }
    var editUserEmail by remember { mutableStateOf("") }
    var identityError by remember { mutableStateOf<String?>(null) }

    var changePinModalOpen by remember { mutableStateOf(false) }
    var newPinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var pinModalError by remember { mutableStateOf<String?>(null) }

    // Multi-Profile Modal States
    var createProfileModalOpen by remember { mutableStateOf(false) }
    var newProfName by remember { mutableStateOf("") }
    var newProfIcon by remember { mutableStateOf("business") }
    var newProfType by remember { mutableStateOf(com.example.data.ProfileMetadata.TYPE_BUSINESS) }

    var editingProfile by remember { mutableStateOf<com.example.data.ProfileMetadata?>(null) }
    var editProfName by remember { mutableStateOf("") }
    var editProfIcon by remember { mutableStateOf("person") }
    var editProfType by remember { mutableStateOf(com.example.data.ProfileMetadata.TYPE_PERSONAL) }

    var pendingDeleteProfile by remember { mutableStateOf<com.example.data.ProfileMetadata?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.writeBackupToUri(context, uri)
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.restoreBackupFromUri(context, uri)
        }
    }

    var googleSignInLoading by remember { mutableStateOf(false) }
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        googleSignInLoading = false
        val parsed = com.example.data.UserAuthManager.parseGoogleSignInIntent(activityResult.data)
        parsed.onSuccess { acct ->
            viewModel.onGoogleAccountConnected(
                displayName = acct.displayName.orEmpty(),
                email = acct.email.orEmpty(),
                photoUrl = acct.photoUrl?.toString().orEmpty()
            )
        }.onFailure { err ->
            val msg = err.message ?: "Google Sign-In could not be completed."
            viewModel.showToast(msg, com.example.viewmodel.ToastKind.WARN)
        }
    }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        viewModel.showToast(if (granted) "Device notifications enabled" else "Notification permission not granted")
    }

    var detectorEnabled by remember {
        mutableStateOf(AutoPaymentDetectorConfig.isDetectorEnabled(context))
    }
    var autoLogEnabled by remember {
        mutableStateOf(AutoPaymentDetectorConfig.isAutoLogEnabled(context))
    }
    var notifListenerGranted by remember {
        mutableStateOf(AutoPaymentDetectorConfig.isNotificationListenerEnabled(context))
    }
    var smsPermissionGranted by remember {
        mutableStateOf(AutoPaymentDetectorConfig.hasSmsPermissions(context))
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = (result[Manifest.permission.RECEIVE_SMS] == true) &&
            (result[Manifest.permission.READ_SMS] == true)
        smsPermissionGranted = granted || AutoPaymentDetectorConfig.hasSmsPermissions(context)
        viewModel.showToast(
            if (smsPermissionGranted) "Bank SMS auto-detection permission granted"
            else "SMS permission denied — you can still use Notification Access",
            if (smsPermissionGranted) com.example.viewmodel.ToastKind.SUCCESS else com.example.viewmodel.ToastKind.WARN
        )
    }

    val geminiConfigStore = remember(context) { GeminiAiConfigStore(context) }
    var geminiConfigured by remember { mutableStateOf(geminiConfigStore.isReadyForGeneration()) }
    var geminiKeyInvalidated by remember { mutableStateOf(geminiConfigStore.isKeyInvalidated()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifListenerGranted = AutoPaymentDetectorConfig.isNotificationListenerEnabled(context)
                smsPermissionGranted = AutoPaymentDetectorConfig.hasSmsPermissions(context)
                geminiConfigured = geminiConfigStore.isReadyForGeneration()
                geminiKeyInvalidated = geminiConfigStore.isKeyInvalidated()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    hasNotifPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val initials = remember(name) {
        name.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.take(1).uppercase() }.ifBlank { "PM" }
    }

    val activeSection by viewModel.activeSettingsSection.collectAsState()
    val otaState by GitHubUpdateManager.state.collectAsState()
    val dockScreens by viewModel.bottomDockScreens.collectAsState()
    var quickSwitchModalOpen by remember { mutableStateOf(false) }

    // Family Members (Personal) / Staff, Assets & Projects (Business) Add / Edit Modal State
    val isBusinessWorkspace = state.activeProfile.isBusinessOrWorkWorkspace()
    var familyModalOpen by remember { mutableStateOf(false) }
    var editingFamilyMember by remember { mutableStateOf<FamilyMemberEntity?>(null) }
    var fmNameInput by remember { mutableStateOf("") }
    var fmRelationInput by remember { mutableStateOf("Other") }
    val relationshipPresets = remember(isBusinessWorkspace) {
        if (isBusinessWorkspace) {
            listOf(
                "Staff / Employee",
                "Machine / Equipment",
                "Vehicle",
                "Project / Site",
                "Shop / Branch",
                "Material / Item",
                "Other"
            )
        } else {
            listOf("Myself", "Father", "Mother", "Wife", "Husband", "Son", "Daughter", "Other")
        }
    }

    data class ClearModuleSpec(
        val key: String,
        val title: String,
        val subtitle: String,
        val count: Int
    )

    val personalCount = state.notes.size + state.todos.size + state.checklists.size + state.reminders.size
    val clearModules = listOf(
        ClearModuleSpec(
            key = "transactions",
            title = "Transactions (${FormatUtils.bn(state.txs.size)})",
            subtitle = "Clears all income, expense and transfer entries",
            count = state.txs.size
        ),
        ClearModuleSpec(
            key = "budgets",
            title = "Budgets (${FormatUtils.bn(state.budgets.size)})",
            subtitle = "Clears all budget plans and sub-category allocations",
            count = state.budgets.size
        ),
        ClearModuleSpec(
            key = "debts",
            title = "Debts & Payments (${FormatUtils.bn(state.debts.size)})",
            subtitle = "Clears all receivables, payables, payment history and SMS logs",
            count = state.debts.size
        ),
        ClearModuleSpec(
            key = "groups",
            title = "Split Groups & Settlements (${FormatUtils.bn(state.groups.size)})",
            subtitle = "Clears all shared groups, members, group expenses and settlements",
            count = state.groups.size
        ),
        ClearModuleSpec(
            key = "goals",
            title = "Savings Goals (${FormatUtils.bn(state.goals.size)})",
            subtitle = "Clears all savings goals and deposit / withdrawal history",
            count = state.goals.size
        ),
        ClearModuleSpec(
            key = "recurring",
            title = "Recurring Payments (${FormatUtils.bn(state.recurringPayments.size)})",
            subtitle = "Clears all subscriptions, EMIs and recurring bill schedules",
            count = state.recurringPayments.size
        ),
        ClearModuleSpec(
            key = "personal",
            title = "Personal Tools (${FormatUtils.bn(personalCount)})",
            subtitle = "Clears all notes, to-do tasks, checklists and reminders",
            count = personalCount
        ),
        ClearModuleSpec(
            key = "detected",
            title = "Detected Payments (${FormatUtils.bn(state.detectedPayments.size)})",
            subtitle = "Clears pending auto-detected SMS / UPI payment alerts",
            count = state.detectedPayments.size
        ),
        ClearModuleSpec(
            key = "people",
            title = "People / Contacts (${FormatUtils.bn(state.people.size)})",
            subtitle = "Clears saved contacts while keeping existing ledger entries",
            count = state.people.size
        )
    )

    var pendingClearSpec by remember { mutableStateOf<ClearModuleSpec?>(null) }
    var confirmClearAllOpen by remember { mutableStateOf(false) }

    val anyDriveSyncActive = isDriveSyncing || driveSyncStatus.isBackgroundSyncing
    val driveCategoryBadgeText = when {
        !auth.isGoogleConnected -> "Local & Email"
        anyDriveSyncActive -> "Syncing..."
        driveSyncStatus.hasPendingBackup -> "Pending Sync"
        driveSyncStatus.autoBackupEnabled -> "Auto-Backup On"
        else -> "Drive Ready"
    }
    val driveCategoryBadgeTone = when {
        !auth.isGoogleConnected -> BadgeTone.NEUTRAL
        anyDriveSyncActive -> BadgeTone.BRAND
        driveSyncStatus.hasPendingBackup -> BadgeTone.WARN
        else -> BadgeTone.GOOD
    }

    val hasOtaUpdate = otaState is OtaUpdateState.UpdateAvailable || otaState is OtaUpdateState.ReadyToInstall
    val otaBadgeText = when (val s = otaState) {
        is OtaUpdateState.UpdateAvailable -> "Update ${s.release.tagName}"
        is OtaUpdateState.ReadyToInstall -> "Install Ready"
        is OtaUpdateState.Downloading -> "${s.progressPercent}%"
        else -> "v${GitHubUpdateManager.installedVersionName}"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (activeSection == null) {
            // ================================================================
            // MAIN SETTINGS HUB: Active Workspace Card + Folder Navigation Cards
            // ================================================================
            Panel(padded = false) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF10312A), Color(0xFF08130F), Color(0xFF14372E))
                            )
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(parseHexColor(st.avatarColor))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                color = Color.White
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = state.activeProfile.name,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = Color.White
                                )
                                PocketBadge(
                                    text = if (isBusinessWorkspace) "Business / Work" else "Personal",
                                    tone = if (isBusinessWorkspace) BadgeTone.WARN else BadgeTone.GOOD
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${auth.userName.ifBlank { st.profileName }.ifBlank { "Primary Owner" }} · ${
                                    auth.backupEmail.ifBlank { st.profileEmail }.ifBlank { state.activeProfile.dbName }
                                }",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PocketBadge(
                                    text = "${FormatUtils.bn(state.txs.size)} transactions · ${FormatUtils.bn(state.accounts.size)} accounts",
                                    tone = BadgeTone.BRAND
                                )
                                PocketBadge(
                                    text = "${FormatUtils.bn(state.profiles.size)} profile(s)",
                                    tone = BadgeTone.DARK
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PocketBtn(
                            text = "Switch Profile",
                            size = BtnSize.SM,
                            variant = BtnVariant.NEUTRAL,
                            modifier = Modifier.weight(1f),
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            onClick = { quickSwitchModalOpen = true }
                        )
                        PocketBtn(
                            text = "+ New Profile",
                            size = BtnSize.SM,
                            variant = BtnVariant.PRIMARY,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                newProfName = ""
                                newProfType = com.example.data.ProfileMetadata.TYPE_BUSINESS
                                newProfIcon = "business"
                                createProfileModalOpen = true
                            }
                        )
                    }
                }
            }

            SettingsHubNavCard(
                title = SettingsSection.ACCOUNT_SECURITY.title,
                sub = SettingsSection.ACCOUNT_SECURITY.subtitle,
                iconVector = Icons.Default.Security,
                badgeText = if (auth.appLockEnabled) "PIN · ${auth.appLockTimeout.shortLabel}" else if (auth.isGoogleConnected) "Google Linked" else null,
                badgeTone = if (auth.appLockEnabled || auth.isGoogleConnected) BadgeTone.GOOD else BadgeTone.NEUTRAL,
                testTag = "settings_hub_account_security",
                onClick = { viewModel.openSettingsSection(SettingsSection.ACCOUNT_SECURITY) }
            )

            SettingsHubNavCard(
                title = SettingsSection.WORKSPACES_CATEGORIES.title,
                sub = SettingsSection.WORKSPACES_CATEGORIES.subtitle,
                iconVector = Icons.Default.ManageAccounts,
                badgeText = "${FormatUtils.bn(state.profiles.size)} Profiles · ${FormatUtils.bn(state.categories.size)} Cats",
                badgeTone = BadgeTone.BRAND,
                testTag = "settings_hub_workspaces_categories",
                onClick = { viewModel.openSettingsSection(SettingsSection.WORKSPACES_CATEGORIES) }
            )

            SettingsHubNavCard(
                title = SettingsSection.CLOUD_BACKUP_EXPORT.title,
                sub = SettingsSection.CLOUD_BACKUP_EXPORT.subtitle,
                iconVector = Icons.Default.CloudUpload,
                badgeText = driveCategoryBadgeText,
                badgeTone = driveCategoryBadgeTone,
                testTag = "settings_hub_cloud_backup_export",
                onClick = { viewModel.openSettingsSection(SettingsSection.CLOUD_BACKUP_EXPORT) }
            )

            SettingsHubNavCard(
                title = SettingsSection.PREFERENCES_ALERTS.title,
                sub = SettingsSection.PREFERENCES_ALERTS.subtitle,
                iconVector = Icons.Default.Tune,
                badgeText = "${st.currency} · ${st.theme.replaceFirstChar { it.uppercase() }}",
                badgeTone = BadgeTone.NEUTRAL,
                testTag = "settings_hub_preferences_alerts",
                onClick = { viewModel.openSettingsSection(SettingsSection.PREFERENCES_ALERTS) }
            )

            SettingsHubNavCard(
                title = SettingsSection.CUSTOMIZE_FEATURES.title,
                sub = SettingsSection.CUSTOMIZE_FEATURES.subtitle,
                iconVector = Icons.Default.DashboardCustomize,
                badgeText = "${FormatUtils.bn(state.featureFlags.enabledCount)}/${FormatUtils.bn(state.featureFlags.totalCount)} ON",
                badgeTone = if (state.featureFlags.allEnabled) BadgeTone.GOOD else BadgeTone.BRAND,
                testTag = "settings_hub_customize_features",
                onClick = { viewModel.openSettingsSection(SettingsSection.CUSTOMIZE_FEATURES) }
            )

            SettingsHubNavCard(
                title = SettingsSection.DATA_MANAGEMENT.title,
                sub = SettingsSection.DATA_MANAGEMENT.subtitle,
                iconVector = Icons.Default.DeleteSweep,
                badgeText = "${FormatUtils.bn(clearModules.size)} Modules",
                badgeTone = BadgeTone.WARN,
                testTag = "settings_hub_data_management",
                onClick = { viewModel.openSettingsSection(SettingsSection.DATA_MANAGEMENT) }
            )

            SettingsHubNavCard(
                title = SettingsSection.GEMINI_AI.title,
                sub = SettingsSection.GEMINI_AI.subtitle,
                iconVector = Icons.Default.AutoAwesome,
                badgeText = when {
                    geminiKeyInvalidated -> stringResource(R.string.gemini_badge_reenter)
                    geminiConfigured -> stringResource(R.string.gemini_badge_configured)
                    else -> stringResource(R.string.gemini_badge_not_configured)
                },
                badgeTone = when {
                    geminiKeyInvalidated -> BadgeTone.WARN
                    geminiConfigured -> BadgeTone.GOOD
                    else -> BadgeTone.NEUTRAL
                },
                testTag = "settings_hub_gemini_ai",
                onClick = { viewModel.openGeminiAiSettings() }
            )

            SettingsHubNavCard(
                title = stringResource(R.string.merchant_rules_title),
                sub = stringResource(R.string.merchant_rules_sub),
                iconVector = Icons.Default.Rule,
                badgeText = if (merchantRuleCount == 1) {
                    stringResource(R.string.merchant_rules_badge_one)
                } else {
                    stringResource(R.string.merchant_rules_badge_many, merchantRuleCount)
                },
                badgeTone = if (merchantRuleCount > 0) BadgeTone.GOOD else BadgeTone.NEUTRAL,
                testTag = "settings_hub_merchant_rules",
                onClick = {
                    merchantRuleCount = merchantRulesStore.loadRules().size
                    merchantRulesOpen = true
                }
            )

            SettingsHubNavCard(
                title = SettingsSection.ABOUT_UPDATES.title,
                sub = SettingsSection.ABOUT_UPDATES.subtitle,
                iconVector = Icons.Default.SystemUpdate,
                badgeText = otaBadgeText,
                badgeTone = if (hasOtaUpdate) BadgeTone.GOOD else BadgeTone.NEUTRAL,
                testTag = "settings_hub_about_updates",
                onClick = { viewModel.openSettingsSection(SettingsSection.ABOUT_UPDATES) }
            )
        } else {
            // ================================================================
            // DEDICATED FULL-SCREEN SETTINGS SUB-PAGES
            // ================================================================
            when (activeSection) {
                SettingsSection.ACCOUNT_SECURITY -> {
                    Panel {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Identity summary box + Edit Identity button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.paper200.copy(alpha = 0.55f))
                    .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(parseHexColor(st.avatarColor)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                        }
                        Column(modifier = Modifier.padding(end = 8.dp)) {
                            Text(
                                text = auth.userName.ifBlank { st.profileName }.ifBlank { "Not configured yet" },
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = c.ink900
                            )
                            Text(
                                text = "Mobile: ${auth.mobileNumber.ifBlank { st.profilePhone }.ifBlank { "Not set" }}",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink700
                            )
                            Text(
                                text = "Backup Email: ${auth.backupEmail.ifBlank { st.profileEmail }.ifBlank { "Not set" }}",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink700
                            )
                        }
                    }
                    PocketBtn(
                        text = "Edit Identity",
                        size = BtnSize.SM,
                        variant = BtnVariant.PRIMARY,
                        onClick = {
                            editUserName = auth.userName.ifBlank { st.profileName }
                            editUserMobile = auth.mobileNumber.ifBlank { st.profilePhone }
                            editUserEmail = auth.backupEmail.ifBlank { st.profileEmail }
                            identityError = null
                            editIdentityModalOpen = true
                        }
                    )
                }
            }

            // Connected Google Account Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (auth.isGoogleConnected) c.brand50.copy(alpha = 0.55f) else c.paper50)
                    .border(
                        1.dp,
                        if (auth.isGoogleConnected) c.brand600.copy(alpha = 0.28f) else c.ink900.copy(alpha = 0.08f),
                        RoundedCornerShape(13.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White)
                            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "G",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = Color(0xFF4285F4)
                        )
                    }
                    Column(modifier = Modifier.padding(end = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (auth.isGoogleConnected) "Connected Google Account" else "Google Account",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = c.ink900
                            )
                            if (auth.isGoogleConnected) {
                                PocketBadge(text = "Connected", tone = BadgeTone.GOOD)
                            }
                        }
                        Text(
                            text = if (auth.isGoogleConnected) {
                                val label = auth.googleDisplayName.takeIf { it.isNotBlank() }?.let { "$it · " } ?: ""
                                "$label${auth.googleEmail}"
                            } else {
                                "Connect your Google account for auto backup email & cloud sync"
                            },
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600
                        )
                    }
                }

                if (auth.isGoogleConnected) {
                    PocketBtn(
                        text = "Disconnect",
                        size = BtnSize.SM,
                        variant = BtnVariant.GHOST,
                        onClick = { viewModel.disconnectGoogleAccount(context) }
                    )
                } else {
                    PocketBtn(
                        text = if (googleSignInLoading) "Connecting..." else "Connect Google Account",
                        size = BtnSize.SM,
                        variant = BtnVariant.PRIMARY,
                        onClick = {
                            if (!googleSignInLoading) {
                                googleSignInLoading = true
                                try {
                                    val signInIntent = com.example.data.UserAuthManager.buildGoogleSignInClient(context).signInIntent
                                    googleSignInLauncher.launch(signInIntent)
                                } catch (e: Exception) {
                                    googleSignInLoading = false
                                    viewModel.showToast(
                                        "Unable to open Google Sign-In: ${e.localizedMessage ?: "Check Google Play Services"}",
                                        com.example.viewmodel.ToastKind.WARN
                                    )
                                }
                            }
                        }
                    )
                }
            }

            // 4-Digit PIN App Lock Toggle Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(c.paper50)
                    .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(13.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(19.dp)
                    )
                    Column {
                        Text(
                            text = "4-Digit PIN App Lock",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = c.ink900
                        )
                        Text(
                            text = if (auth.hasValidPin) "Require 4-digit PIN on app launch & resume"
                            else "Set a 4-digit PIN to enable App Lock",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600
                        )
                    }
                }
                Switch(
                    checked = auth.appLockEnabled,
                    onCheckedChange = { wantEnabled ->
                        if (wantEnabled && !auth.hasValidPin) {
                            newPinInput = ""
                            confirmPinInput = ""
                            pinModalError = null
                            changePinModalOpen = true
                        } else {
                            viewModel.setAppLockEnabled(wantEnabled)
                        }
                    }
                )
            }

            // Fingerprint / Biometric Toggle Row
            if (hasBiometricHw) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(c.paper50)
                        .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(13.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            tint = c.brand600,
                            modifier = Modifier.size(19.dp)
                        )
                        Column {
                            Text(
                                text = "Fingerprint / Biometric Unlock",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = c.ink900
                            )
                            Text(
                                text = "Use device fingerprint sensor alongside 4-digit PIN",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = c.ink600
                            )
                        }
                    }
                    Switch(
                        checked = auth.biometricEnabled,
                        enabled = auth.appLockEnabled || auth.hasValidPin,
                        onCheckedChange = { viewModel.setBiometricEnabled(it) }
                    )
                }
            }

            // Auto-Lock Delay / Timeout Selector
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(c.paper50)
                    .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(13.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(19.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Auto-Lock Delay / Timeout",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = c.ink900
                            )
                            PocketBadge(
                                text = auth.appLockTimeout.label,
                                tone = if (auth.appLockEnabled) BadgeTone.BRAND else BadgeTone.NEUTRAL
                            )
                        }
                        Text(
                            text = if (auth.appLockTimeoutSeconds == 0) {
                                "Locks immediately whenever you leave the app"
                            } else {
                                "Stays unlocked for ${auth.appLockTimeout.label.lowercase()} after switching apps"
                            },
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_lock_timeout_selector"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppLockTimeout.entries.forEach { option ->
                        val selected = auth.appLockTimeout == option
                        val enabled = auth.appLockEnabled || auth.hasValidPin
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        selected && enabled -> c.brand600
                                        selected -> c.brand600.copy(alpha = 0.45f)
                                        else -> c.paper200.copy(alpha = 0.65f)
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) c.brand700 else c.ink900.copy(alpha = 0.09f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = enabled) {
                                    viewModel.setAppLockTimeoutSeconds(option.seconds)
                                }
                                .testTag("app_lock_timeout_${option.seconds}")
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.shortLabel,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = if (selected) Color.White else if (enabled) c.ink800 else c.ink600.copy(alpha = 0.55f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Change PIN & Lock Now buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PocketBtn(
                    text = if (auth.hasValidPin) "Change 4-Digit PIN" else "Set 4-Digit PIN",
                    size = BtnSize.SM,
                    variant = BtnVariant.OUTLINE,
                    onClick = {
                        newPinInput = ""
                        confirmPinInput = ""
                        pinModalError = null
                        changePinModalOpen = true
                    }
                )
                if (auth.appLockEnabled) {
                    PocketBtn(
                        text = "Lock App Now",
                        size = BtnSize.SM,
                        variant = BtnVariant.GHOST,
                        testTag = "lock_app_now_button",
                        onClick = { viewModel.lockAppNow() }
                    )
                }
            }
                        }
                    }
                }

                SettingsSection.WORKSPACES_CATEGORIES -> {
                    Panel {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Profiles & Workspaces",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = c.ink900
                    )
                    Text(
                        text = "Each profile maintains its own separate Room SQLite database",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = c.ink600
                    )
                }
                PocketBtn(
                    text = "+ New Profile",
                    size = BtnSize.SM,
                    variant = BtnVariant.PRIMARY,
                    onClick = {
                        newProfName = ""
                        newProfType = com.example.data.ProfileMetadata.TYPE_BUSINESS
                        newProfIcon = "business"
                        createProfileModalOpen = true
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.profiles.forEach { prof ->
                    val isActive = prof.id == state.activeProfile.id
                    val isProfBusiness = prof.isBusinessOrWorkWorkspace()
                    val canDelete = state.profiles.size > 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isActive) c.brand50 else c.paper200.copy(alpha = 0.55f))
                            .border(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) c.brand600 else c.ink900.copy(alpha = 0.09f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable(enabled = !isActive) {
                                viewModel.switchProfile(prof.id)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (isActive) c.brand600 else c.paper50)
                                .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = resolveSettingsProfileIcon(prof.icon),
                                contentDescription = prof.name,
                                tint = if (isActive) Color.White else c.brand600,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = prof.name,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = c.ink900
                                )
                                PocketBadge(
                                    text = if (isProfBusiness) "Business / Work" else "Personal",
                                    tone = if (isProfBusiness) BadgeTone.WARN else BadgeTone.BRAND
                                )
                                if (isActive) {
                                    PocketBadge(text = "Active", tone = BadgeTone.GOOD)
                                }
                            }
                            Text(
                                text = "${if (isProfBusiness) "Staff, Assets & Projects" else "Family Members"} · Created ${FormatUtils.shortDate(prof.createdAt)}",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }
                        if (!isActive) {
                            PocketBtn(
                                text = "Switch",
                                size = BtnSize.SM,
                                variant = BtnVariant.GHOST,
                                onClick = { viewModel.switchProfile(prof.id) }
                            )
                        }
                        IconButton(
                            onClick = {
                                editingProfile = prof
                                editProfName = prof.name
                                editProfIcon = prof.icon
                                editProfType = if (prof.isBusinessOrWorkWorkspace()) {
                                    com.example.data.ProfileMetadata.TYPE_BUSINESS
                                } else {
                                    com.example.data.ProfileMetadata.TYPE_PERSONAL
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Rename ${prof.name}",
                                tint = c.brand600,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (canDelete) {
                                    pendingDeleteProfile = prof
                                }
                            },
                            enabled = canDelete,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete ${prof.name}",
                                tint = if (canDelete) c.coral else c.ink600.copy(alpha = 0.32f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            // Category Manager Row
            SettingsRow(
                title = "Category manager",
                sub = "${FormatUtils.bn(state.categories.size)} main · ${FormatUtils.bn(state.categories.sumOf { it.children.size })} sub-categories",
                right = {
                    PocketBtn(
                        text = "Manage Categories",
                        size = BtnSize.SM,
                        variant = BtnVariant.NEUTRAL,
                        onClick = { viewModel.navigateTo(AppScreen.CATEGORIES) }
                    )
                }
            )

            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            // Expense Templates Row
            SettingsRow(
                title = stringResource(R.string.expense_tpl_settings_title),
                sub = stringResource(R.string.expense_tpl_settings_sub),
                right = {
                    PocketBtn(
                        text = stringResource(R.string.expense_tpl_settings_cta),
                        size = BtnSize.SM,
                        variant = BtnVariant.NEUTRAL,
                        testTag = "settings_manage_expense_templates_button",
                        onClick = { viewModel.navigateTo(AppScreen.EXPENSE_TEMPLATES) }
                    )
                }
            )

            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            // Family Members (Personal) / Staff, Assets & Projects (Business) Management Section
            val activeMembersCount = remember(state.familyMembers) {
                state.familyMembers.count { it.isActive }
            }
            val memberExpenseCounts = remember(state.txs) {
                state.txs
                    .filter { it.type == "expense" && it.beneficiaryMemberId != null }
                    .groupingBy { it.beneficiaryMemberId!! }
                    .eachCount()
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isBusinessWorkspace) "Staff, Assets & Projects" else "Family Members",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = c.ink900
                            )
                            PocketBadge(
                                text = "${FormatUtils.bn(activeMembersCount)} active",
                                tone = BadgeTone.GOOD
                            )
                        }
                        Text(
                            text = if (isBusinessWorkspace) {
                                "Track expenses by staff member, vehicle, machine, project site, or branch. Deactivating hides an item from new forms while preserving history."
                            } else {
                                "Tag member-specific expenses (e.g. Wife, Father, Son). Deactivating hides a member from new forms while preserving history."
                            },
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600
                        )
                    }
                    PocketBtn(
                        text = if (isBusinessWorkspace) "+ Add New" else "+ Add Member",
                        size = BtnSize.SM,
                        variant = BtnVariant.PRIMARY,
                        testTag = "settings_add_family_member_button",
                        onClick = {
                            editingFamilyMember = null
                            fmNameInput = ""
                            fmRelationInput = if (isBusinessWorkspace) "Staff / Employee" else "Other"
                            familyModalOpen = true
                        }
                    )
                }

                if (state.familyMembers.isEmpty()) {
                    EmptyStateBox(
                        title = if (isBusinessWorkspace) "No staff, assets or projects yet" else "No family members yet",
                        sub = if (isBusinessWorkspace) {
                            "Add staff, vehicles, machines, or project sites to track specific business expenses."
                        } else {
                            "Add family members to track personal or household beneficiary expenses."
                        },
                        iconName = if (isBusinessWorkspace) "briefcase" else "users"
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.familyMembers.forEach { member ->
                            val taggedCount = memberExpenseCounts[member.id] ?: 0
                            val itemIcon = if (isBusinessWorkspace) {
                                val relLower = member.relationship.lowercase()
                                when {
                                    "vehicle" in relLower || "car" in relLower || "truck" in relLower -> Icons.Default.DirectionsCar
                                    "machine" in relLower || "equipment" in relLower -> Icons.Default.Build
                                    "project" in relLower || "site" in relLower -> Icons.Default.Work
                                    "shop" in relLower || "branch" in relLower || "store" in relLower -> Icons.Default.Storefront
                                    "material" in relLower || "item" in relLower -> Icons.Default.Inventory2
                                    else -> Icons.Default.Badge
                                }
                            } else {
                                Icons.Default.Person
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(
                                        if (member.isActive) c.paper50 else c.paper200.copy(alpha = 0.5f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (member.isActive) c.ink900.copy(alpha = 0.09f) else c.ink900.copy(alpha = 0.05f),
                                        shape = RoundedCornerShape(13.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (member.isActive) c.brand50 else c.paper200)
                                        .border(
                                            1.dp,
                                            if (member.isActive) c.brand600.copy(alpha = 0.22f) else c.ink900.copy(alpha = 0.08f),
                                            RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = itemIcon,
                                        contentDescription = member.name,
                                        tint = if (member.isActive) c.brand700 else c.ink600.copy(alpha = 0.55f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = member.name,
                                            fontFamily = SoraFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = if (member.isActive) c.ink900 else c.ink600
                                        )
                                        if (!member.relationship.equals(member.name, ignoreCase = true)) {
                                            PocketBadge(
                                                text = member.relationship,
                                                tone = if (member.isActive) BadgeTone.BRAND else BadgeTone.NEUTRAL
                                            )
                                        }
                                        if (!member.isActive) {
                                            PocketBadge(text = "Inactive", tone = BadgeTone.NEUTRAL)
                                        }
                                    }
                                    Text(
                                        text = if (taggedCount > 0) {
                                            "${FormatUtils.bn(taggedCount)} ${if (taggedCount == 1) "expense" else "expenses"} tagged · ${member.relationship}"
                                        } else {
                                            if (isBusinessWorkspace) "Type: ${member.relationship}" else "Relationship: ${member.relationship}"
                                        },
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.sp,
                                        color = c.ink600
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingFamilyMember = member
                                        fmNameInput = member.name
                                        fmRelationInput = member.relationship
                                        familyModalOpen = true
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("edit_family_member_${member.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit ${member.name}",
                                        tint = c.brand600,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Switch(
                                    checked = member.isActive,
                                    onCheckedChange = { checked ->
                                        viewModel.toggleFamilyMemberActive(member.id, checked)
                                    },
                                    modifier = Modifier.testTag("toggle_family_member_${member.id}")
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            // Workspace Display Details & Avatar Colour
            WellBox(padding = 12.dp) {
                Text(
                    text = "Active Workspace Card Details (${state.activeProfile.name})",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = c.ink900
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PocketField(label = "Full name") {
                        PocketInput(
                            value = name,
                            onValueChange = {
                                name = it
                                viewModel.updateSettings { s -> s.copy(profileName = it) }
                            },
                            placeholder = "Your name",
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                        )
                    }
                    PocketField(
                        label = "Business / Shop subtitle (optional)",
                        hint = "Included in Business/Shop WhatsApp & SMS payment reminders (e.g. Grocery & General Store)"
                    ) {
                        PocketInput(
                            value = businessSubtitle,
                            onValueChange = {
                                businessSubtitle = it
                                viewModel.updateSettings { s -> s.copy(businessSubtitle = it) }
                            },
                            placeholder = "e.g. Electronics & Mobile Care",
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                            modifier = Modifier.testTag("workspace_business_subtitle_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PocketField(label = "Email", modifier = Modifier.weight(1f)) {
                            PocketInput(
                                value = email,
                                onValueChange = {
                                    email = it
                                    viewModel.updateSettings { s -> s.copy(profileEmail = it) }
                                },
                                placeholder = "you@example.com",
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                                autoCapitalize = false
                            )
                        }
                        PocketField(label = "Phone", modifier = Modifier.weight(1f)) {
                            PocketInput(
                                value = phone,
                                onValueChange = {
                                    phone = it
                                    viewModel.updateSettings { s -> s.copy(profilePhone = it) }
                                },
                                placeholder = "+91...",
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                                autoCapitalize = false
                            )
                        }
                    }
                    PocketField(label = "Avatar colour") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("#0b6b54", "#b83a55", "#e39a2c", "#3b4cc4", "#7c3aed", "#0e7490").forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(parseHexColor(hex))
                                        .border(if (st.avatarColor == hex) 2.dp else 0.dp, c.ink900, RoundedCornerShape(8.dp))
                                        .clickable { viewModel.updateSettings { s -> s.copy(avatarColor = hex) } },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (st.avatarColor == hex) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
                        }
                    }
                }

                SettingsSection.CLOUD_BACKUP_EXPORT -> {
                    Panel {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 1. Google Drive Cloud Backup Section
            if (auth.isGoogleConnected) {
                val lastSyncedTimeStr = remember(driveSyncStatus.lastSyncedCloudMillis, auth.lastDriveBackupAt) {
                    when {
                        driveSyncStatus.lastSyncedCloudMillis > 0L ->
                            GoogleDriveBackupManager.formatFriendlyTimestamp(driveSyncStatus.lastSyncedCloudMillis)
                        auth.lastDriveBackupAt.isNotBlank() -> auth.lastDriveBackupAt
                        else -> ""
                    }
                }
                val lastSyncedDeviceStr = driveSyncStatus.lastSyncedDeviceModel.trim()
                val syncStatusBadgeText = when {
                    anyDriveSyncActive -> "Syncing with Drive..."
                    driveSyncStatus.hasPendingBackup -> "Pending Offline Sync"
                    driveSyncStatus.autoBackupEnabled -> "Auto-Backup Active"
                    else -> "Manual Backup Only"
                }
                val syncStatusBadgeTone = when {
                    anyDriveSyncActive -> BadgeTone.BRAND
                    driveSyncStatus.hasPendingBackup -> BadgeTone.WARN
                    driveSyncStatus.autoBackupEnabled -> BadgeTone.GOOD
                    else -> BadgeTone.NEUTRAL
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(c.brand50.copy(alpha = 0.55f))
                        .border(1.dp, c.brand600.copy(alpha = 0.25f), RoundedCornerShape(13.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.brand600),
                            contentAlignment = Alignment.Center
                        ) {
                            if (anyDriveSyncActive) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Icon(
                                    imageVector = if (driveSyncStatus.hasPendingBackup) Icons.Default.CloudQueue else Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Google Drive Sync (${state.activeProfile.name})",
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = c.ink900,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                PocketBadge(
                                    text = syncStatusBadgeText,
                                    tone = syncStatusBadgeTone
                                )
                            }
                            Text(
                                text = if (lastSyncedTimeStr.isNotBlank()) {
                                    buildString {
                                        append("Last synced: $lastSyncedTimeStr")
                                        if (lastSyncedDeviceStr.isNotBlank()) {
                                            append(" · $lastSyncedDeviceStr")
                                        }
                                    }
                                } else {
                                    "Not synced to Google Drive yet"
                                },
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink700
                            )
                            Text(
                                text = "${auth.googleEmail} · File: pocket_manager_backup_${state.activeProfile.id}.json",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }
                    }

                    // Auto-Backup on Change toggle row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.paper50.copy(alpha = 0.85f))
                            .border(1.dp, c.ink900.copy(alpha = 0.07f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Backup on Change",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                color = c.ink900
                            )
                            Text(
                                text = if (driveSyncStatus.hasPendingBackup) {
                                    "Waiting for internet — pending changes will sync automatically when back online."
                                } else {
                                    "Silently syncs to Google Drive 5s after any edit and alerts you on other devices."
                                },
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = c.ink600
                            )
                        }
                        Switch(
                            checked = driveSyncStatus.autoBackupEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setAutoBackupEnabled(enabled)
                            },
                            modifier = Modifier.testTag("auto_backup_on_change_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PocketBtn(
                            text = if (anyDriveSyncActive) "Syncing..." else "Backup Now",
                            size = BtnSize.SM,
                            variant = BtnVariant.PRIMARY,
                            enabled = !anyDriveSyncActive,
                            testTag = "backup_to_drive_button",
                            onClick = {
                                viewModel.backupToGoogleDrive(context) { recoveryIntent ->
                                    googleSignInLauncher.launch(recoveryIntent)
                                }
                            }
                        )
                        PocketBtn(
                            text = "Restore Now",
                            size = BtnSize.SM,
                            variant = BtnVariant.AMBER,
                            enabled = !anyDriveSyncActive,
                            testTag = "restore_from_drive_button",
                            onClick = {
                                viewModel.restoreFromGoogleDrive(context) { recoveryIntent ->
                                    googleSignInLauncher.launch(recoveryIntent)
                                }
                            }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(c.paper200.copy(alpha = 0.5f))
                        .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(13.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Connect your Google Account to automatically back up and restore each profile's database privately in your Google Drive appDataFolder.",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = c.ink700
                    )
                    PocketBtn(
                        text = if (googleSignInLoading) "Connecting..." else "Connect Google Account for Cloud Backup",
                        size = BtnSize.SM,
                        variant = BtnVariant.PRIMARY,
                        testTag = "connect_google_for_drive_backup_button",
                        onClick = {
                            if (!googleSignInLoading) {
                                googleSignInLoading = true
                                try {
                                    val signInIntent = com.example.data.UserAuthManager.buildGoogleSignInClient(context).signInIntent
                                    googleSignInLauncher.launch(signInIntent)
                                } catch (e: Exception) {
                                    googleSignInLoading = false
                                    viewModel.showToast(
                                        "Unable to open Google Sign-In: ${e.localizedMessage ?: "Check Google Play Services"}",
                                        com.example.viewmodel.ToastKind.WARN
                                    )
                                }
                            }
                        }
                    )
                }
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

            // 2. Send Backup to Email
            val savedBackupEmail = auth.backupEmail.ifBlank { st.profileEmail }.trim()
            val backupStatusLine = buildString {
                if (savedBackupEmail.isNotBlank()) {
                    append("Recipient: $savedBackupEmail · ")
                } else {
                    append("No backup email set · ")
                }
                if (auth.lastBackupSentAt.isNotBlank()) {
                    append("Last emailed: ${auth.lastBackupSentAt}")
                } else {
                    append("Never emailed yet")
                }
            }
            SettingsRow(
                title = "Send Backup to Email (${state.activeProfile.name})",
                sub = backupStatusLine,
                right = {
                    PocketBtn(
                        text = "Send Backup to Email",
                        size = BtnSize.SM,
                        variant = BtnVariant.PRIMARY,
                        testTag = "send_backup_to_email_button",
                        onClick = {
                            viewModel.sendBackupToEmail(context) {
                                editUserName = auth.userName.ifBlank { st.profileName }
                                editUserMobile = auth.mobileNumber.ifBlank { st.profilePhone }
                                editUserEmail = auth.backupEmail.ifBlank { st.profileEmail }
                                identityError = null
                                editIdentityModalOpen = true
                            }
                        }
                    )
                }
            )

            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

            // 3. Local JSON Backup & Restore
            SettingsRow(
                title = "Save JSON backup to device",
                sub = "Includes all accounts, transactions, budgets, splits, debts, goals, tasks and notes",
                right = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PocketBtn(
                            text = "Save file",
                            size = BtnSize.SM,
                            testTag = "save_backup_button",
                            onClick = {
                                createBackupLauncher.launch("pocket-manager-backup-${FormatUtils.todayStr()}.json")
                            }
                        )
                        PocketBtn(
                            text = "Share",
                            size = BtnSize.SM,
                            variant = BtnVariant.NEUTRAL,
                            onClick = { viewModel.shareExportFile(context, "backup") }
                        )
                    }
                }
            )
            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
            SettingsRow(
                title = "Restore from JSON",
                sub = "Replaces current local records with a Pocket Manager JSON backup",
                right = {
                    PocketBtn(
                        text = "Choose backup",
                        size = BtnSize.SM,
                        variant = BtnVariant.AMBER,
                        testTag = "restore_backup_button",
                        onClick = {
                            restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                    )
                }
            )

            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

            // 4. Transaction / Debt / Goal CSV Exports
            SettingsRow(
                title = "Transaction CSV",
                sub = "Export the complete transaction ledger",
                right = {
                    PocketBtn(
                        text = "Export CSV",
                        size = BtnSize.SM,
                        variant = BtnVariant.NEUTRAL,
                        onClick = { viewModel.shareExportFile(context, "transactions") }
                    )
                }
            )
            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
            SettingsRow(
                title = "Debt & Goal CSVs",
                sub = "Export dues or savings goal history",
                right = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PocketBtn(
                            text = "Debts",
                            size = BtnSize.XS,
                            variant = BtnVariant.NEUTRAL,
                            onClick = { viewModel.shareExportFile(context, "debts") }
                        )
                        PocketBtn(
                            text = "Goals",
                            size = BtnSize.XS,
                            variant = BtnVariant.NEUTRAL,
                            onClick = { viewModel.shareExportFile(context, "goals") }
                        )
                    }
                }
            )

                        }
                    }
                }

                SettingsSection.PREFERENCES_ALERTS -> {
                    Panel {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Appearance
            SettingsRow(
                title = "Dark mode",
                sub = "Use a dimmer surface in low light",
                right = {
                    Switch(
                        checked = st.theme == "dark",
                        onCheckedChange = { isDark ->
                            viewModel.updateSettings { s -> s.copy(theme = if (isDark) "dark" else "light") }
                        }
                    )
                }
            )
            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
            SettingsRow(
                title = "Accent colour",
                sub = "Applied to buttons, charts and progress bars",
                right = {
                    SegmentedControl(
                        value = st.accent,
                        onChange = { acc -> viewModel.updateSettings { s -> s.copy(accent = acc) } },
                        options = listOf(
                            SegmentOption("emerald", "Emerald"),
                            SegmentOption("indigo", "Indigo"),
                            SegmentOption("rose", "Rose")
                        )
                    )
                }
            )
            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
            SettingsRow(
                title = "Customize Bottom Menu",
                sub = "Active 5 slots: ${dockScreens.joinToString(" · ") { it.shortDockLabel }} (or long-press bottom bar)",
                right = {
                    PocketBtn(
                        text = "Customize",
                        size = BtnSize.SM,
                        variant = BtnVariant.PRIMARY,
                        testTag = "customize_bottom_menu_button",
                        onClick = { viewModel.openCustomizeDockModal() }
                    )
                }
            )

            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

            // Language & Region
            SettingsRow(
                title = "Currency",
                sub = "Used in every balance, entry and report",
                right = {
                    SegmentedControl(
                        value = st.currency,
                        onChange = { cur -> viewModel.updateSettings { s -> s.copy(currency = cur) } },
                        options = listOf(
                            SegmentOption("INR", "₹ INR"),
                            SegmentOption("USD", "$ USD")
                        )
                    )
                }
            )
            PocketField(label = "Number digits", hint = "Sample: ${FormatUtils.money(1234567.0)}") {
                PocketSelect(
                    value = st.digits,
                    onValueChange = { dig -> viewModel.updateSettings { s -> s.copy(digits = dig) } },
                    options = listOf(
                        SelectOption("western", DigitStyle.WESTERN.label),
                        SelectOption("bengali", DigitStyle.BENGALI.label),
                        SelectOption("hindi", DigitStyle.HINDI.label),
                        SelectOption("odia", DigitStyle.ODIA.label),
                        SelectOption("malayalam", DigitStyle.MALAYALAM.label),
                        SelectOption("tamil", DigitStyle.TAMIL.label),
                        SelectOption("telugu", DigitStyle.TELUGU.label),
                        SelectOption("kannada", DigitStyle.KANNADA.label)
                    )
                )
            }
            val defaultRemLang = ReminderLanguage.fromCode(st.defaultReminderLanguage)
            PocketField(
                label = "Default payment reminder language",
                hint = "8 offline languages · ${FormatUtils.bn(customTemplates.size)} custom template${if (customTemplates.size == 1) "" else "s"} saved"
            ) {
                PocketSelect(
                    value = defaultRemLang.code,
                    onValueChange = { code ->
                        viewModel.setDefaultReminderLanguage(ReminderLanguage.fromCode(code))
                    },
                    options = ReminderLanguage.entries.map { lang ->
                        SelectOption(lang.code, lang.displayLabel)
                    },
                    modifier = Modifier.testTag("default_reminder_language_select")
                )
            }
            WellBox(padding = 10.dp) {
                Text(
                    text = "Preview (${defaultRemLang.nativeChipLabel}): ${ReminderTemplates.samplePreviewLine(defaultRemLang)}",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 15.5.sp,
                    color = c.ink700
                )
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

            // Auto Payment Detector (Bank SMS & UPI Notification Listener)
            val detectorLiveActive = detectorEnabled && (notifListenerGranted || smsPermissionGranted)
            val detectorStatusLabel = when {
                !detectorEnabled -> "Paused"
                notifListenerGranted && smsPermissionGranted -> "Active (SMS + Notif)"
                notifListenerGranted -> "Active (Notifications)"
                smsPermissionGranted -> "Active (Bank SMS)"
                else -> "Permission Needed"
            }
            val detectorStatusTone = when {
                !detectorEnabled -> BadgeTone.NEUTRAL
                detectorLiveActive -> BadgeTone.GOOD
                else -> BadgeTone.WARN
            }

            if (state.featureFlags.smartSmsGmailReader) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (detectorLiveActive) c.brand50.copy(alpha = 0.45f) else c.paper200.copy(alpha = 0.55f))
                    .border(
                        width = 1.dp,
                        color = if (detectorLiveActive) c.brand600.copy(alpha = 0.28f) else c.ink900.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (detectorLiveActive) c.brand600 else c.ink600,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Auto Payment Detector",
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = c.ink900
                                )
                                PocketBadge(text = detectorStatusLabel, tone = detectorStatusTone)
                            }
                            Text(
                                text = "Detects HDFC, SBI, ICICI, Axis, Kotak, KGB, Federal, GPay, PhonePe, Paytm, Navi & Gmail alerts with strict duplicate protection",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = c.ink600
                            )
                        }
                    }
                    Switch(
                        checked = detectorEnabled,
                        onCheckedChange = { enabled ->
                            detectorEnabled = enabled
                            AutoPaymentDetectorConfig.setDetectorEnabled(context, enabled)
                            viewModel.showToast(
                                if (enabled) "Auto Payment Detector enabled" else "Auto Payment Detector paused",
                                com.example.viewmodel.ToastKind.INFO
                            )
                        }
                    )
                }

                HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

                SettingsRow(
                    title = "Notification Listener Access",
                    sub = if (notifListenerGranted) {
                        "Connected — listens to UPI apps & SMS notifications"
                    } else {
                        "Disabled — enable Pocket Manager in Android Notification Access"
                    },
                    right = {
                        PocketBtn(
                            text = if (notifListenerGranted) "Manage" else "Enable Access",
                            size = BtnSize.XS,
                            variant = if (notifListenerGranted) BtnVariant.NEUTRAL else BtnVariant.PRIMARY,
                            testTag = "open_notification_listener_settings_button",
                            onClick = {
                                AutoPaymentDetectorConfig.openNotificationListenerSettings(context)
                            }
                        )
                    }
                )

                HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

                SettingsRow(
                    title = "Direct Bank SMS Permission",
                    sub = if (smsPermissionGranted) {
                        "Granted — reads incoming bank debit/credit SMS directly"
                    } else {
                        "Optional fallback — grant SMS access for instant bank SMS capture"
                    },
                    right = {
                        PocketBtn(
                            text = if (smsPermissionGranted) "Granted" else "Allow SMS",
                            size = BtnSize.XS,
                            variant = if (smsPermissionGranted) BtnVariant.NEUTRAL else BtnVariant.PRIMARY,
                            enabled = !smsPermissionGranted,
                            testTag = "request_sms_permission_button",
                            onClick = {
                                smsPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.RECEIVE_SMS,
                                        Manifest.permission.READ_SMS
                                    )
                                )
                            }
                        )
                    }
                )

                HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

                SettingsRow(
                    title = "Review Mode: Guided 4-Step Approval",
                    sub = "Detected bank & card SMS are held in the Pending SMS Review Queue and never silently alter balances until approved.",
                    right = {
                        PocketBadge(text = "Safe Mode", tone = BadgeTone.GOOD)
                    }
                )
            }
            } // end smartSmsGmailReader guard

            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))

            // Alerts & Reminders
            SettingsRow(
                title = "Device notifications",
                sub = if (hasNotifPermission) "Permission granted on this device" else "Allow calendar, task and payment alerts",
                right = {
                    PocketBtn(
                        text = if (hasNotifPermission) "Enabled" else "Enable",
                        size = BtnSize.SM,
                        variant = if (hasNotifPermission) BtnVariant.NEUTRAL else BtnVariant.PRIMARY,
                        enabled = !hasNotifPermission,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                }
            )
            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
            SettingsRow(
                title = "SMS & WhatsApp reminders",
                sub = "Dispatches directly through your phone's native SMS or WhatsApp app",
                right = { PocketBadge(text = "Native Active", tone = BadgeTone.GOOD) }
            )
                        }
                    }
                }

                SettingsSection.CUSTOMIZE_FEATURES -> {
                    CustomizeFeaturesScreen(
                        workspaceName = state.activeProfile.name,
                        flags = state.featureFlags,
                        onToggleFlag = { key, enabled -> viewModel.setFeatureFlag(key, enabled) },
                        onResetAll = { viewModel.resetFeatureFlagsToDefault() }
                    )
                }

                SettingsSection.GEMINI_AI -> {
                    GeminiAiSettingsCard(
                        onConfigChanged = {
                            geminiConfigured = geminiConfigStore.isReadyForGeneration()
                            geminiKeyInvalidated = geminiConfigStore.isKeyInvalidated()
                        }
                    )
                }

                SettingsSection.DATA_MANAGEMENT -> {
                    Panel {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Selectively clear individual modules while keeping your Accounts, Categories and Settings intact:",
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.5.sp,
                color = c.ink600
            )
            clearModules.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
                }
                SettingsRow(
                    title = item.title,
                    sub = item.subtitle,
                    right = {
                        PocketBtn(
                            text = if (item.count > 0) "Clear" else "Empty",
                            size = BtnSize.SM,
                            variant = if (item.count > 0) BtnVariant.OUTLINE else BtnVariant.NEUTRAL,
                            enabled = item.count > 0,
                            testTag = "clear_module_${item.key}_button",
                            onClick = { pendingClearSpec = item }
                        )
                    }
                )
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.12f))
            Spacer(modifier = Modifier.height(4.dp))
            WellBox(padding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Full factory data reset",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = c.coral
                        )
                        Text(
                            text = "Wipes all transactions, modules and custom records, and restores clean default categories & starter accounts",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = c.ink700
                        )
                    }
                    PocketBtn(
                        text = "Clear All App Data (Reset)",
                        size = BtnSize.SM,
                        variant = BtnVariant.DANGER,
                        testTag = "clear_all_data_button",
                        onClick = { confirmClearAllOpen = true }
                    )
                }
            }
                        }
                    }
                }

                SettingsSection.ABOUT_UPDATES -> {
                    Panel {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            // App Identity, Version & Package ID Hero Card
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.brand50.copy(alpha = 0.55f))
                                    .border(1.dp, c.brand600.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(c.brand600),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SystemUpdate,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(23.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Pocket Manager",
                                            fontFamily = SoraFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = c.ink900
                                        )
                                        Text(
                                            text = "Version v${GitHubUpdateManager.installedVersionName} (Build #${FormatUtils.bn(GitHubUpdateManager.installedVersionCode)})",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp,
                                            color = c.brand700
                                        )
                                    }
                                    PocketBadge(
                                        text = when (otaState) {
                                            is OtaUpdateState.UpdateAvailable,
                                            is OtaUpdateState.ReadyToInstall -> "Update Ready"
                                            is OtaUpdateState.Downloading -> "Downloading"
                                            is OtaUpdateState.Checking -> "Checking..."
                                            is OtaUpdateState.Error -> "Check Failed"
                                            else -> "v${GitHubUpdateManager.installedVersionName}"
                                        },
                                        tone = when (otaState) {
                                            is OtaUpdateState.UpdateAvailable,
                                            is OtaUpdateState.ReadyToInstall -> BadgeTone.GOOD
                                            is OtaUpdateState.Error -> BadgeTone.BAD
                                            else -> BadgeTone.BRAND
                                        }
                                    )
                                }

                                HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Package ID",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.5.sp,
                                        color = c.ink600
                                    )
                                    Text(
                                        text = GitHubUpdateManager.packageId,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                        color = c.ink900
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Release Channel",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.5.sp,
                                        color = c.ink600
                                    )
                                    Text(
                                        text = "GitHub · ${GitHubUpdateManager.repositorySlug}",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                        color = c.ink900
                                    )
                                }
                            }

                            // Prominent Direct "Check for Updates" Button (bypasses cooldown & cache)
                            val isCheckingNow = otaState is OtaUpdateState.Checking
                            val isDownloadingNow = otaState is OtaUpdateState.Downloading
                            PocketBtn(
                                text = if (isCheckingNow) "Checking GitHub Releases..." else "Check for Updates",
                                size = BtnSize.MD,
                                variant = BtnVariant.PRIMARY,
                                enabled = !isCheckingNow && !isDownloadingNow,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "check_for_updates_button",
                                icon = {
                                    if (isCheckingNow) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    GitHubUpdateManager.checkForUpdates(context, manual = true) { msg, isErr ->
                                        viewModel.showToast(
                                            msg,
                                            if (isErr) com.example.viewmodel.ToastKind.WARN else com.example.viewmodel.ToastKind.INFO
                                        )
                                    }
                                }
                            )

                            // Live Update Result & Action Card
                            when (val s = otaState) {
                                is OtaUpdateState.Checking -> {
                                    WellBox(padding = 12.dp) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = c.brand600
                                            )
                                            Text(
                                                text = "Querying GitHub Releases (${GitHubUpdateManager.repositorySlug}/releases/latest)...",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 12.sp,
                                                color = c.ink700
                                            )
                                        }
                                    }
                                }

                                is OtaUpdateState.UpToDate -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(c.brand50.copy(alpha = 0.7f))
                                            .border(1.dp, c.brand600.copy(alpha = 0.28f), RoundedCornerShape(13.dp))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = c.brand600,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Up to date",
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = c.brand700
                                            )
                                            Text(
                                                text = buildString {
                                                    append("Installed v${s.currentVersionName} (Build #${FormatUtils.bn(s.currentVersionCode)})")
                                                    if (!s.latestTag.isNullOrBlank()) {
                                                        append(" · Latest GitHub tag: ${s.latestTag}")
                                                    }
                                                },
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.5.sp,
                                                color = c.ink700
                                            )
                                        }
                                    }
                                }

                                is OtaUpdateState.UpdateAvailable -> {
                                    val rel = s.release
                                    val sizeLabel = GitHubUpdateManager.formatBytes(rel.apkSizeBytes)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(c.brand50)
                                            .border(1.5.dp, c.brand600.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "New update available",
                                                    fontFamily = SoraFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = c.brand700
                                                )
                                                Text(
                                                    text = buildString {
                                                        append("${rel.tagName} · ${rel.apkFileName}")
                                                        if (sizeLabel.isNotBlank()) append(" ($sizeLabel)")
                                                    },
                                                    fontFamily = SpaceGroteskFontFamily,
                                                    fontSize = 11.5.sp,
                                                    color = c.ink700
                                                )
                                            }
                                            PocketBadge(text = rel.tagName, tone = BadgeTone.GOOD)
                                        }
                                        Text(
                                            text = rel.releaseNotes.replace("**", "").replace("`", "").trim(),
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.5.sp,
                                            color = c.ink800
                                        )
                                        PocketBtn(
                                            text = "Download & Install APK",
                                            size = BtnSize.MD,
                                            variant = BtnVariant.PRIMARY,
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "settings_download_install_apk_button",
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Default.Download,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            },
                                            onClick = {
                                                GitHubUpdateManager.downloadAndInstall(context, rel) { res ->
                                                    when (res) {
                                                        InstallLaunchResult.LAUNCHED ->
                                                            viewModel.showToast("APK downloaded — launching system installer", com.example.viewmodel.ToastKind.INFO)
                                                        InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION ->
                                                            viewModel.showToast("Allow 'Install unknown apps' for Pocket Manager, then tap Install", com.example.viewmodel.ToastKind.WARN)
                                                        InstallLaunchResult.ERROR ->
                                                            viewModel.showToast("Could not launch Android installer", com.example.viewmodel.ToastKind.ERROR)
                                                        InstallLaunchResult.FILE_MISSING -> Unit
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }

                                is OtaUpdateState.Downloading -> {
                                    WellBox(padding = 12.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Downloading ${s.release.tagName}...",
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = c.ink900
                                            )
                                            Text(
                                                text = "${s.progressPercent}%",
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = c.brand600
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        PocketBar(value = s.progressPercent.toDouble(), color = c.brand600, height = 8.dp)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val dl = GitHubUpdateManager.formatBytes(s.downloadedBytes).ifBlank { "0 KB" }
                                            val tot = GitHubUpdateManager.formatBytes(s.totalBytes)
                                            Text(
                                                text = if (tot.isNotBlank()) "$dl of $tot" else dl,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600
                                            )
                                            PocketBtn(
                                                text = "Cancel",
                                                size = BtnSize.XS,
                                                variant = BtnVariant.GHOST,
                                                onClick = { GitHubUpdateManager.cancelDownload() }
                                            )
                                        }
                                    }
                                }

                                is OtaUpdateState.ReadyToInstall -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(c.brand50)
                                            .border(1.5.dp, c.brand600.copy(alpha = 0.45f), RoundedCornerShape(13.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "APK Ready to Install (${s.release.tagName})",
                                            fontFamily = SoraFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = c.brand700
                                        )
                                        Text(
                                            text = "Your existing accounts, transactions, and settings stay 100% intact during in-place upgrade.",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.5.sp,
                                            color = c.ink700
                                        )
                                        PocketBtn(
                                            text = "Install Downloaded APK",
                                            size = BtnSize.MD,
                                            variant = BtnVariant.PRIMARY,
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "settings_install_ready_apk_button",
                                            onClick = {
                                                when (GitHubUpdateManager.launchApkInstaller(context, s.apkFilePath)) {
                                                    InstallLaunchResult.LAUNCHED ->
                                                        viewModel.showToast("Opening Android package installer...", com.example.viewmodel.ToastKind.INFO)
                                                    InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION ->
                                                        viewModel.showToast("Enable 'Allow from this source' and return to install", com.example.viewmodel.ToastKind.WARN)
                                                    InstallLaunchResult.FILE_MISSING ->
                                                        GitHubUpdateManager.downloadAndInstall(context, s.release) {}
                                                    InstallLaunchResult.ERROR ->
                                                        viewModel.showToast("Could not launch installer on this device", com.example.viewmodel.ToastKind.ERROR)
                                                }
                                            }
                                        )
                                    }
                                }

                                is OtaUpdateState.Error -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(c.coralSoft)
                                            .border(1.dp, c.coral.copy(alpha = 0.35f), RoundedCornerShape(13.dp))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = c.coral,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = "Update check failed",
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = c.coral
                                            )
                                            Text(
                                                text = s.message,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.5.sp,
                                                lineHeight = 16.sp,
                                                color = c.ink800
                                            )
                                        }
                                    }
                                }

                                is OtaUpdateState.Idle -> {
                                    WellBox(padding = 12.dp) {
                                        Text(
                                            text = "Tap Check for Updates above to query GitHub Releases directly and download the latest signed APK in-app.",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                            color = c.ink700
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                            WellBox(padding = 12.dp) {
                                Text(
                                    text = "Offline-First Privacy",
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = c.ink900
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "All ledgers, accounts, debts, splits, and notes are stored locally on your device in isolated SQLite databases per workspace. Cloud backups upload only to your private Google Drive appDataFolder when you sign in.",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.5.sp,
                                    color = c.ink700
                                )
                            }
                        }
                    }
                }

                null -> Unit
            }
        }

        // ====================================================================
        // ALL MODALS (Preserved 100%)
        // ====================================================================

        // Quick Switch Profile Modal
        PocketModal(
            open = quickSwitchModalOpen,
            onClose = { quickSwitchModalOpen = false },
            title = "Switch Active Workspace",
            sub = "Choose a profile or create a new isolated database",
            footer = {
                PocketBtn(
                    text = "Close",
                    variant = BtnVariant.GHOST,
                    onClick = { quickSwitchModalOpen = false }
                )
                PocketBtn(
                    text = "+ New Profile",
                    variant = BtnVariant.PRIMARY,
                    onClick = {
                        quickSwitchModalOpen = false
                        newProfName = ""
                        newProfType = com.example.data.ProfileMetadata.TYPE_BUSINESS
                        newProfIcon = "business"
                        createProfileModalOpen = true
                    }
                )
            }
        ) {
            state.profiles.forEach { prof ->
                val isActive = prof.id == state.activeProfile.id
                val isProfBusiness = prof.isBusinessOrWorkWorkspace()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (isActive) c.brand50 else c.paper200.copy(alpha = 0.55f))
                        .border(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = if (isActive) c.brand600 else c.ink900.copy(alpha = 0.09f),
                            shape = RoundedCornerShape(13.dp)
                        )
                        .clickable {
                            if (!isActive) {
                                viewModel.switchProfile(prof.id)
                            }
                            quickSwitchModalOpen = false
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) c.brand600 else c.paper50),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = resolveSettingsProfileIcon(prof.icon),
                            contentDescription = prof.name,
                            tint = if (isActive) Color.White else c.brand600,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = prof.name,
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = c.ink900
                            )
                            PocketBadge(
                                text = if (isProfBusiness) "Business / Work" else "Personal",
                                tone = if (isProfBusiness) BadgeTone.WARN else BadgeTone.BRAND
                            )
                        }
                        Text(
                            text = if (isProfBusiness) "Staff, Assets & Projects workspace" else "Personal & Family workspace",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600
                        )
                    }
                    if (isActive) {
                        PocketBadge(text = "Active", tone = BadgeTone.GOOD)
                    } else {
                        PocketBtn(
                            text = "Switch",
                            size = BtnSize.XS,
                            variant = BtnVariant.PRIMARY,
                            onClick = {
                                viewModel.switchProfile(prof.id)
                                quickSwitchModalOpen = false
                            }
                        )
                    }
                }
            }
        }

        // Edit User Identity Modal
        PocketModal(
            open = editIdentityModalOpen,
            onClose = { editIdentityModalOpen = false },
            title = "Edit User Profile & Backup Contact",
            sub = "Update your registered name, 10-digit mobile number, and backup email address",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { editIdentityModalOpen = false }
                )
                PocketBtn(
                    text = "Save Identity",
                    variant = BtnVariant.PRIMARY,
                    onClick = {
                        val cleanName = editUserName.trim()
                        val cleanMob = editUserMobile.trim()
                        val cleanMail = editUserEmail.trim()
                        when {
                            cleanName.isBlank() -> {
                                identityError = "Please enter your full name"
                            }
                            !com.example.data.UserAuthManager.isValidMobile(cleanMob) -> {
                                identityError = "Please enter a valid 10-digit mobile number"
                            }
                            !com.example.data.UserAuthManager.isValidEmail(cleanMail) -> {
                                identityError = "Please enter a valid backup email address"
                            }
                            else -> {
                                viewModel.saveUserIdentity(cleanName, cleanMob, cleanMail)
                                editIdentityModalOpen = false
                            }
                        }
                    }
                )
            }
        ) {
            PocketField(label = "Full Name *") {
                PocketInput(
                    value = editUserName,
                    onValueChange = {
                        editUserName = it
                        identityError = null
                    },
                    placeholder = "Your full name",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                )
            }
            PocketField(label = "Mobile Number *", hint = "10-digit mobile number") {
                PocketInput(
                    value = editUserMobile,
                    onValueChange = {
                        editUserMobile = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' || ch == ' ' }.take(15)
                        identityError = null
                    },
                    placeholder = "e.g. 9876543210",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                    autoCapitalize = false
                )
            }
            PocketField(label = "Backup Email Address *", hint = "Used for backup & recovery") {
                PocketInput(
                    value = editUserEmail,
                    onValueChange = {
                        editUserEmail = it
                        identityError = null
                    },
                    placeholder = "you@gmail.com",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                    autoCapitalize = false
                )
            }
            if (!identityError.isNullOrBlank()) {
                Text(
                    text = identityError!!,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = c.coral
                )
            }
        }

        // Set / Change 4-Digit Security PIN Modal
        PocketModal(
            open = changePinModalOpen,
            onClose = { changePinModalOpen = false },
            title = if (auth.hasValidPin) "Change 4-Digit Security PIN" else "Set 4-Digit Security PIN",
            sub = "Enter a 4-digit numeric PIN to protect your Pocket Manager workspaces",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { changePinModalOpen = false }
                )
                PocketBtn(
                    text = "Save PIN & Enable Lock",
                    variant = BtnVariant.PRIMARY,
                    onClick = {
                        when {
                            !com.example.data.UserAuthManager.isValidPin(newPinInput) -> {
                                pinModalError = "PIN must be exactly 4 numeric digits"
                            }
                            newPinInput != confirmPinInput -> {
                                pinModalError = "Confirmation PIN does not match"
                            }
                            else -> {
                                viewModel.setAppPin(
                                    pin = newPinInput,
                                    enabled = true,
                                    biometric = auth.biometricEnabled
                                )
                                changePinModalOpen = false
                            }
                        }
                    }
                )
            }
        ) {
            PocketField(label = "New 4-Digit PIN") {
                PocketInput(
                    value = newPinInput,
                    onValueChange = {
                        newPinInput = it.filter { ch -> ch.isDigit() }.take(4)
                        pinModalError = null
                    },
                    placeholder = "••••",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                )
            }
            PocketField(label = "Confirm 4-Digit PIN") {
                PocketInput(
                    value = confirmPinInput,
                    onValueChange = {
                        confirmPinInput = it.filter { ch -> ch.isDigit() }.take(4)
                        pinModalError = null
                    },
                    placeholder = "••••",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                )
            }
            if (!pinModalError.isNullOrBlank()) {
                Text(
                    text = pinModalError!!,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = c.coral
                )
            }
        }

        // Create New Profile Modal
        PocketModal(
            open = createProfileModalOpen,
            onClose = { createProfileModalOpen = false },
            title = "Create New Workspace",
            sub = "Creates an isolated database with clean starter accounts and tailored labels",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { createProfileModalOpen = false }
                )
                PocketBtn(
                    text = "Create & Switch",
                    variant = BtnVariant.PRIMARY,
                    testTag = "create_workspace_confirm_button",
                    onClick = {
                        if (newProfName.isBlank()) {
                            viewModel.showToast("Enter a workspace name", com.example.viewmodel.ToastKind.ERROR)
                        } else {
                            viewModel.createProfile(newProfName, newProfIcon, newProfType)
                            createProfileModalOpen = false
                        }
                    }
                )
            }
        ) {
            PocketField(
                label = "Workspace type",
                hint = if (newProfType == com.example.data.ProfileMetadata.TYPE_BUSINESS) {
                    "Adapts labels to Staff, Assets & Projects and uses your business name on payment reminders."
                } else {
                    "Adapts labels to Family Members and uses your personal name on payment reminders."
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isPersonalSel = newProfType == com.example.data.ProfileMetadata.TYPE_PERSONAL
                    val isBusinessSel = !isPersonalSel
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isPersonalSel) c.brand50 else c.paper200)
                            .border(
                                width = if (isPersonalSel) 1.5.dp else 1.dp,
                                color = if (isPersonalSel) c.brand600 else c.ink900.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                newProfType = com.example.data.ProfileMetadata.TYPE_PERSONAL
                                if (newProfIcon in listOf("business", "store", "work")) {
                                    newProfIcon = "person"
                                }
                            }
                            .padding(11.dp)
                            .testTag("create_workspace_type_personal"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = if (isPersonalSel) c.brand700 else c.ink600,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Personal",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (isPersonalSel) c.brand700 else c.ink900
                            )
                        }
                        Text(
                            text = "Family Members & personal finances",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink600
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isBusinessSel) c.amberGlow.copy(alpha = 0.16f) else c.paper200)
                            .border(
                                width = if (isBusinessSel) 1.5.dp else 1.dp,
                                color = if (isBusinessSel) Color(0xFFB4791B) else c.ink900.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                newProfType = com.example.data.ProfileMetadata.TYPE_BUSINESS
                                if (newProfIcon in listOf("person", "home", "family")) {
                                    newProfIcon = "business"
                                }
                            }
                            .padding(11.dp)
                            .testTag("create_workspace_type_business"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = if (isBusinessSel) Color(0xFFB4791B) else c.ink600,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Business / Work",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (isBusinessSel) Color(0xFF925E10) else c.ink900
                            )
                        }
                        Text(
                            text = "Staff, Assets & Projects ledger",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink600
                        )
                    }
                }
            }
            PocketField(label = "Workspace name") {
                PocketInput(
                    value = newProfName,
                    onValueChange = { newProfName = it },
                    placeholder = if (newProfType == com.example.data.ProfileMetadata.TYPE_BUSINESS) {
                        "e.g. Giri Electronics, Main Shop, Site Work"
                    } else {
                        "e.g. Home Budget, Family, Personal"
                    },
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                )
            }
            PocketField(label = "Icon") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SETTINGS_PROFILE_ICONS.forEach { opt ->
                        val selected = newProfIcon == opt.key
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) c.brand50 else c.paper200)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) c.brand600 else c.ink900.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable { newProfIcon = opt.key }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = opt.vector,
                                contentDescription = opt.label,
                                tint = if (selected) c.brand700 else c.ink600,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = opt.label,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                color = if (selected) c.brand700 else c.ink800
                            )
                        }
                    }
                }
            }
        }

        // Rename / Edit Profile Modal
        PocketModal(
            open = editingProfile != null,
            onClose = { editingProfile = null },
            title = "Edit Workspace",
            sub = "Update workspace type, name, or icon",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { editingProfile = null }
                )
                PocketBtn(
                    text = "Save Changes",
                    variant = BtnVariant.PRIMARY,
                    testTag = "edit_workspace_confirm_button",
                    onClick = {
                        val target = editingProfile
                        if (target != null) {
                            if (editProfName.isBlank()) {
                                viewModel.showToast("Enter a workspace name", com.example.viewmodel.ToastKind.ERROR)
                            } else {
                                viewModel.renameProfile(target.id, editProfName, editProfIcon, editProfType)
                                editingProfile = null
                            }
                        }
                    }
                )
            }
        ) {
            PocketField(
                label = "Workspace type",
                hint = if (editProfType == com.example.data.ProfileMetadata.TYPE_BUSINESS) {
                    "Uses Staff, Assets & Projects labels and Business/Shop sender identity."
                } else {
                    "Uses Family Members labels and Personal sender identity."
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isPersonalSel = editProfType == com.example.data.ProfileMetadata.TYPE_PERSONAL
                    val isBusinessSel = !isPersonalSel
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isPersonalSel) c.brand50 else c.paper200)
                            .border(
                                width = if (isPersonalSel) 1.5.dp else 1.dp,
                                color = if (isPersonalSel) c.brand600 else c.ink900.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                editProfType = com.example.data.ProfileMetadata.TYPE_PERSONAL
                                if (editProfIcon in listOf("business", "store", "work")) {
                                    editProfIcon = "person"
                                }
                            }
                            .padding(11.dp)
                            .testTag("edit_workspace_type_personal"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = if (isPersonalSel) c.brand700 else c.ink600,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Personal",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (isPersonalSel) c.brand700 else c.ink900
                            )
                        }
                        Text(
                            text = "Family Members",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink600
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isBusinessSel) c.amberGlow.copy(alpha = 0.16f) else c.paper200)
                            .border(
                                width = if (isBusinessSel) 1.5.dp else 1.dp,
                                color = if (isBusinessSel) Color(0xFFB4791B) else c.ink900.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                editProfType = com.example.data.ProfileMetadata.TYPE_BUSINESS
                                if (editProfIcon in listOf("person", "home", "family")) {
                                    editProfIcon = "business"
                                }
                            }
                            .padding(11.dp)
                            .testTag("edit_workspace_type_business"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = if (isBusinessSel) Color(0xFFB4791B) else c.ink600,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Business / Work",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (isBusinessSel) Color(0xFF925E10) else c.ink900
                            )
                        }
                        Text(
                            text = "Staff, Assets & Projects",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink600
                        )
                    }
                }
            }
            PocketField(label = "Workspace name") {
                PocketInput(
                    value = editProfName,
                    onValueChange = { editProfName = it },
                    placeholder = "e.g. Personal, Business",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                )
            }
            PocketField(label = "Icon") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SETTINGS_PROFILE_ICONS.forEach { opt ->
                        val selected = editProfIcon == opt.key
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) c.brand50 else c.paper200)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) c.brand600 else c.ink900.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable { editProfIcon = opt.key }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = opt.vector,
                                contentDescription = opt.label,
                                tint = if (selected) c.brand700 else c.ink600,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = opt.label,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                color = if (selected) c.brand700 else c.ink800
                            )
                        }
                    }
                }
            }
        }

        // Add / Edit Family Member (Personal) or Staff / Asset / Project (Business) Modal
        PocketModal(
            open = familyModalOpen,
            onClose = { familyModalOpen = false },
            title = if (isBusinessWorkspace) {
                if (editingFamilyMember != null) "Edit Staff / Asset / Project" else "Add Staff / Asset / Project"
            } else {
                if (editingFamilyMember != null) "Edit Family Member" else "Add Family Member"
            },
            sub = if (isBusinessWorkspace) {
                "Used for staff, asset, or project expenses in '${state.activeProfile.name}'"
            } else {
                "Used for member-specific expenses in '${state.activeProfile.name}'"
            },
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { familyModalOpen = false }
                )
                PocketBtn(
                    text = when {
                        editingFamilyMember != null -> "Save Changes"
                        isBusinessWorkspace -> "Add New"
                        else -> "Add Member"
                    },
                    variant = BtnVariant.PRIMARY,
                    testTag = "confirm_save_family_member_button",
                    onClick = {
                        val trimmedName = fmNameInput.trim()
                        if (trimmedName.isBlank()) {
                            viewModel.showToast(
                                if (isBusinessWorkspace) "Please enter a name" else "Please enter a member name",
                                com.example.viewmodel.ToastKind.ERROR
                            )
                            return@PocketBtn
                        }
                        val rel = fmRelationInput.trim().ifBlank { "Other" }
                        val editing = editingFamilyMember
                        if (editing != null) {
                            viewModel.updateFamilyMember(editing.id, trimmedName, rel)
                        } else {
                            viewModel.addFamilyMember(trimmedName, rel)
                        }
                        familyModalOpen = false
                    }
                )
            }
        ) {
            PocketField(label = if (isBusinessWorkspace) "Name" else "Member name") {
                PocketInput(
                    value = fmNameInput,
                    onValueChange = { fmNameInput = it },
                    placeholder = if (isBusinessWorkspace) {
                        "e.g. Rajesh (Driver), Truck WB-04, Site A"
                    } else {
                        "e.g. Wife, Father, Aarav, Mom"
                    },
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                    modifier = Modifier.testTag("family_member_name_input")
                )
            }
            PocketField(
                label = if (isBusinessWorkspace) "Category / Type" else "Relationship",
                hint = if (isBusinessWorkspace) {
                    "Pick a quick type or enter your own"
                } else {
                    "Pick a quick relationship or type your own"
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        relationshipPresets.forEach { preset ->
                            val selected = fmRelationInput.equals(preset, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) c.brand600 else c.paper200.copy(alpha = 0.7f))
                                    .border(
                                        1.dp,
                                        if (selected) c.brand700 else c.ink900.copy(alpha = 0.1f),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable {
                                        fmRelationInput = preset
                                        if (!isBusinessWorkspace && fmNameInput.isBlank() && editingFamilyMember == null && preset != "Other") {
                                            fmNameInput = preset
                                        }
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = preset,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    color = if (selected) Color.White else c.ink800
                                )
                            }
                        }
                    }
                    PocketInput(
                        value = fmRelationInput,
                        onValueChange = { fmRelationInput = it },
                        placeholder = if (isBusinessWorkspace) {
                            "Or type custom type (e.g. Generator, Warehouse)..."
                        } else {
                            "Or type custom relationship (e.g. Brother, Grandmother)..."
                        },
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                        modifier = Modifier.testTag("family_member_relationship_input")
                    )
                }
            }
        }

        // Delete Profile Destructive Confirmation Dialog
        PocketModal(
            open = pendingDeleteProfile != null,
            onClose = { pendingDeleteProfile = null },
            title = "Delete '${pendingDeleteProfile?.name.orEmpty()}' Profile?",
            sub = "Warning: This permanently deletes the entire SQLite database for this profile",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { pendingDeleteProfile = null }
                )
                PocketBtn(
                    text = "Yes, Delete Profile",
                    variant = BtnVariant.DANGER,
                    onClick = {
                        val target = pendingDeleteProfile
                        if (target != null) {
                            viewModel.deleteProfile(target.id)
                            pendingDeleteProfile = null
                        }
                    }
                )
            }
        ) {
            val target = pendingDeleteProfile
            if (target != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.coral.copy(alpha = 0.1f))
                        .border(1.dp, c.coral.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Danger warning",
                            tint = c.coral,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Permanent Database Erasure",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = c.coral
                        )
                    }
                    Text(
                        text = "Deleting '${target.name}' will permanently erase its entire database (${target.dbName}), including all accounts, transactions, budgets, debts, split groups, goals, and notes inside this profile.",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.5.sp,
                        color = c.ink800
                    )
                    Text(
                        text = "This action cannot be undone. Other profiles will remain untouched. If you need a backup of '${target.name}', switch to it and export a JSON backup first.",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = c.ink700
                    )
                }
            }
        }

        // Confirmation Modal for Restore from Google Drive
        PocketModal(
            open = pendingDriveRestoreFile != null,
            onClose = { viewModel.dismissDriveRestoreDialog() },
            title = "Restore '${state.activeProfile.name}' from Google Drive?",
            sub = "Warning: This will replace all current records in your active profile",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { viewModel.dismissDriveRestoreDialog() }
                )
                PocketBtn(
                    text = "Yes, Restore from Drive",
                    variant = BtnVariant.AMBER,
                    onClick = {
                        viewModel.confirmRestoreFromGoogleDrive(context) { recoveryIntent ->
                            googleSignInLauncher.launch(recoveryIntent)
                        }
                    }
                )
            }
        ) {
            val cloudFile = pendingDriveRestoreFile
            if (cloudFile != null) {
                WellBox(padding = 12.dp) {
                    Text(
                        text = "Cloud Backup Found: ${cloudFile.name}",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.ink900
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Last modified on Drive: ${cloudFile.formattedModifiedTime}",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = c.ink700
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Restoring this cloud snapshot will overwrite all current accounts, transactions, budgets, debts, split groups, savings goals, notes and tasks in the '${state.activeProfile.name}' profile. Other profiles will not be affected.",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = c.coral
                    )
                }
            }
        }

        // Destructive Confirmation Modal for Individual Module Clear
        PocketModal(
            open = pendingClearSpec != null,
            onClose = { pendingClearSpec = null },
            title = pendingClearSpec?.let { "Clear ${it.title}?" } ?: "Clear data?",
            sub = "This action is permanent and cannot be undone",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { pendingClearSpec = null }
                )
                PocketBtn(
                    text = "Yes, clear data",
                    variant = BtnVariant.DANGER,
                    onClick = {
                        val target = pendingClearSpec ?: return@PocketBtn
                        viewModel.clearSpecificDataModule(target.key)
                        pendingClearSpec = null
                    }
                )
            }
        ) {
            val target = pendingClearSpec
            if (target != null) {
                WellBox(padding = 12.dp) {
                    Text(
                        text = "Warning: You are about to permanently delete ${FormatUtils.bn(target.count)} record(s) from ${target.title.substringBefore(" (")}.",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = c.coral
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Your Accounts, Categories and App Settings will not be deleted. We strongly recommend saving a JSON backup before proceeding.",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = c.ink700
                    )
                }
            }
        }

        // Destructive Confirmation Modal for Clear All App Data (Reset)
        PocketModal(
            open = confirmClearAllOpen,
            onClose = { confirmClearAllOpen = false },
            title = "Clear All App Data (Reset)?",
            sub = "Permanent factory reset of your local database",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { confirmClearAllOpen = false }
                )
                PocketBtn(
                    text = "Reset everything",
                    variant = BtnVariant.DANGER,
                    onClick = {
                        viewModel.clearAllAppData(reseedDefaults = true)
                        confirmClearAllOpen = false
                    }
                )
            }
        ) {
            WellBox(padding = 12.dp) {
                Text(
                    text = "Warning: This will permanently erase all your transactions, budgets, debts, split groups, savings goals, recurring schedules, contacts, notes, tasks, checklists and custom accounts.",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = c.coral
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "This action cannot be undone. Please export a JSON backup first if you may need to restore your records later.",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = c.ink700
                )
            }
        }
    }

    val activeAccountEntitiesForRules = remember(state.accounts) {
        state.accounts.map { it.entity }.filter { !it.isArchived }
    }
    com.example.ui.components.MerchantRulesSheet(
        open = merchantRulesOpen,
        categories = state.allCategoriesFlat,
        activeAccounts = activeAccountEntitiesForRules,
        onRulesChanged = { merchantRuleCount = it },
        onDismiss = {
            merchantRulesOpen = false
            merchantRuleCount = merchantRulesStore.loadRules().size
        }
    )
}

@Composable
private fun SettingsHubNavCard(
    title: String,
    sub: String,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector,
    badgeText: String? = null,
    badgeTone: BadgeTone = BadgeTone.NEUTRAL,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val c = PocketTheme.colors
    Panel(padded = false) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .let { m -> if (!testTag.isNullOrBlank()) m.testTag(testTag) else m }
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(c.brand50)
                        .border(1.dp, c.brand600.copy(alpha = 0.22f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = c.brand700,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = c.ink900,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!badgeText.isNullOrBlank()) {
                            PocketBadge(text = badgeText, tone = badgeTone)
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = sub,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = c.ink600
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(c.paper200.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open $title",
                    tint = c.ink700,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    sub: String,
    right: @Composable () -> Unit
) {
    val c = PocketTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = c.ink900)
            Text(sub, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
        }
        right()
    }
}
