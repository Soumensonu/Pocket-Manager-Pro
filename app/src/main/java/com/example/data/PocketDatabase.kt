package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        PersonEntity::class,
        FamilyMemberEntity::class,
        RecurringPaymentEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        BudgetItemEntity::class,
        SplitGroupEntity::class,
        GroupParticipantEntity::class,
        GroupExpenseEntity::class,
        SettlementEntity::class,
        DebtEntity::class,
        DebtPaymentEntity::class,
        SmsLogEntity::class,
        GoalEntity::class,
        GoalTransactionEntity::class,
        ReminderEntity::class,
        TodoEntity::class,
        NoteEntity::class,
        ChecklistEntity::class,
        ChecklistItemEntity::class,
        DetectedPaymentEntity::class,
        AppSettingEntity::class,
        ClientEntity::class,
        ClientProjectEntity::class,
        ProjectPaymentEntity::class,
        ProjectExpenseEntity::class,
        ProjectPartnerEntity::class,
        ExpenseTemplateEntity::class,
        ExpenseTemplateItemEntity::class,
        BudgetTemplateEntity::class,
        BudgetTemplateItemEntity::class,
        InvestmentEntity::class,
        InvestmentValuationEntity::class
    ],
    version = 15,
    exportSchema = false
)
abstract class PocketDatabase : RoomDatabase() {
    abstract fun pocketDao(): PocketDao
    abstract fun clientProjectDao(): ClientProjectDao
    abstract fun templateAndInvestmentDao(): TemplateAndInvestmentDao

