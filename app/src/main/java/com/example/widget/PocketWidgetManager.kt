package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.R
import com.example.data.ChecklistItemEntity
import com.example.data.NoteEntity
import com.example.data.PocketDatabase
import com.example.data.ProfileManager
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object WidgetContract {
    const val EXTRA_WIDGET_ACTION = "com.example.pocketmanager.EXTRA_WIDGET_ACTION"
    const val EXTRA_SMS_DETECTED_ID = "com.example.pocketmanager.EXTRA_SMS_DETECTED_ID"

    // Deep-link actions handled by MainActivity -> PocketManagerViewModel
    const val ACTION_ADD_EXPENSE = "ADD_EXPENSE"
    const val ACTION_ADD_INCOME = "ADD_INCOME"
    const val ACTION_ADD_SPLIT = "ADD_SPLIT"
    const val ACTION_ADD_NOTE = "ADD_NOTE"
    const val ACTION_OPEN_SPLIT = "OPEN_SPLIT"
    const val ACTION_OPEN_DEBTS = "OPEN_DEBTS"
    const val ACTION_OPEN_CHECKLISTS = "OPEN_CHECKLISTS"
    const val ACTION_OPEN_NOTES = "OPEN_NOTES"
    const val ACTION_OPEN_REMINDERS = "OPEN_REMINDERS"
    const val ACTION_OPEN_SMS_REVIEW = "OPEN_SMS_REVIEW"
    const val ACTION_OPEN_DASHBOARD = "OPEN_DASHBOARD"

    // Widget-local broadcast actions
    const val BROADCAST_REFRESH_WIDGETS = "com.example.pocketmanager.widget.ACTION_REFRESH"
    const val BROADCAST_TOGGLE_CHECKLIST_ITEM = "com.example.pocketmanager.widget.ACTION_TOGGLE_CHECKLIST_ITEM"
    const val EXTRA_CHECKLIST_ITEM_ID = "extra_checklist_item_id"
    const val EXTRA_CHECKLIST_ID = "extra_checklist_id"
    const val EXTRA_WIDGET_DB_NAME = "extra_widget_db_name"

    fun createDeepLinkPendingIntent(
        context: Context,
        widgetAction: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.example.pocketmanager.WIDGET_NAV_$widgetAction"
            putExtra(EXTRA_WIDGET_ACTION, widgetAction)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun createRefreshPendingIntent(
        context: Context,
        providerClass: Class<*>,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, providerClass).apply {
            action = BROADCAST_REFRESH_WIDGETS
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

data class QuickPulseWidgetData(
    val workspaceName: String,
    val isBusinessWorkspace: Boolean,
    val totalBalancePaise: Long,
    val todayIncomePaise: Long,
    val todayExpensePaise: Long,
    val pendingSmsCount: Int
)

data class WidgetDueRow(
    val title: String,
    val dueLabel: String,
    val amountPaise: Long,
    val isReceivable: Boolean,
    val isOverdue: Boolean,
    val targetAction: String
)

data class SplitAndDuesWidgetData(
    val workspaceName: String,
    val youGetBackPaise: Long,
    val youOwePaise: Long,
    val activeUnsettledGroups: Int,
    val upcomingDues: List<WidgetDueRow>
)

data class ChecklistWidgetData(
    val dbName: String,
    val checklistId: Int?,
    val title: String,
    val checkedCount: Int,
    val totalCount: Int,
    val visibleItems: List<ChecklistItemEntity>,
    val trackCost: Boolean = true
)

data class PinnedNoteWidgetData(
    val note: NoteEntity?,
    val totalActiveNotes: Int
)

object ChecklistWidgetPrefs {
    private const val PREFS_NAME = "checklist_widget_prefs"
    private const val KEY_PREFIX = "pinned_checklist_id_"

    fun getPinnedChecklistId(context: Context, dbName: String): Int? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val value = prefs.getInt(KEY_PREFIX + dbName, -1)
        return value.takeIf { it > 0 }
    }

    fun setPinnedChecklistId(context: Context, dbName: String, checklistId: Int?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (checklistId != null && checklistId > 0) {
                putInt(KEY_PREFIX + dbName, checklistId)
            } else {
                remove(KEY_PREFIX + dbName)
            }
        }.apply()
    }
}

object PocketWidgetDataLoader {

    suspend fun loadQuickPulse(context: Context): QuickPulseWidgetData {
        val appCtx = context.applicationContext
        val profile = ProfileManager.getInstance(appCtx).getActiveProfile()
        val dao = PocketDatabase.getDatabase(appCtx, profile.dbName).pocketDao()
        val today = FormatUtils.todayStr()

        val accounts = dao.getAccountsList()
        val txs = dao.getTransactionsList()
        val goalTxns = dao.getGoalTransactionsList()
        val debtPays = dao.getDebtPaymentsList()
        val debts = dao.getDebtsList()
        val settlements = dao.getSettlementsList()
        val groupExps = dao.getGroupExpensesList()
        val groupParts = dao.getGroupParticipantsList()
        val detectedPayments = dao.getDetectedPaymentsList()

        val computedAccounts = FinanceEngine.computeAccounts(
            accts = accounts,
            txs = txs,
            goalTxns = goalTxns,
            debtPays = debtPays,
            debts = debts,
            stls = settlements,
            gexps = groupExps,
            groupParts = groupParts
        )

        val totalBalancePaise = computedAccounts
            .filter { !it.entity.isArchived }
            .sumOf { MemberExpenseReportEngine.toMinorUnits(it.balance) }

        val todayIncomePaise = txs
            .filter { it.type == "income" && it.date == today }
            .sumOf { MemberExpenseReportEngine.toMinorUnits(it.amount) }

        val selfPartIds = groupParts.filter { it.isSelf }.map { it.id }.toSet()
        val todayTxExpensePaise = txs
            .filter { it.type == "expense" && it.date == today }
            .sumOf { MemberExpenseReportEngine.toMinorUnits(it.amount) }
        val todaySplitExpensePaise = groupExps
            .filter { ge ->
                val paidBySelf = ge.paidByParticipantId == null ||
                    selfPartIds.isEmpty() ||
                    selfPartIds.contains(ge.paidByParticipantId)
                paidBySelf && ge.affectAccountBalance && ge.accountId != null && ge.date == today
            }
            .sumOf { MemberExpenseReportEngine.toMinorUnits(it.amount) }

        val pendingSmsCount = detectedPayments.count { !it.isImported && !it.isDismissed }

        return QuickPulseWidgetData(
            workspaceName = profile.name,
            isBusinessWorkspace = profile.isBusinessOrWorkWorkspace(),
            totalBalancePaise = totalBalancePaise,
            todayIncomePaise = todayIncomePaise,
            todayExpensePaise = todayTxExpensePaise + todaySplitExpensePaise,
            pendingSmsCount = pendingSmsCount
        )
    }

    suspend fun loadSplitAndDues(context: Context): SplitAndDuesWidgetData {
        val appCtx = context.applicationContext
        val profile = ProfileManager.getInstance(appCtx).getActiveProfile()
        val dao = PocketDatabase.getDatabase(appCtx, profile.dbName).pocketDao()
        val today = FormatUtils.todayStr()

        val groups = dao.getSplitGroupsList()
        val parts = dao.getGroupParticipantsList()
        val exps = dao.getGroupExpensesList()
        val stls = dao.getSettlementsList()
        val accts = dao.getAccountsList()
        val cats = dao.getCategoriesList()

        val computedGroups = FinanceEngine.computeGroups(
            groups = groups,
            parts = parts,
            exps = exps,
            stls = stls,
            accts = accts,
            cats = cats
        )

        val youGetBackPaise = computedGroups.sumOf { it.youGetBackPaise }
        val youOwePaise = computedGroups.sumOf { it.youOwePaise }
        val activeUnsettledGroups = computedGroups.count { it.unsettledPaise > 0L }

        val debts = dao.getDebtsList()
        val debtPays = dao.getDebtPaymentsList()
        val smsLogs = dao.getSmsLogsList()
        val computedDebts = FinanceEngine.computeDebts(debts, debtPays, smsLogs, accts)

        val debtDueRows = computedDebts
            .mapNotNull { dd ->
                val remainingPaise = MemberExpenseReportEngine.toMinorUnits(dd.remaining)
                if (remainingPaise <= 0L || dd.entity.status == "paid") return@mapNotNull null
                val sortDays = dd.daysLeft ?: 9999
                val dueLabel = when {
                    dd.daysLeft == null -> if (dd.entity.kind == "receivable") "To receive" else "To pay"
                    dd.daysLeft < 0 -> "Overdue ${-dd.daysLeft}d"
                    dd.daysLeft == 0 -> "Due today"
                    dd.daysLeft == 1 -> "Due tomorrow"
                    else -> "Due ${FormatUtils.shortDate(dd.entity.dueDate)}"
                }
                sortDays to WidgetDueRow(
                    title = dd.entity.partyName.ifBlank { dd.entity.reason ?: "Due" },
                    dueLabel = dueLabel,
                    amountPaise = remainingPaise,
                    isReceivable = dd.entity.kind == "receivable",
                    isOverdue = dd.isOverdue,
                    targetAction = WidgetContract.ACTION_OPEN_DEBTS
                )
            }
            .sortedBy { it.first }
            .map { it.second }

        val combinedDues = if (debtDueRows.size >= 2) {
            debtDueRows.take(2)
        } else {
            val recurringRows = dao.getRecurringPaymentsList()
                .filter { it.isActive && it.status == "active" }
                .mapNotNull { rec ->
                    val amtPaise = MemberExpenseReportEngine.toMinorUnits(rec.amount)
                    if (amtPaise <= 0L) return@mapNotNull null
                    val days = FormatUtils.daysBetween(today, rec.nextDueDate)
                    val label = when {
                        days < 0 -> "Overdue ${-days}d"
                        days == 0 -> "Due today"
                        days == 1 -> "Due tomorrow"
                        else -> "Due ${FormatUtils.shortDate(rec.nextDueDate)}"
                    }
                    days to WidgetDueRow(
                        title = rec.name,
                        dueLabel = label,
                        amountPaise = amtPaise,
                        isReceivable = false,
                        isOverdue = days < 0,
                        targetAction = WidgetContract.ACTION_OPEN_DEBTS
                    )
                }
                .sortedBy { it.first }
                .map { it.second }

            (debtDueRows + recurringRows).take(2)
        }

        return SplitAndDuesWidgetData(
            workspaceName = profile.name,
            youGetBackPaise = youGetBackPaise,
            youOwePaise = youOwePaise,
            activeUnsettledGroups = activeUnsettledGroups,
            upcomingDues = combinedDues
        )
    }

    suspend fun loadChecklist(context: Context): ChecklistWidgetData {
        val appCtx = context.applicationContext
        val profile = ProfileManager.getInstance(appCtx).getActiveProfile()
        val dao = PocketDatabase.getDatabase(appCtx, profile.dbName).pocketDao()

        val activeLists = dao.getChecklistsList().filter { !it.isArchived }
        val allItems = dao.getChecklistItemsList()

        if (activeLists.isEmpty()) {
            return ChecklistWidgetData(
                dbName = profile.dbName,
                checklistId = null,
                title = appCtx.getString(R.string.widget_checklist_no_active),
                checkedCount = 0,
                totalCount = 0,
                visibleItems = emptyList(),
                trackCost = false
            )
        }

        // Prefer the user-pinned checklist if it still exists and is active; otherwise fall back to newest active list
        val pinnedId = ChecklistWidgetPrefs.getPinnedChecklistId(appCtx, profile.dbName)
        val selectedList = pinnedId?.let { id -> activeLists.firstOrNull { it.id == id } }
            ?: activeLists.firstOrNull { cl ->
                allItems.any { it.checklistId == cl.id && !it.isChecked }
            }
            ?: activeLists.first()

        val listItems = allItems
            .filter { it.checklistId == selectedList.id }
            .sortedWith(
                compareBy<ChecklistItemEntity> { it.isChecked }
                    .thenBy { it.sortOrder }
                    .thenBy { it.id }
            )

        val checkedCount = listItems.count { it.isChecked }
        return ChecklistWidgetData(
            dbName = profile.dbName,
            checklistId = selectedList.id,
            title = selectedList.title,
            checkedCount = checkedCount,
            totalCount = listItems.size,
            visibleItems = listItems,
            trackCost = selectedList.trackCost
        )
    }

    suspend fun loadPinnedNote(context: Context): PinnedNoteWidgetData {
        val appCtx = context.applicationContext
        val profile = ProfileManager.getInstance(appCtx).getActiveProfile()
        val dao = PocketDatabase.getDatabase(appCtx, profile.dbName).pocketDao()

        val activeNotes = dao.getNotesList()
            .filter { !it.isArchived }
            .sortedWith(compareByDescending<NoteEntity> { it.isPinned }.thenByDescending { it.updatedAt })

        return PinnedNoteWidgetData(
            note = activeNotes.firstOrNull(),
            totalActiveNotes = activeNotes.size
        )
    }

    fun formatCompactInr(paise: Long): String {
        val absP = kotlin.math.abs(paise)
        val useCompact = absP >= 10_000_000L // ₹1,00,000+ uses compact in tight widget tiles
        val formatted = MemberExpenseReportEngine.formatMinorUnits(absP, compact = useCompact)
        return if (paise < 0L) "-$formatted" else formatted
    }
}

object PocketWidgetUpdater {
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAllWidgets(context: Context) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            runCatching {
                val mgr = AppWidgetManager.getInstance(appCtx)
                val quickIds = mgr.getAppWidgetIds(ComponentName(appCtx, QuickPulseWidgetProvider::class.java))
                if (quickIds.isNotEmpty()) {
                    QuickPulseWidgetProvider.updateWidgetsSuspend(appCtx, mgr, quickIds)
                }

                val splitIds = mgr.getAppWidgetIds(ComponentName(appCtx, SplitAndDuesWidgetProvider::class.java))
                if (splitIds.isNotEmpty()) {
                    SplitAndDuesWidgetProvider.updateWidgetsSuspend(appCtx, mgr, splitIds)
                }

                val checklistIds = mgr.getAppWidgetIds(ComponentName(appCtx, InteractiveChecklistWidgetProvider::class.java))
                if (checklistIds.isNotEmpty()) {
                    InteractiveChecklistWidgetProvider.updateWidgetsSuspend(appCtx, mgr, checklistIds)
                }

                val noteIds = mgr.getAppWidgetIds(ComponentName(appCtx, PinnedNoteWidgetProvider::class.java))
                if (noteIds.isNotEmpty()) {
                    PinnedNoteWidgetProvider.updateWidgetsSuspend(appCtx, mgr, noteIds)
                }
            }
        }
    }

    fun refreshChecklistWidgets(context: Context) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            runCatching {
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(ComponentName(appCtx, InteractiveChecklistWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    InteractiveChecklistWidgetProvider.updateWidgetsSuspend(appCtx, mgr, ids)
                }
            }
        }
    }
}
