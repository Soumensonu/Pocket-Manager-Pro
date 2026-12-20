package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.ReportModule
import com.example.viewmodel.AppScreen

enum class FeatureFlagKey(
    val prefKey: String,
    val title: String,
    val description: String
) {
    SMART_SMS_GMAIL_READER(
        prefKey = "smart_sms_gmail_reader",
        title = "Smart SMS & Gmail Auto-Reader",
        description = "Pending SMS Review queue, auto-detection & listener entry"
    ),
    CREDIT_CARDS(
        prefKey = "credit_cards",
        title = "Credit Card Manager",
        description = "Card due & limit summaries, Pay Card Bill & card reports"
    ),
    DEBTS_AND_LOANS(
        prefKey = "debts_and_loans",
        title = "Debts, Interest & Mediator Loans",
        description = "Debts & Dues module, loan interest & mediator reports"
    ),
    SPLIT_AND_SHARE(
        prefKey = "split_and_share",
        title = "Split & Share Expenses",
        description = "Group split settlements & Convert to Split action"
    ),
    GOALS_AND_BUDGETS(
        prefKey = "goals_and_budgets",
        title = "Savings Goals & Budgets",
        description = "Goals, Budgets, goal deposit entry & goal/budget reports"
    ),
    RECURRING_AND_DEPOSITS(
        prefKey = "recurring_and_deposits",
        title = "Recurring Bills & Interest Deposits",
        description = "Recurring payments, interest deposits & schedule reports"
    ),
    CLIENT_PROJECTS(
        prefKey = "client_projects",
        title = "Client Projects & Partner Share",
        description = "Client contracts, milestones, partner splits & project ledger"
    ),
    NOTES_AND_CHECKLISTS(
        prefKey = "notes_and_checklists",
        title = "Notes & Checklists",
        description = "Notes, Checklists, Link Note chips & checklist reports"
    ),
    INVESTMENTS(
        prefKey = "investments",
        title = "Investments & Valuations",
        description = "Portfolio tracking, market checkpoints, SIP links & insights"
    )
}

