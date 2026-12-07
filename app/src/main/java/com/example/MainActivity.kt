package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.FormatUtils
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: PocketManagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.lockAppNow()
        }
    }
}

private val DOCK_SCREENS = listOf(
    AppScreen.DASHBOARD,
    AppScreen.TRANSACTIONS,
    AppScreen.REMINDERS,
    AppScreen.NOTES,
    AppScreen.SETTINGS
)

private fun screenIcon(screen: AppScreen): ImageVector {
    return when (screen) {
        AppScreen.DASHBOARD -> Icons.Default.Dashboard
        AppScreen.INSIGHTS -> Icons.Default.PieChart
        AppScreen.REPORTS -> Icons.Default.PictureAsPdf
        AppScreen.ACCOUNTS -> Icons.Default.AccountBalanceWallet
        AppScreen.TRANSACTIONS -> Icons.Default.SwapHoriz
        AppScreen.PEOPLE -> Icons.Default.Contacts
        AppScreen.DEBTS -> Icons.Default.Payments
        AppScreen.SPLIT -> Icons.Default.Groups
        AppScreen.RECURRING -> Icons.Default.Repeat
        AppScreen.BUDGETS -> Icons.Default.Speed
        AppScreen.GOALS -> Icons.Default.TrackChanges
        AppScreen.REMINDERS -> Icons.Default.Event
        AppScreen.CHECKLISTS -> Icons.Default.Checklist
        AppScreen.TASKS -> Icons.AutoMirrored.Filled.ListAlt
        AppScreen.NOTES -> Icons.Default.StickyNote2
        AppScreen.CATEGORIES -> Icons.Default.AccountTree
        AppScreen.SETTINGS -> Icons.Default.Settings
    }
}