    companion object {
        private const val SEED_PREFS_NAME = "pocket_db_seed_prefs"
        private val INSTANCES = mutableMapOf<String, PocketDatabase>()
        private val initializedDbs = mutableSetOf<String>()
        private val seedMutex = Mutex()

        data class MainSeed(
            val name: String,
            val kind: String,
            val color: String,
            val icon: String,
            val subs: List<Pair<String, String>>
        )

        val DEFAULT_CATEGORY_SEEDS: List<MainSeed> = listOf(
            // 8 Expense Main Categories
            MainSeed(
                name = "Food & Dining",
                kind = "expense",
                color = "#0b6b54",
                icon = "utensils",
                subs = listOf(
                    "Groceries" to "shopping-basket",
                    "Restaurants & Dining" to "utensils",
                    "Tea, Coffee & Snacks" to "cup-soda",
                    "Online Food Order" to "sandwich"
                )
            ),
            MainSeed(
                name = "Housing & Bills",
                kind = "expense",
                color = "#0e7490",
                icon = "house",
                subs = listOf(
                    "House Rent" to "home",
                    "Electricity & Water" to "zap",
                    "Gas / LPG" to "flame",
                    "Mobile & Internet" to "wifi",
                    "Maintenance & Repairs" to "sofa"
                )
            ),
            MainSeed(
                name = "Travel & Vehicle",
                kind = "expense",
                color = "#1d4ed8",
                icon = "car",
                subs = listOf(
                    "Fuel" to "fuel",
                    "Bus, Train & Auto" to "bus",
                    "Cab & Taxi" to "car",
                    "Vehicle Service & Insurance" to "bike",
                    "Trips & Hotel" to "bed"
                )
            ),
            MainSeed(
                name = "Shopping & Personal",
                kind = "expense",
                color = "#7c3aed",
                icon = "shopping-bag",
                subs = listOf(
                    "Clothing & Footwear" to "shirt",
                    "Electronics & Gadgets" to "laptop",
                    "Personal Care & Salon" to "sparkles",
                    "Household Items" to "shopping-cart"
                )
            ),
            MainSeed(
                name = "Health & Medical",
                kind = "expense",
                color = "#e2574c",
                icon = "heart-pulse",
                subs = listOf(
                    "Medicines & Pharmacy" to "pill",
                    "Doctor & Hospital" to "stethoscope",
                    "Lab Tests & Checkup" to "heart-pulse",
                    "Fitness & Sports" to "flame"
                )
            ),
            MainSeed(
                name = "Events & Celebrations",
                kind = "expense",
                color = "#e8a33d",
                icon = "party-popper",
                subs = listOf(
                    "Weddings & Ceremonies" to "party-popper",
                    "Birthday & Anniversary" to "gift",
                    "Food & Catering" to "utensils",
                    "Decoration & Venue" to "sparkles",
                    "Gifts & Invitations" to "gift"
                )
            ),
            MainSeed(
                name = "Family & Education",
                kind = "expense",
                color = "#b45309",
                icon = "graduation-cap",
                subs = listOf(
                    "School & Tuition Fees" to "school",
                    "Books & Courses" to "book-open",
                    "Stationery" to "notebook-pen",
                    "Family & Kids" to "users"
                )
            ),
            MainSeed(
                name = "EMI, Tax & Others",
                kind = "expense",
                color = "#334155",
                icon = "coins",
                subs = listOf(
                    "Loan EMI" to "landmark",
                    "Insurance Premium" to "award",
                    "Bank Charges & Tax" to "receipt",
                    "Miscellaneous" to "tag"
                )
            ),
            // 3 Income Main Categories
            MainSeed(
                name = "Salary & Work",
                kind = "income",
                color = "#0b6b54",
                icon = "briefcase",
                subs = listOf(
                    "Monthly Salary" to "badge-dollar-sign",
                    "Overtime & Tips" to "coins",
                    "Bonus & Incentives" to "award"
                )
            ),
            MainSeed(
                name = "Business & Freelance",
                kind = "income",
                color = "#12866a",
                icon = "laptop",
                subs = listOf(
                    "Sales & Revenue" to "store",
                    "Client Projects" to "code",
                    "Commission & Agency" to "briefcase"
                )
            ),
            MainSeed(
                name = "Other Income",
                kind = "income",
                color = "#2f9e7d",
                icon = "coins",
                subs = listOf(
                    "Interest & Dividends" to "coins",
                    "Cashback & Refunds" to "wallet",
                    "Gifts Received" to "gift"
                )
            )
        )

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE group_participants ADD COLUMN initialPaid REAL NOT NULL DEFAULT 0.0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE debts ADD COLUMN status TEXT NOT NULL DEFAULT 'open'")
                db.execSQL("ALTER TABLE goals ADD COLUMN status TEXT NOT NULL DEFAULT 'active'")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE debts ADD COLUMN accountId INTEGER")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE goals ADD COLUMN accountId INTEGER")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recurring_payments ADD COLUMN startDate TEXT")
                db.execSQL("ALTER TABLE recurring_payments ADD COLUMN status TEXT NOT NULL DEFAULT 'active'")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE group_expenses ADD COLUMN splitMode TEXT NOT NULL DEFAULT 'legacy'")
                db.execSQL("ALTER TABLE group_expenses ADD COLUMN splitSharesJson TEXT")
                db.execSQL("ALTER TABLE debts ADD COLUMN affectAccountBalance INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `family_members` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `workspaceId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `relationship` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `beneficiaryMemberId` INTEGER")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `group_expenses` ADD COLUMN `affectAccountBalance` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `settlements` ADD COLUMN `toParticipantId` INTEGER")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Credit Card metadata on accounts
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `creditLimit` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `statementDate` INTEGER")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `dueDate` INTEGER")
                // Processing fee & loan interest linkage on transactions
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `feeAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `feeBearer` TEXT")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `feeKind` TEXT")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `linkedDebtId` INTEGER")
                // Interest-bearing & mediator loan metadata on debts
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `hasInterest` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `lenderType` TEXT")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `interestRate` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `ratePeriod` TEXT NOT NULL DEFAULT 'yearly'")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `interestMethod` TEXT NOT NULL DEFAULT 'reducing'")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `durationMonths` INTEGER")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `isMediatorLoan` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `linkedDebtId` INTEGER")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `borrowerName` TEXT")
                // Principal / Interest / Late Fee split on debt_payments
                db.execSQL("ALTER TABLE `debt_payments` ADD COLUMN `principalPaid` REAL")
                db.execSQL("ALTER TABLE `debt_payments` ADD COLUMN `interestPaid` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `debt_payments` ADD COLUMN `lateFeePaid` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `debt_payments` ADD COLUMN `paidOnBehalfOfBorrower` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `recurring_payments` ADD COLUMN `direction` TEXT NOT NULL DEFAULT 'expense'")
                db.execSQL("ALTER TABLE `recurring_payments` ADD COLUMN `hasInterest` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `recurring_payments` ADD COLUMN `interestMethod` TEXT NOT NULL DEFAULT 'simple'")
                db.execSQL("ALTER TABLE `recurring_payments` ADD COLUMN `interestRateBps` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `recurring_payments` ADD COLUMN `ratePeriod` TEXT NOT NULL DEFAULT 'yearly'")
                db.execSQL("ALTER TABLE `recurring_payments` ADD COLUMN `autoPost` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `recurring_payments` ADD COLUMN `lastPostedPeriodKey` TEXT")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `linkedNoteId` INTEGER")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clients` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT,
                        `notes` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `client_projects` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `clientId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `contractValuePaise` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `hasPartners` INTEGER NOT NULL,
                        `notes` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `project_payments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `projectId` INTEGER NOT NULL,
                        `accountId` INTEGER NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `paymentType` TEXT NOT NULL,
                        `dateMillis` INTEGER NOT NULL,
                        `note` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `project_expenses` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `projectId` INTEGER NOT NULL,
                        `accountId` INTEGER,
                        `paidByPartnerId` INTEGER,
                        `amountPaise` INTEGER NOT NULL,
                        `expenseKind` TEXT NOT NULL,
                        `dateMillis` INTEGER NOT NULL,
                        `note` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `project_partners` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `projectId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT,
                        `shareBps` INTEGER NOT NULL,
                        `isSelf` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `expense_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `iconKey` TEXT NOT NULL,
                        `defaultAccountId` INTEGER,
                        `note` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `expense_template_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `templateId` INTEGER NOT NULL,
                        `categoryId` INTEGER,
                        `label` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `personId` INTEGER,
                        `beneficiaryMemberId` INTEGER,
                        `note` TEXT,
                        `sortOrder` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `budget_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `iconKey` TEXT NOT NULL,
                        `period` TEXT NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `note` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `budget_template_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `templateId` INTEGER NOT NULL,
                        `categoryId` INTEGER NOT NULL,
                        `defaultAmountPaise` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `investments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `assetType` TEXT NOT NULL,
                        `linkedAccountId` INTEGER,
                        `recurringPaymentId` INTEGER,
                        `unitsMilli` INTEGER NOT NULL,
                        `investedPaise` INTEGER NOT NULL,
                        `currentValuePaise` INTEGER NOT NULL,
                        `lastValuationDate` TEXT,
                        `status` TEXT NOT NULL,
                        `note` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `investment_valuations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `investmentId` INTEGER NOT NULL,
                        `date` TEXT NOT NULL,
                        `valuePaise` INTEGER NOT NULL,
                        `investedPaise` INTEGER NOT NULL,
                        `note` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `recurring_payments` ADD COLUMN `toAccountId` INTEGER")
                db.execSQL("ALTER TABLE `budgets` ADD COLUMN `iconKey` TEXT")
                db.execSQL("ALTER TABLE `budgets` ADD COLUMN `templateId` INTEGER")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `budgetPlanKey` TEXT DEFAULT NULL")
            }
        }

        val DEFAULT_FAMILY_MEMBER_SEEDS: List<Pair<String, String>> = listOf(
            "Myself" to "Myself",
            "Father" to "Father",
            "Mother" to "Mother",
            "Wife" to "Wife",
            "Son" to "Son",
            "Daughter" to "Daughter"
        )

        fun getInstance(context: Context): PocketDatabase {
            val activeDbName = ProfileManager.getInstance(context).getActiveProfile().dbName
            return getDatabase(context, activeDbName)
        }

        fun getDatabase(
            context: Context,
            dbName: String = ProfileMetadata.DEFAULT_DB_NAME
        ): PocketDatabase {
            val cleanDbName = dbName.trim().ifBlank { ProfileMetadata.DEFAULT_DB_NAME }
            synchronized(this) {
                val existing = INSTANCES[cleanDbName]
                if (existing != null) {
                    return existing
                }
                val appCtx = context.applicationContext
                val isBrandNewProfileDb =
                    cleanDbName != ProfileMetadata.DEFAULT_DB_NAME &&
                        !appCtx.getDatabasePath(cleanDbName).exists()

                val instance = Room.databaseBuilder(
                    appCtx,
                    PocketDatabase::class.java,
                    cleanDbName
                )
                    .addMigrations(
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15
                    )
                    .fallbackToDestructiveMigration()
                    .build()

                INSTANCES[cleanDbName] = instance
                if (initializedDbs.add(cleanDbName)) {
                    CoroutineScope(Dispatchers.IO).launch {
                        initializeAndCleanupCategories(
                            context = appCtx,
                            db = instance,
                            dbName = cleanDbName,
                            isNewProfileDb = isBrandNewProfileDb
                        )
                    }
                }
                return instance
            }
        }

        fun closeAndRemoveDatabase(dbName: String) {
            val cleanDbName = dbName.trim()
            synchronized(this) {
                initializedDbs.remove(cleanDbName)
                val existing = INSTANCES.remove(cleanDbName)
                try {
                    existing?.close()
                } catch (_: Exception) {
                }
            }
        }

        private suspend fun initializeAndCleanupCategories(
            context: Context,
            db: PocketDatabase,
            dbName: String,
            isNewProfileDb: Boolean
        ) {
            val prefs = context.getSharedPreferences(SEED_PREFS_NAME, Context.MODE_PRIVATE)
            val seededKey = "is_default_seeded_$dbName"
            val cleanV2Key = "clean_categories_v2_$dbName"
            val familySeededKey = "family_members_seeded_$dbName"

            seedMutex.withLock {
                db.withTransaction {
                    val dao = db.pocketDao()
                    val catCount = dao.getCategoryCount()
                    val isAlreadySeeded = prefs.getBoolean(seededKey, false)

                    if (catCount == 0 && !isAlreadySeeded) {
                        seedInitialDataInternal(dao, isNewProfileDb)
                        prefs.edit()
                            .putBoolean(seededKey, true)
                            .putBoolean(cleanV2Key, true)
                            .apply()
                    } else {
                        // Always deduplicate any duplicate main or sub-categories while preserving all transaction references
                        deduplicateCategoriesInternal(dao)

                        // One-time upgrade from legacy category set to the clean 11-category list
                        if (!prefs.getBoolean(cleanV2Key, false)) {
                            upgradeLegacyCategoriesToCleanSetInternal(dao)
                            deduplicateCategoriesInternal(dao)
                            prefs.edit()
                                .putBoolean(seededKey, true)
                                .putBoolean(cleanV2Key, true)
                                .apply()
                        } else if (!isAlreadySeeded) {
                            prefs.edit().putBoolean(seededKey, true).apply()
                        }
                    }

                    // Seed default family members ONLY for Personal/Family workspaces.
                    // For Business/Work workspaces, skip family seeding and clean out any untouched default family seeds with zero linked transactions.
                    val matchingProfile = ProfileManager.getInstance(context)
                        .getProfiles()
                        .find { it.dbName == dbName }
                    val isBusinessWorkspace = matchingProfile?.isBusinessOrWorkWorkspace() == true

                    if (isBusinessWorkspace) {
                        cleanupUntouchedFamilySeedsIfBusinessInternal(dao)
                        prefs.edit().putBoolean(familySeededKey, true).apply()
                    } else if (!prefs.getBoolean(familySeededKey, false)) {
                        seedDefaultFamilyMembersIfEmpty(dao, workspaceId = dbName)
                        prefs.edit().putBoolean(familySeededKey, true).apply()
                    }
                }
            }
        }

        suspend fun cleanupUntouchedFamilySeedsForBusiness(
            context: Context,
            profile: ProfileMetadata
        ) {
            if (!profile.isBusinessOrWorkWorkspace()) return
            val db = getDatabase(context, profile.dbName)
            val prefs = context.getSharedPreferences(SEED_PREFS_NAME, Context.MODE_PRIVATE)
            val familySeededKey = "family_members_seeded_${profile.dbName}"
            seedMutex.withLock {
                db.withTransaction {
                    cleanupUntouchedFamilySeedsIfBusinessInternal(db.pocketDao())
                    prefs.edit().putBoolean(familySeededKey, true).apply()
                }
            }
        }

        private suspend fun cleanupUntouchedFamilySeedsIfBusinessInternal(dao: PocketDao) {
            val current = dao.getFamilyMembersList()
            if (current.isEmpty()) return
            if (dao.countTransactionsWithBeneficiary() > 0) return
            val defaultPairs = DEFAULT_FAMILY_MEMBER_SEEDS.toSet()
            val allUntouchedDefaults = current.size <= defaultPairs.size &&
                current.all { m ->
                    m.isActive && (m.name.trim() to m.relationship.trim()) in defaultPairs
                }
            if (allUntouchedDefaults) {
                dao.clearFamilyMembers()
            }
        }

        suspend fun seedDefaultFamilyMembersIfEmpty(
            dao: PocketDao,
            workspaceId: String = "default"
        ) {
            if (dao.getFamilyMembersCount() > 0) return
            val now = System.currentTimeMillis()
            val seeds = DEFAULT_FAMILY_MEMBER_SEEDS.mapIndexed { idx, (name, relationship) ->
                FamilyMemberEntity(
                    workspaceId = workspaceId,
                    name = name,
                    relationship = relationship,
                    isActive = true,
                    createdAt = now + idx
                )
            }
            dao.insertFamilyMembers(seeds)
        }

        suspend fun seedInitialDataIfEmpty(
            dao: PocketDao,
            isNewProfileDb: Boolean = false,
            forceReseed: Boolean = false
        ) {
            seedMutex.withLock {
                if (!forceReseed && dao.getCategoryCount() > 0) {
                    deduplicateCategoriesInternal(dao)
                    return@withLock
                }
                seedInitialDataInternal(dao, isNewProfileDb)
            }
        }

        private suspend fun seedInitialDataInternal(dao: PocketDao, isNewProfileDb: Boolean) {
            if (dao.getCategoryCount() == 0) {
                var order = 1
                for (seed in DEFAULT_CATEGORY_SEEDS) {
                    val parentId = dao.insertCategory(
                        CategoryEntity(
                            name = seed.name,
                            kind = seed.kind,
                            parentId = null,
                            color = seed.color,
                            icon = seed.icon,
                            sortOrder = order++
                        )
                    ).toInt()
                    for ((subName, subIcon) in seed.subs) {
                        dao.insertCategory(
                            CategoryEntity(
                                name = subName,
                                kind = seed.kind,
                                parentId = parentId,
                                color = seed.color,
                                icon = subIcon,
                                sortOrder = order++
                            )
                        )
                    }
                }
            }

            if (dao.getAccountsList().isEmpty()) {
                dao.insertAccount(
                    AccountEntity(
                        name = "Cash in Hand",
                        type = "cash",
                        institution = "Personal Wallet",
                        openingBalance = if (isNewProfileDb) 0.0 else 5000.0,
                        color = "#0b6b54",
                        icon = "wallet"
                    )
                )
                dao.insertAccount(
                    AccountEntity(
                        name = "Primary Bank",
                        type = "bank",
                        institution = "Savings Account",
                        openingBalance = if (isNewProfileDb) 0.0 else 42000.0,
                        color = "#0e7490",
                        icon = "landmark"
                    )
                )
                dao.insertAccount(
                    AccountEntity(
                        name = "UPI / Mobile Wallet",
                        type = "mobile",
                        institution = "PhonePe / GPay",
                        openingBalance = if (isNewProfileDb) 0.0 else 8500.0,
                        color = "#7c3aed",
                        icon = "smartphone"
                    )
                )
            }

            if (!isNewProfileDb && dao.getChecklistsList().isEmpty()) {
                val bazarId = dao.insertChecklist(
                    ChecklistEntity(
                        title = "Weekly Bazar & Groceries",
                        category = "Shopping / Bazar",
                        color = "#0b6b54",
                        icon = "shopping-basket",
                        trackCost = true
                    )
                ).toInt()
                dao.insertChecklistItems(
                    listOf(
                        ChecklistItemEntity(checklistId = bazarId, title = "Miniket Rice", quantity = "5 kg", estimatedCost = 340.0, isChecked = true, sortOrder = 1),
                        ChecklistItemEntity(checklistId = bazarId, title = "Mustard Oil", quantity = "1 L", estimatedCost = 180.0, isChecked = false, sortOrder = 2),
                        ChecklistItemEntity(checklistId = bazarId, title = "Fresh Vegetables & Fish", quantity = "Assorted", estimatedCost = 450.0, isChecked = false, sortOrder = 3)
                    )
                )

                val studyId = dao.insertChecklist(
                    ChecklistEntity(
                        title = "Today's Study & Reading Plan",
                        category = "Study Plan",
                        color = "#7c3aed",
                        icon = "graduation-cap",
                        trackCost = false
                    )
                ).toInt()
                dao.insertChecklistItems(
                    listOf(
                        ChecklistItemEntity(checklistId = studyId, title = "Revise Chapter 4 Notes", quantity = "45 min", estimatedCost = 0.0, isChecked = true, sortOrder = 1),
                        ChecklistItemEntity(checklistId = studyId, title = "Solve 20 Practice Questions", quantity = "1 hr", estimatedCost = 0.0, isChecked = false, sortOrder = 2)
                    )
                )
            }
        }

        suspend fun deduplicateCategories(dao: PocketDao) {
            seedMutex.withLock {
                deduplicateCategoriesInternal(dao)
            }
        }

        private suspend fun deduplicateCategoriesInternal(dao: PocketDao) {
            // 1. Merge duplicate Main Categories (parentId == null) with the same (name, kind)
            val allInitial = dao.getCategoriesList().sortedBy { it.id }
            val mains = allInitial.filter { it.parentId == null }
            val mainGroups = mains.groupBy {
                it.name.trim().lowercase() to it.kind.trim().lowercase()
            }

            for ((_, group) in mainGroups) {
                if (group.size > 1) {
                    val primary = group.first()
                    for (dup in group.drop(1)) {
                        dao.repointChildCategories(oldParentId = dup.id, newParentId = primary.id)
                        repointAllCategoryReferences(dao, oldCatId = dup.id, newCatId = primary.id)
                        dao.deleteCategoryById(dup.id)
                    }
                }
            }

            // 2. Merge duplicate Sub-Categories (parentId != null) under each Main Category
            val afterMains = dao.getCategoriesList().sortedBy { it.id }
            val subs = afterMains.filter { it.parentId != null }
            val subGroups = subs.groupBy {
                Triple(it.parentId, it.name.trim().lowercase(), it.kind.trim().lowercase())
            }

            for ((_, group) in subGroups) {
                if (group.size > 1) {
                    val primarySub = group.first()
                    for (dupSub in group.drop(1)) {
                        repointAllCategoryReferences(dao, oldCatId = dupSub.id, newCatId = primarySub.id)
                        dao.deleteCategoryById(dupSub.id)
                    }
                }
            }
        }

        private suspend fun upgradeLegacyCategoriesToCleanSetInternal(dao: PocketDao) {
            val legacyMainRenames = mapOf(
                "shopping & lifestyle" to "Shopping & Personal",
                "health & fitness" to "Health & Medical",
                "education & tuition" to "Family & Education",
                "freelance & business" to "Business & Freelance"
            )
            val legacySubRenames = mapOf(
                "restaurants" to "Restaurants & Dining",
                "drinks & cafe" to "Tea, Coffee & Snacks",
                "snacks" to "Tea, Coffee & Snacks",
                "rent & maintenance" to "House Rent",
                "electricity & gas" to "Electricity & Water",
                "internet & mobile" to "Mobile & Internet",
                "household supplies" to "Household Items",
                "public transit" to "Bus, Train & Auto",
                "cab & auto" to "Cab & Taxi",
                "vehicle service" to "Vehicle Service & Insurance",
                "hotel & trips" to "Trips & Hotel",
                "clothing" to "Clothing & Footwear",
                "electronics" to "Electronics & Gadgets",
                "medicine & pharmacy" to "Medicines & Pharmacy",
                "doctor & lab" to "Doctor & Hospital",
                "gifts" to "Gifts & Invitations",
                "tuition fees" to "School & Tuition Fees",
                "store & sales" to "Sales & Revenue",
                "dividends & returns" to "Interest & Dividends"
            )
            val retiredUnusedLegacySubs = setOf(
                "home & decor",
                "entertainment",
                "event shopping"
            )

            // Step 1: Rename legacy main and sub categories in place so existing IDs and transaction links remain intact
            val currentList = dao.getCategoriesList()
            for (cat in currentList) {
                if (cat.parentId == null) {
                    val mappedName = legacyMainRenames[cat.name.trim().lowercase()]
                    if (mappedName != null) {
                        dao.updateCategory(cat.copy(name = mappedName))
                    }
                } else {
                    val key = cat.name.trim().lowercase()
                    val mappedSub = legacySubRenames[key]
                    if (mappedSub != null) {
                        dao.updateCategory(cat.copy(name = mappedSub))
                    } else if (key in retiredUnusedLegacySubs && !isCategoryReferenced(dao, cat.id)) {
                        dao.deleteCategoryById(cat.id)
                    }
                }
            }

            // Step 2: Deduplicate any categories that collided after renaming
            deduplicateCategoriesInternal(dao)

            // Step 3: If "Interest & Dividends" was under "Business & Freelance", move it to "Other Income" once "Other Income" exists
            var order = 1
            for (seed in DEFAULT_CATEGORY_SEEDS) {
                val refreshed = dao.getCategoriesList()
                val existingMain = refreshed.firstOrNull {
                    it.parentId == null &&
                        it.name.trim().equals(seed.name, ignoreCase = true) &&
                        it.kind.trim().equals(seed.kind, ignoreCase = true)
                }
                val mainId = if (existingMain != null) {
                    dao.updateCategory(
                        existingMain.copy(
                            name = seed.name,
                            color = seed.color,
                            icon = seed.icon,
                            sortOrder = order++
                        )
                    )
                    existingMain.id
                } else {
                    dao.insertCategory(
                        CategoryEntity(
                            name = seed.name,
                            kind = seed.kind,
                            parentId = null,
                            color = seed.color,
                            icon = seed.icon,
                            sortOrder = order++
                        )
                    ).toInt()
                }

                // If this is "Other Income" and an old "Interest & Dividends" sub-category exists under another income category, re-parent it
                if (seed.name == "Other Income") {
                    val strayInterest = dao.getCategoriesList().firstOrNull {
                        it.parentId != null &&
                            it.parentId != mainId &&
                            it.kind == "income" &&
                            it.name.trim().equals("Interest & Dividends", ignoreCase = true)
                    }
                    if (strayInterest != null) {
                        dao.updateCategory(strayInterest.copy(parentId = mainId, color = seed.color))
                    }
                }

                val existingSubs = dao.getCategoriesList().filter { it.parentId == mainId }
                for ((subName, subIcon) in seed.subs) {
                    val matchSub = existingSubs.firstOrNull {
                        it.name.trim().equals(subName, ignoreCase = true)
                    }
                    if (matchSub != null) {
                        dao.updateCategory(
                            matchSub.copy(
                                name = subName,
                                color = seed.color,
                                icon = subIcon,
                                sortOrder = order++
                            )
                        )
                    } else {
                        dao.insertCategory(
                            CategoryEntity(
                                name = subName,
                                kind = seed.kind,
                                parentId = mainId,
                                color = seed.color,
                                icon = subIcon,
                                sortOrder = order++
                            )
                        )
                    }
                }
            }
        }

        private suspend fun repointAllCategoryReferences(dao: PocketDao, oldCatId: Int, newCatId: Int) {
            dao.repointTransactionCategory(oldCatId, newCatId)
            dao.repointRecurringCategory(oldCatId, newCatId)
            dao.repointBudgetCategory(oldCatId, newCatId)
            dao.repointBudgetItemSubCategory(oldCatId, newCatId)
            dao.repointGroupExpenseCategory(oldCatId, newCatId)
            dao.repointGoalTransactionCategory(oldCatId, newCatId)
        }

        suspend fun clearAllCategoryReferences(dao: PocketDao, catId: Int) {
            dao.clearTransactionCategoryRefs(catId)
            dao.clearRecurringCategoryRefs(catId)
            dao.clearBudgetCategoryRefs(catId)
            dao.clearBudgetItemSubCategoryRefs(catId)
            dao.clearGroupExpenseCategoryRefs(catId)
            dao.clearGoalTransactionCategoryRefs(catId)
        }

        private suspend fun isCategoryReferenced(dao: PocketDao, catId: Int): Boolean {
            return dao.countTransactionsForCategory(catId) > 0 ||
                dao.countRecurringForCategory(catId) > 0 ||
                dao.countBudgetsForCategory(catId) > 0 ||
                dao.countBudgetItemsForSubCategory(catId) > 0 ||
                dao.countGroupExpensesForCategory(catId) > 0 ||
                dao.countGoalTransactionsForCategory(catId) > 0
        }
    }
}