data class FeatureFlags(
    val smartSmsGmailReader: Boolean = true,
    val creditCards: Boolean = true,
    val debtsAndLoans: Boolean = true,
    val splitAndShare: Boolean = true,
    val goalsAndBudgets: Boolean = true,
    val recurringAndDeposits: Boolean = true,
    val clientProjects: Boolean = true,
    val notesAndChecklists: Boolean = true,
    val investments: Boolean = true
) {
    fun isEnabled(key: FeatureFlagKey): Boolean = when (key) {
        FeatureFlagKey.SMART_SMS_GMAIL_READER -> smartSmsGmailReader
        FeatureFlagKey.CREDIT_CARDS -> creditCards
        FeatureFlagKey.DEBTS_AND_LOANS -> debtsAndLoans
        FeatureFlagKey.SPLIT_AND_SHARE -> splitAndShare
        FeatureFlagKey.GOALS_AND_BUDGETS -> goalsAndBudgets
        FeatureFlagKey.RECURRING_AND_DEPOSITS -> recurringAndDeposits
        FeatureFlagKey.CLIENT_PROJECTS -> clientProjects
        FeatureFlagKey.NOTES_AND_CHECKLISTS -> notesAndChecklists
        FeatureFlagKey.INVESTMENTS -> investments
    }

    fun withFlag(key: FeatureFlagKey, enabled: Boolean): FeatureFlags = when (key) {
        FeatureFlagKey.SMART_SMS_GMAIL_READER -> copy(smartSmsGmailReader = enabled)
        FeatureFlagKey.CREDIT_CARDS -> copy(creditCards = enabled)
        FeatureFlagKey.DEBTS_AND_LOANS -> copy(debtsAndLoans = enabled)
        FeatureFlagKey.SPLIT_AND_SHARE -> copy(splitAndShare = enabled)
        FeatureFlagKey.GOALS_AND_BUDGETS -> copy(goalsAndBudgets = enabled)
        FeatureFlagKey.RECURRING_AND_DEPOSITS -> copy(recurringAndDeposits = enabled)
        FeatureFlagKey.CLIENT_PROJECTS -> copy(clientProjects = enabled)
        FeatureFlagKey.NOTES_AND_CHECKLISTS -> copy(notesAndChecklists = enabled)
        FeatureFlagKey.INVESTMENTS -> copy(investments = enabled)
    }

    val enabledCount: Int
        get() = FeatureFlagKey.entries.count { isEnabled(it) }

    val totalCount: Int
        get() = FeatureFlagKey.entries.size

    val allEnabled: Boolean
        get() = enabledCount == totalCount

    /**
     * Core essentials (Dashboard, Accounts, Transactions, Insights, Member Report,
     * Reports & PDF, People, Reminders, Tasks, Categories, Settings) always return true
     * so users can never lock themselves out of the app.
     */
    fun isScreenEnabled(screen: AppScreen): Boolean = when (screen) {
        AppScreen.DEBTS -> debtsAndLoans
        AppScreen.SPLIT -> splitAndShare
        AppScreen.GOALS, AppScreen.BUDGETS -> goalsAndBudgets
        AppScreen.RECURRING -> recurringAndDeposits
        AppScreen.CLIENT_PROJECTS -> clientProjects
        AppScreen.NOTES, AppScreen.CHECKLISTS -> notesAndChecklists
        AppScreen.INVESTMENTS -> investments
        else -> true
    }

    /**
     * Basic/core reports always return true; optional module reports hide cleanly
     * whenever their parent feature toggle is turned OFF.
     */
    fun isReportEnabled(module: ReportModule): Boolean = when (module) {
        ReportModule.CREDIT_CARD_FEES -> creditCards
        ReportModule.DEBTS_DUES,
        ReportModule.LOAN_INTEREST_LEDGER,
        ReportModule.MEDIATOR_LOANS -> debtsAndLoans
        ReportModule.SPLIT_SETTLEMENT -> splitAndShare
        ReportModule.SAVINGS_GOAL_LIFECYCLE,
        ReportModule.BUDGETS_VS_ACTUAL -> goalsAndBudgets
        ReportModule.RECURRING_BILLS -> recurringAndDeposits
        ReportModule.CLIENT_PROJECTS -> clientProjects
        ReportModule.CHECKLISTS_TASKS -> notesAndChecklists
        else -> true
    }

    companion object {
        val ALL_ON = FeatureFlags()
    }
}

/**
 * Lightweight SharedPreferences store for per-workspace module visibility toggles.
 * All flags default safely to TRUE so existing users keep every module visible on upgrade,
 * and toggling a module OFF never deletes or alters any Room database records.
 */
class FeatureFlagsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun scopedKey(profileId: String, key: FeatureFlagKey): String {
        val safeProfile = profileId.trim().ifBlank { "default" }
        return "${safeProfile}__${key.prefKey}"
    }

    fun loadFlags(profileId: String): FeatureFlags {
        return FeatureFlags(
            smartSmsGmailReader = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.SMART_SMS_GMAIL_READER), true),
            creditCards = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.CREDIT_CARDS), true),
            debtsAndLoans = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.DEBTS_AND_LOANS), true),
            splitAndShare = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.SPLIT_AND_SHARE), true),
            goalsAndBudgets = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.GOALS_AND_BUDGETS), true),
            recurringAndDeposits = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.RECURRING_AND_DEPOSITS), true),
            clientProjects = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.CLIENT_PROJECTS), true),
            notesAndChecklists = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.NOTES_AND_CHECKLISTS), true),
            investments = prefs.getBoolean(scopedKey(profileId, FeatureFlagKey.INVESTMENTS), true)
        )
    }

    fun setFlag(profileId: String, key: FeatureFlagKey, enabled: Boolean): FeatureFlags {
        prefs.edit().putBoolean(scopedKey(profileId, key), enabled).apply()
        return loadFlags(profileId)
    }

    fun resetAll(profileId: String): FeatureFlags {
        val editor = prefs.edit()
        FeatureFlagKey.entries.forEach { key ->
            editor.putBoolean(scopedKey(profileId, key), true)
        }
        editor.apply()
        return FeatureFlags.ALL_ON
    }

    companion object {
        private const val PREFS_NAME = "pocket_feature_flags_prefs"
    }
}
