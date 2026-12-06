package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        PersonEntity::class,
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
        AppSettingEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class PocketDatabase : RoomDatabase() {
    abstract fun pocketDao(): PocketDao

    companion object {
        private val INSTANCES = mutableMapOf<String, PocketDatabase>()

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
                if (existing != null && existing.isOpen) {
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
                        MIGRATION_6_7
                    )
                    .fallbackToDestructiveMigration()
                    .build()

                INSTANCES[cleanDbName] = instance
                CoroutineScope(Dispatchers.IO).launch {
                    seedInitialDataIfEmpty(
                        dao = instance.pocketDao(),
                        isNewProfileDb = isBrandNewProfileDb
                    )
                }
                return instance
            }
        }

        fun closeAndRemoveDatabase(dbName: String) {
            val cleanDbName = dbName.trim()
            synchronized(this) {
                val existing = INSTANCES.remove(cleanDbName)
                try {
                    existing?.close()
                } catch (_: Exception) {
                }
            }
        }

        suspend fun seedInitialDataIfEmpty(dao: PocketDao, isNewProfileDb: Boolean = false) {
            val existingCategories = dao.getCategoriesList()
            if (existingCategories.isNotEmpty()) return

            data class MainSeed(
                val name: String,
                val kind: String,
                val color: String,
                val icon: String,
                val subs: List<Pair<String, String>>
            )

            val seeds = listOf(
                MainSeed(
                    name = "Food & Dining",
                    kind = "expense",
                    color = "#0b6b54",
                    icon = "utensils",
                    subs = listOf(
                        "Groceries" to "shopping-basket",
                        "Restaurants" to "utensils",
                        "Drinks & Cafe" to "cup-soda",
                        "Snacks" to "sandwich"
                    )
                ),
                MainSeed(
                    name = "Housing & Bills",
                    kind = "expense",
                    color = "#0e7490",
                    icon = "house",
                    subs = listOf(
                        "Rent & Maintenance" to "home",
                        "Electricity & Gas" to "zap",
                        "Internet & Mobile" to "wifi",
                        "Household Supplies" to "shopping-cart"
                    )
                ),
                MainSeed(
                    name = "Travel & Vehicle",
                    kind = "expense",
                    color = "#1d4ed8",
                    icon = "car",
                    subs = listOf(
                        "Fuel" to "fuel",
                        "Public Transit" to "bus",
                        "Cab & Auto" to "car",
                        "Vehicle Service" to "bike",
                        "Hotel & Trips" to "bed"
                    )
                ),
                MainSeed(
                    name = "Shopping & Lifestyle",
                    kind = "expense",
                    color = "#7c3aed",
                    icon = "shopping-bag",
                    subs = listOf(
                        "Clothing" to "shirt",
                        "Electronics" to "laptop",
                        "Home & Decor" to "sofa",
                        "Entertainment" to "music"
                    )
                ),
                MainSeed(
                    name = "Events & Celebrations",
                    kind = "expense",
                    color = "#e8a33d",
                    icon = "party-popper",
                    subs = listOf(
                        "Food & Catering" to "utensils",
                        "Gifts" to "gift",
                        "Decoration & Venue" to "sparkles",
                        "Event Shopping" to "shopping-bag"
                    )
                ),
                MainSeed(
                    name = "Education & Tuition",
                    kind = "expense",
                    color = "#b45309",
                    icon = "graduation-cap",
                    subs = listOf(
                        "Tuition Fees" to "school",
                        "Books & Courses" to "book-open",
                        "Stationery" to "notebook-pen"
                    )
                ),
                MainSeed(
                    name = "Health & Fitness",
                    kind = "expense",
                    color = "#e2574c",
                    icon = "heart-pulse",
                    subs = listOf(
                        "Medicine & Pharmacy" to "pill",
                        "Doctor & Lab" to "stethoscope",
                        "Fitness & Sports" to "flame"
                    )
                ),
                MainSeed(
                    name = "Salary & Work",
                    kind = "income",
                    color = "#0b6b54",
                    icon = "briefcase",
                    subs = listOf(
                        "Monthly Salary" to "badge-dollar-sign",
                        "Bonus & Incentives" to "award"
                    )
                ),
                MainSeed(
                    name = "Freelance & Business",
                    kind = "income",
                    color = "#12866a",
                    icon = "laptop",
                    subs = listOf(
                        "Client Projects" to "code",
                        "Store & Sales" to "store",
                        "Dividends & Returns" to "coins"
                    )
                )
            )

            var order = 1
            for (seed in seeds) {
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
    }
}