@Composable
fun PocketManagerShell(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val canGoBack by viewModel.canNavigateBack.collectAsStateWithLifecycle()
    val quickOpen by viewModel.quickAddOpen.collectAsStateWithLifecycle()
    val quickMode by viewModel.quickAddMode.collectAsStateWithLifecycle()
    val searchOpen by viewModel.globalSearchOpen.collectAsStateWithLifecycle()
    val notifOpen by viewModel.notificationCenterOpen.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    BackHandler(enabled = drawerState.isOpen || canGoBack || currentScreen != AppScreen.DASHBOARD) {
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
                    topBar = {
                        TopAppBarHeader(
                            currentScreen = currentScreen,
                            state = state,
                            showMenuButton = !isExpandedScreen,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onNavigate = { viewModel.navigateTo(it) },
                            onOpenSearch = { viewModel.openGlobalSearch() },
                            onOpenNotifications = { viewModel.openNotificationCenter() },
                            onOpenQuickAdd = { viewModel.openQuickAdd(QuickMode.EXPENSE) }
                        )
                    },
                    bottomBar = {
                        if (!isExpandedScreen) {
                            BottomNavigationDock(
                                currentScreen = currentScreen,
                                onSelectScreen = { viewModel.navigateTo(it) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        val scrollState = rememberScrollState()
                        LaunchedEffect(currentScreen) {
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
                                    AppScreen.DASHBOARD -> DashboardScreen(state, viewModel)
                                    AppScreen.INSIGHTS -> InsightsScreen(state, viewModel)
                                    AppScreen.REPORTS -> ReportsScreen(state, viewModel)
                                    AppScreen.ACCOUNTS -> AccountsScreen(state, viewModel)
                                    AppScreen.TRANSACTIONS -> TransactionsScreen(state, viewModel)
                                    AppScreen.PEOPLE -> PeopleScreen(state, viewModel)
                                    AppScreen.DEBTS -> DebtsScreen(state, viewModel)
                                    AppScreen.SPLIT -> SplitScreen(state, viewModel)
                                    AppScreen.RECURRING -> RecurringScreen(state, viewModel)
                                    AppScreen.BUDGETS -> BudgetsScreen(state, viewModel)
                                    AppScreen.GOALS -> GoalsScreen(state, viewModel)
                                    AppScreen.REMINDERS -> RemindersScreen(state, viewModel)
                                    AppScreen.CHECKLISTS -> ChecklistsScreen(state, viewModel)
                                    AppScreen.TASKS -> TasksScreen(state, viewModel)
                                    AppScreen.NOTES -> NotesScreen(state, viewModel)
                                    AppScreen.CATEGORIES -> CategoriesScreen(state, viewModel)
                                    AppScreen.SETTINGS -> SettingsScreen(state, viewModel)
                                }
                            }
                            Spacer(modifier = Modifier.height(28.dp))
                        }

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

            QuickAddModal(
                open = quickOpen,
                initialMode = quickMode,
                state = state,
                viewModel = viewModel,
                onClose = { viewModel.closeQuickAdd() }
            )

            GlobalSearchModal(
                open = searchOpen,
                state = state,
                viewModel = viewModel,
                onClose = { viewModel.closeGlobalSearch() }
            )

            UnifiedNotificationCenterModal(
                open = notifOpen,
                state = state,
                viewModel = viewModel,
                onClose = { viewModel.closeNotificationCenter() }
            )
        }
    }
}

@Composable
private fun TopAppBarHeader(
    currentScreen: AppScreen,
    state: AppUiState,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showMenuButton) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("open_drawer_button")
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.verticalGradient(listOf(c.paper50, c.paper200)))
                        .border(1.dp, c.ink900.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        .clickable { onOpenDrawer() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Open navigation menu",
                        tint = c.ink900,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentScreen.hint.uppercase(),
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.2.sp,
                    color = c.ink600,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = currentScreen.label,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = c.ink900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Global Search Button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .testTag("global_search_button")
                    .clip(RoundedCornerShape(11.dp))
                    .background(c.paper50)
                    .border(1.dp, c.ink900.copy(alpha = 0.1f), RoundedCornerShape(11.dp))
                    .clickable { onOpenSearch() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Global Search",
                    tint = c.ink800,
                    modifier = Modifier.size(19.dp)
                )
            }

            // Unified Notification & Alert Center Bell Icon
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .testTag("notification_center_button")
                    .clip(RoundedCornerShape(11.dp))
                    .background(c.paper50)
                    .border(1.dp, c.ink900.copy(alpha = 0.1f), RoundedCornerShape(11.dp))
                    .clickable { onOpenNotifications() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsNone,
                    contentDescription = "Notification & Alert Center",
                    tint = c.ink800,
                    modifier = Modifier.size(20.dp)
                )
                if (alertCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(c.coral),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = FormatUtils.bn(alertCount.coerceAtMost(99)),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.5.sp,
                            color = Color.White
                        )
                    }
                }
            }

            // Profile Avatar
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(parseHexColor(state.settings.avatarColor))
                    .clickable { onNavigate(AppScreen.SETTINGS) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color.White
                )
            }

            // Quick Add Button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .testTag("top_quick_add_button")
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(c.brand500, c.brand700)))
                    .clickable { onOpenQuickAdd() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "New entry",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
    }
}

@Composable
private fun BottomNavigationDock(
    currentScreen: AppScreen,
    onSelectScreen: (AppScreen) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF06110E))
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DOCK_SCREENS.forEach { screen ->
            val active = currentScreen == screen
            Column(
                modifier = Modifier
                    .weight(1f)
                    .testTag("dock_${screen.route}")
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) Color.White.copy(alpha = 0.1f) else Color.Transparent)
                    .clickable { onSelectScreen(screen) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = screenIcon(screen),
                    contentDescription = screen.label,
                    tint = if (active) Color(0xFF4EE0B0) else Color(0xFF8BA39A),
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = screen.label.split(" ").first(),
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    color = if (active) Color(0xFF4EE0B0) else Color(0xFF8BA39A),
                    maxLines = 1
                )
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
    onToggleTheme: () -> Unit
) {
    val groups = remember {
        AppScreen.entries.groupBy { it.group }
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
                    text = "Income · Expense · Transfer · Goal",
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
                                contentDescription = item.label,
                                tint = if (active) Color(0xFF4EE0B0) else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(17.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.label,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.65f)
                                )
                                Text(
                                    text = item.hint,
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
