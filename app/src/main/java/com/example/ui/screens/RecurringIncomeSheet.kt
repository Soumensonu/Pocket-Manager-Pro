package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.CustomDropdownKeys
import com.example.domain.FormatUtils
import com.example.domain.InterestDepositEngine
import com.example.domain.RecurringPaymentDetail
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.ToastKind
import com.example.viewmodel.postRecurringIncomeOrInterest
import com.example.viewmodel.saveRecurringIncomeOrDeposit
import com.example.viewmodel.toggleRecurringAutoPost

private val EmeraldBg = Color(0xFF0B1A16)
private val EmeraldCard = Color(0xFF102620)
private val EmeraldBorder = Color(0xFF21463B)
private val MintAccent = Color(0xFF52E0A1)
private val MintSoft = Color(0xFFA7EED0)
private val AmberAccent = Color(0xFFF3B755)
private val CoralAccent = Color(0xFFFF7A6E)

/**
 * Dark-emerald & mint sheet for creating or editing both:
 * - Expense / Bill schedules
 * - Recurring Income & Interest-Bearing Deposits (Simple vs Compound, Per Month / Per Year, Auto-Post ON/OFF)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringIncomeFormSheet(
    open: Boolean,
    editing: RecurringPaymentDetail?,
    initialDirection: String = "income",
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onDismiss: () -> Unit
) {
    if (!open) return

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> target != SheetValue.Hidden }
    )
    val formKey = editing?.id ?: -1

    val initialDirectionVal = editing?.direction ?: initialDirection
    val initialKindVal = editing?.kind ?: if (initialDirectionVal == "income") "deposit" else "subscription"
    val initialAmountVal = remember(formKey) {
        editing?.amount?.let { amt ->
            val paise = InterestDepositEngine.toMinorUnits(amt)
            if (paise % 100L == 0L) (paise / 100L).toString()
            else String.format(java.util.Locale.US, "%.2f", paise / 100.0)
        } ?: ""
    }
    val initialHasInterestVal = editing?.hasInterest ?: (initialDirectionVal == "income")
    val initialInterestRateVal = remember(formKey) {
        editing?.interestRateBps?.takeIf { it > 0 }?.let { InterestDepositEngine.bpsToDisplay(it) } ?: ""
    }
    val initialRatePeriodVal = editing?.ratePeriod ?: "yearly"
    val initialInterestMethodVal = editing?.interestMethod ?: "simple"
    val initialAutoPostVal = editing?.autoPost ?: false
    val initialFrequencyVal = editing?.frequency ?: "monthly"
    val initialIntervalCountVal = (editing?.intervalCount ?: 1).toString()
    val initialNextDueDateVal = remember(formKey) { editing?.nextDueDate ?: FormatUtils.todayStr() }
    val initialDueTimeVal = editing?.dueTime ?: "09:00"
    val initialAccountIdVal = remember(formKey) {
        editing?.accountId ?: state.accounts.firstOrNull()?.id
    }
    val initialToAccountIdVal = editing?.entity?.toAccountId
    val initialTotalInstallmentsVal = editing?.totalInstallments?.toString() ?: ""
    val initialNoteVal = editing?.note ?: ""

    // Resolve editing?.categoryId into (parentId, subCategoryId), detecting deleted categories gracefully
    val savedCategoryResolution = remember(formKey, editing?.categoryId, state.allCategoriesFlat) {
        val rawId = editing?.categoryId
        if (rawId == null) {
            Triple<Int?, Int?, Boolean>(null, null, false)
        } else {
            val found = state.allCategoriesFlat.find { it.id == rawId }
            if (found == null) {
                Triple(null, null, true)
            } else if (found.parentId != null) {
                val parentExists = state.allCategoriesFlat.any { it.id == found.parentId }
                if (parentExists) Triple(found.parentId, found.id, false)
                else Triple(found.id, null, false)
            } else {
                Triple(found.id, null, false)
            }
        }
    }
    val initialMainCategoryId = savedCategoryResolution.first
    val initialSubCategoryId = savedCategoryResolution.second
    val hadDeletedCategory = savedCategoryResolution.third

    var direction by remember(formKey) { mutableStateOf(initialDirectionVal) }
    var name by remember(formKey) { mutableStateOf(editing?.name ?: "") }
    var kind by remember(formKey) { mutableStateOf(initialKindVal) }
    var amount by remember(formKey) { mutableStateOf(initialAmountVal) }
    var hasInterest by remember(formKey) { mutableStateOf(initialHasInterestVal) }
    var interestRateStr by remember(formKey) { mutableStateOf(initialInterestRateVal) }
    var ratePeriod by remember(formKey) { mutableStateOf(initialRatePeriodVal) }
    var interestMethod by remember(formKey) { mutableStateOf(initialInterestMethodVal) }
    var autoPost by remember(formKey) { mutableStateOf(initialAutoPostVal) }

    var frequency by remember(formKey) { mutableStateOf(initialFrequencyVal) }
    var intervalCount by remember(formKey) { mutableStateOf(initialIntervalCountVal) }
    var nextDueDate by remember(formKey) { mutableStateOf(initialNextDueDateVal) }
    var dueTime by remember(formKey) { mutableStateOf(initialDueTimeVal) }
    var accountId by remember(formKey) { mutableStateOf(initialAccountIdVal) }
    var toAccountId by remember(formKey) { mutableStateOf(initialToAccountIdVal) }
    var selectedMainCatId by remember(formKey) { mutableStateOf(initialMainCategoryId) }
    var selectedSubCatId by remember(formKey) { mutableStateOf(initialSubCategoryId) }
    var totalInstallments by remember(formKey) { mutableStateOf(initialTotalInstallmentsVal) }
    var note by remember(formKey) { mutableStateOf(initialNoteVal) }
    var showDiscardDialog by remember(formKey) { mutableStateOf(false) }

    val isIncome = direction == "income"
    val targetCatKind = if (isIncome) "income" else "expense"
    val mainCategories = remember(state.categories, targetCatKind) {
        state.categories.filter { it.kind == targetCatKind }
    }
    val selectedMainNode = remember(mainCategories, selectedMainCatId) {
        selectedMainCatId?.let { id -> mainCategories.find { it.id == id } }
    }
    val subCategories = selectedMainNode?.children ?: emptyList()

    // Ensure selected category IDs stay valid if categories are edited/deleted while sheet is open
    LaunchedEffect(mainCategories, selectedMainCatId) {
        if (selectedMainCatId != null && mainCategories.none { it.id == selectedMainCatId }) {
            selectedMainCatId = null
            selectedSubCatId = null
        }
    }
    LaunchedEffect(subCategories, selectedSubCatId) {
        if (selectedSubCatId != null && subCategories.none { it.id == selectedSubCatId }) {
            selectedSubCatId = null
        }
    }

    val effectiveCategoryId = selectedSubCatId ?: selectedMainCatId
    val isDirty = remember(
        direction, name, kind, amount, hasInterest, interestRateStr, ratePeriod, interestMethod,
        autoPost, frequency, intervalCount, nextDueDate, dueTime, accountId, toAccountId,
        effectiveCategoryId, totalInstallments, note
    ) {
        direction != initialDirectionVal ||
            name != (editing?.name ?: "") ||
            kind != initialKindVal ||
            amount != initialAmountVal ||
            hasInterest != initialHasInterestVal ||
            interestRateStr != initialInterestRateVal ||
            ratePeriod != initialRatePeriodVal ||
            interestMethod != initialInterestMethodVal ||
            autoPost != initialAutoPostVal ||
            frequency != initialFrequencyVal ||
            intervalCount != initialIntervalCountVal ||
            nextDueDate != initialNextDueDateVal ||
            dueTime != initialDueTimeVal ||
            accountId != initialAccountIdVal ||
            toAccountId != initialToAccountIdVal ||
            effectiveCategoryId != (initialSubCategoryId ?: initialMainCategoryId) ||
            totalInstallments != initialTotalInstallmentsVal ||
            note != initialNoteVal
    }

    val attemptDismiss: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        if (isDirty) showDiscardDialog = true else onDismiss()
    }

    BackHandler(enabled = !showDiscardDialog) {
        attemptDismiss()
    }

    val principalPaise = remember(amount) {
        InterestDepositEngine.toMinorUnits(amount.toDoubleOrNull() ?: 0.0)
    }
    val rateBps = remember(interestRateStr) {
        InterestDepositEngine.percentToBps(interestRateStr)
    }
    val projection = remember(principalPaise, rateBps, ratePeriod, interestMethod) {
        InterestDepositEngine.projectSummary(
            principalPaise = principalPaise,
            interestRateBps = rateBps,
            ratePeriod = ratePeriod,
            interestMethod = interestMethod,
            months = 12
        )
    }

    ModalBottomSheet(
        onDismissRequest = attemptDismiss,
        sheetState = sheetState,
        containerColor = EmeraldBg,
        contentColor = Color.White,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MintAccent.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            editing != null && isIncome -> "Edit Income / Deposit"
                            editing != null -> "Edit Recurring Bill"
                            isIncome -> "Add Income / Interest Deposit"
                            else -> "Add Recurring Bill / EMI"
                        },
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color.White
                    )
                    Text(
                        text = if (isIncome) {
                            if (autoPost) "Auto-posts monthly into Interest Earned"
                            else "Surfaces for manual confirmation each period"
                        } else {
                            "Payments are recorded only when you confirm them"
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = MintSoft.copy(alpha = 0.8f)
                    )
                }
                IconButton(
                    onClick = attemptDismiss,
                    modifier = Modifier.testTag("recurring_sheet_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.sheet_close_cd),
                        tint = MintSoft,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Direction Toggle (Expense / Bill vs Income / Interest Deposit)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(EmeraldCard)
                    .border(1.dp, EmeraldBorder, RoundedCornerShape(14.dp))
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DirectionTogglePill(
                        label = "Expense / Bill",
                        selected = !isIncome,
                        accent = CoralAccent,
                        icon = Icons.Default.ArrowUpward,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recurring_dir_expense_btn"),
                        onClick = {
                            if (direction != "expense") {
                                direction = "expense"
                                hasInterest = false
                                autoPost = false
                                if (kind == "deposit" || kind == "income") kind = "subscription"
                                selectedMainCatId = null
                                selectedSubCatId = null
                            }
                        }
                    )
                    DirectionTogglePill(
                        label = "Income / Deposit",
                        selected = isIncome,
                        accent = MintAccent,
                        icon = Icons.Default.Savings,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recurring_dir_income_btn"),
                        onClick = {
                            if (direction != "income") {
                                direction = "income"
                                if (kind == "subscription" || kind == "bill" || kind == "emi") kind = "deposit"
                                selectedMainCatId = null
                                selectedSubCatId = null
                            }
                        }
                    )
                }
            }

            // Name & Type
            PocketField(label = if (isIncome) "Deposit / income name" else "Payment name") {
                PocketInput(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = if (isIncome) "e.g. HDFC Fixed Deposit, Monthly Salary" else "e.g. Netflix, Car Loan, Insurance",
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PocketField(label = "Type", modifier = Modifier.weight(1f)) {
                    if (isIncome) {
                        PocketSelect(
                            value = kind,
                            onValueChange = { kind = it },
                            options = listOf(
                                SelectOption("deposit", "Interest Deposit"),
                                SelectOption("salary", "Salary"),
                                SelectOption("rent_income", "Rent Income"),
                                SelectOption("dividend", "Dividend / RD"),
                                SelectOption("other", "Other Income")
                            )
                        )
                    } else {
                        val (recurringOptions, customRecurring) = buildStringDropdownOptions(
                            standard = FormatUtils.RECURRING_KIND_LABEL.toList(),
                            customValues = state.settings.customDropdownOptions[CustomDropdownKeys.RECURRING_TYPE].orEmpty(),
                            currentValue = kind,
                            labelResolver = FormatUtils::recurringKindLabel
                        )
                        CustomizableDropdownField(
                            value = kind,
                            onValueChange = { kind = it },
                            options = recurringOptions,
                            customValues = customRecurring,
                            onDeleteCustomOption = { removed ->
                                viewModel.removeCustomDropdownOption(CustomDropdownKeys.RECURRING_TYPE, removed)
                                if (kind.equals(removed, ignoreCase = true)) {
                                    kind = "subscription"
                                }
                            },
                            addActionLabel = "+ Add Custom",
                            addDialogTitle = "Add Recurring Payment Type",
                            addDialogSubtitle = "Saved for all future recurring bills & subscriptions",
                            addInputLabel = "Payment Type Name",
                            addInputPlaceholder = "e.g. Gym Membership, Society Dues",
                            onAddCustom = { label, _ ->
                                viewModel.addCustomDropdownOption(CustomDropdownKeys.RECURRING_TYPE, label)?.let { created ->
                                    kind = created
                                }
                            },
                            testTag = "recurring_type_dropdown"
                        )
                    }
                }
                PocketField(
                    label = if (isIncome && hasInterest) "Principal amount" else "Amount",
                    modifier = Modifier.weight(1f)
                ) {
                    PocketMoneyInput(
                        value = amount,
                        onValueChange = { amount = it },
                        imeAction = ImeAction.Next
                    )
                }
            }

            // Interest-Bearing Deposit Section (Income direction only)
            AnimatedVisibility(visible = isIncome) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(EmeraldCard)
                        .border(1.dp, EmeraldBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Has Interest?",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                            Text(
                                text = "Calculate exact monthly interest in paise",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = MintSoft.copy(alpha = 0.78f)
                            )
                        }
                        Switch(
                            checked = hasInterest,
                            onCheckedChange = { hasInterest = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = EmeraldBg,
                                checkedTrackColor = MintAccent
                            ),
                            modifier = Modifier.testTag("recurring_has_interest_switch")
                        )
                    }

                    AnimatedVisibility(visible = hasInterest) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                PocketField(label = "Interest Rate (%)", modifier = Modifier.weight(0.95f)) {
                                    PocketInput(
                                        value = interestRateStr,
                                        onValueChange = { raw ->
                                            val cleaned = raw.filter { ch -> ch.isDigit() || ch == '.' }
                                            if (cleaned.count { it == '.' } <= 1) {
                                                interestRateStr = cleaned
                                            }
                                        },
                                        placeholder = "e.g. 7.5",
                                        keyboardType = KeyboardType.Decimal,
                                        autoCapitalize = false,
                                        imeAction = ImeAction.Next,
                                        modifier = Modifier.testTag("recurring_interest_rate_input")
                                    )
                                }
                                PocketField(label = "Rate Period", modifier = Modifier.weight(1.05f)) {
                                    PocketSelect(
                                        value = ratePeriod,
                                        onValueChange = { ratePeriod = it },
                                        options = listOf(
                                            SelectOption("monthly", "Per Month"),
                                            SelectOption("yearly", "Per Year")
                                        )
                                    )
                                }
                            }

                            // Simple (Flat) vs Compound Toggle
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Interest Method",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = MintSoft.copy(alpha = 0.85f)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MethodToggleChip(
                                        title = "Simple (Flat)",
                                        subtitle = "Fixed principal",
                                        selected = interestMethod == "simple",
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("recurring_method_simple_btn"),
                                        onClick = { interestMethod = "simple" }
                                    )
                                    MethodToggleChip(
                                        title = "Compound",
                                        subtitle = "Adds to principal",
                                        selected = interestMethod == "compound",
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("recurring_method_compound_btn"),
                                        onClick = { interestMethod = "compound" }
                                    )
                                }
                            }

                            // Exact Minor-Unit Live Preview Box
                            if (principalPaise > 0L && rateBps > 0) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(EmeraldBg)
                                        .border(1.dp, MintAccent.copy(alpha = 0.38f), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "EXACT INTEREST PREVIEW",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.8.sp,
                                        color = MintAccent
                                    )
                                    PreviewMetricRow(
                                        label = "Next monthly interest",
                                        value = "+${InterestDepositEngine.formatPaise(projection.monthlyInterestPaise)}",
                                        valueColor = MintAccent
                                    )
                                    if (interestMethod == "compound") {
                                        PreviewMetricRow(
                                            label = "Principal after posting",
                                            value = InterestDepositEngine.formatPaise(projection.nextPrincipalPaise),
                                            valueColor = Color.White
                                        )
                                    }
                                    PreviewMetricRow(
                                        label = "12-month projected interest",
                                        value = "+${InterestDepositEngine.formatPaise(projection.totalInterest12MonthsPaise)}",
                                        valueColor = MintSoft
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = EmeraldBorder)

                    // Auto-Post ON / OFF switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Post ${if (autoPost) "ON" else "OFF"}",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = if (autoPost) MintAccent else AmberAccent
                            )
                            Text(
                                text = if (autoPost) {
                                    "Posts Income → Interest Earned on due date (once per month)"
                                } else {
                                    "Holds due payout for manual review & 1-tap approval"
                                },
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = MintSoft.copy(alpha = 0.78f)
                            )
                        }
                        Switch(
                            checked = autoPost,
                            onCheckedChange = { autoPost = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = EmeraldBg,
                                checkedTrackColor = MintAccent
                            ),
                            modifier = Modifier.testTag("recurring_auto_post_switch")
                        )
                    }
                }
            }

            // Schedule Details
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PocketField(label = "Frequency", modifier = Modifier.weight(1f)) {
                    PocketSelect(
                        value = frequency,
                        onValueChange = { frequency = it },
                        options = FormatUtils.RECURRING_FREQ_LABEL.map { (k, v) -> SelectOption(k, v) }
                    )
                }
                PocketField(label = "Next due date", modifier = Modifier.weight(1f)) {
                    PocketDateInput(
                        value = nextDueDate,
                        onValueChange = { nextDueDate = it }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PocketField(label = "Reminder time", modifier = Modifier.weight(1f)) {
                    PocketTimePickerInput(
                        value = dueTime,
                        onValueChange = { dueTime = it },
                        testTag = "recurring_due_time_picker"
                    )
                }
                PocketField(
                    label = if (isIncome) "Deposit into account" else "Pay from account",
                    modifier = Modifier.weight(1f)
                ) {
                    PocketSelect(
                        value = accountId,
                        onValueChange = { accountId = it },
                        options = state.accounts.map { SelectOption<Int?>(it.id, it.name) }
                    )
                }
            }
            // Default Category & optional Sub-category (dynamically filtered by direction)
            val noneCategoryLabel = stringResource(R.string.recurring_category_none)
            val mainCatOptions = remember(mainCategories, noneCategoryLabel) {
                listOf(SelectOption<Int?>(null, noneCategoryLabel)) +
                    mainCategories.map { SelectOption<Int?>(it.id, it.name) }
            }
            PocketField(label = stringResource(R.string.recurring_category_label)) {
                PocketSelect(
                    value = selectedMainCatId,
                    onValueChange = { nextId ->
                        selectedMainCatId = nextId
                        selectedSubCatId = null
                    },
                    options = mainCatOptions,
                    modifier = Modifier.testTag("recurring_category_select")
                )
            }
            if (hadDeletedCategory && selectedMainCatId == null) {
                Text(
                    text = stringResource(R.string.recurring_category_deleted_hint),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = AmberAccent
                )
            }
            if (subCategories.isNotEmpty()) {
                val noneSubLabel = stringResource(R.string.recurring_subcategory_none)
                val subCatOptions = remember(subCategories, noneSubLabel) {
                    listOf(SelectOption<Int?>(null, noneSubLabel)) +
                        subCategories.map { SelectOption<Int?>(it.id, it.name) }
                }
                PocketField(label = stringResource(R.string.recurring_subcategory_label)) {
                    PocketSelect(
                        value = selectedSubCatId,
                        onValueChange = { selectedSubCatId = it },
                        options = subCatOptions,
                        modifier = Modifier.testTag("recurring_subcategory_select")
                    )
                }
            }

            if (!isIncome) {
                val noneLabel = stringResource(R.string.recurring_to_account_none)
                val targetOptions = remember(state.accounts, accountId, noneLabel) {
                    listOf(SelectOption<Int?>(null, noneLabel)) +
                        state.accounts.filter { it.id != accountId }.map { SelectOption<Int?>(it.id, it.name) }
                }
                PocketField(label = stringResource(R.string.recurring_to_account_label)) {
                    PocketSelect(
                        value = toAccountId,
                        onValueChange = { toAccountId = it },
                        options = targetOptions,
                        modifier = Modifier.testTag("recurring_to_account_select")
                    )
                }
                PocketField(label = "EMI installments (optional)") {
                    PocketInput(
                        value = totalInstallments,
                        onValueChange = { totalInstallments = it },
                        placeholder = "e.g. 24",
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Number,
                        autoCapitalize = false,
                        imeAction = ImeAction.Next
                    )
                }
            }
            PocketField(label = "Reference note (optional)") {
                PocketInput(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = if (isIncome) "e.g. FD #10492 maturity note" else "Optional memo",
                    imeAction = ImeAction.Done
                )
            }

            // Footer Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = attemptDismiss,
                    border = BorderStroke(1.dp, EmeraldBorder),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = MintSoft
                    )
                }
                Button(
                    onClick = {
                        if (!isValidYmdDate(nextDueDate)) {
                            viewModel.showToast("Please enter a valid next due date (YYYY-MM-DD)", ToastKind.ERROR)
                            return@Button
                        }
                        if (principalPaise <= 0L) {
                            viewModel.showToast(
                                if (isIncome && hasInterest) "Enter a valid principal amount"
                                else "Enter a valid amount",
                                ToastKind.ERROR
                            )
                            return@Button
                        }
                        if (isIncome && hasInterest && rateBps <= 0) {
                            viewModel.showToast("Enter a valid interest rate (%)", ToastKind.ERROR)
                            return@Button
                        }
                        viewModel.saveRecurringIncomeOrDeposit(
                            editId = editing?.id,
                            name = name,
                            kind = kind,
                            direction = direction,
                            amountPaise = principalPaise,
                            frequency = frequency,
                            intervalCount = intervalCount.toIntOrNull() ?: 1,
                            nextDueDate = nextDueDate,
                            dueTime = dueTime,
                            alertDaysBefore = editing?.alertDaysBefore ?: 3,
                            accountId = accountId,
                            categoryId = effectiveCategoryId,
                            totalInstallments = totalInstallments.toIntOrNull(),
                            note = note,
                            hasInterest = hasInterest,
                            interestMethod = interestMethod,
                            interestRateBps = rateBps,
                            ratePeriod = ratePeriod,
                            autoPost = autoPost,
                            toAccountId = if (isIncome) null else toAccountId,
                            onSaved = onDismiss
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintAccent,
                        contentColor = EmeraldBg
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                        .testTag("save_recurring_schedule_btn")
                ) {
                    Text(
                        text = if (editing != null) "Update Schedule" else "Save Schedule",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = EmeraldCard,
            title = {
                Text(
                    text = stringResource(R.string.sheet_discard_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sheet_discard_body),
                    fontFamily = PlusJakartaFontFamily,
                    color = MintSoft.copy(alpha = 0.85f)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("recurring_discard_confirm_btn")
                ) {
                    Text(
                        text = stringResource(R.string.sheet_discard_confirm_btn),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = CoralAccent
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sheet_discard_keep_btn),
                        fontFamily = PlusJakartaFontFamily,
                        color = MintSoft
                    )
                }
            }
        )
    }
}

/**
 * Surfaces due recurring income & interest-bearing deposits with Auto-Post OFF
 * for clean manual review and 1-tap posting.
 */
@Composable
fun InterestDepositDueReviewCard(
    duePlans: List<RecurringPaymentDetail>,
    viewModel: PocketManagerViewModel,
    onEdit: (RecurringPaymentDetail) -> Unit
) {
    if (duePlans.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EmeraldBg)
            .border(1.dp, MintAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PendingActions,
                contentDescription = "Pending income review",
                tint = MintAccent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Income / Interest Due for Review (${duePlans.size})",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = Color.White
            )
        }
        duePlans.forEach { plan ->
            val preview = InterestDepositEngine.previewPosting(plan.entity)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldCard)
                    .border(1.dp, EmeraldBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = plan.name,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = if (plan.hasInterest) {
                        "+${InterestDepositEngine.formatPaise(preview.postingAmountPaise)} interest · ${InterestDepositEngine.formatRateBadge(plan.entity)}"
                    } else {
                        "+${InterestDepositEngine.formatPaise(preview.postingAmountPaise)} recurring income"
                    }
                    Text(
                        text = subtitle,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = MintAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = { onEdit(plan) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Edit", fontSize = 11.5.sp, color = MintSoft)
                }
                Button(
                    onClick = { viewModel.postRecurringIncomeOrInterest(plan.id) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintAccent,
                        contentColor = EmeraldBg
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("post_due_income_${plan.id}")
                ) {
                    Text(
                        text = "Post",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/**
 * Compact dark-emerald info strip rendered inside a RecurringScreen card for income/interest plans.
 */
@Composable
fun RecurringIncomeCardStrip(
    plan: RecurringPaymentDetail,
    onToggleAutoPost: (Boolean) -> Unit
) {
    if (!plan.isIncome) return
    val preview = remember(plan.entity) { InterestDepositEngine.previewPosting(plan.entity) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(EmeraldBg)
            .border(1.dp, EmeraldBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (plan.hasInterest) {
                        "${InterestDepositEngine.formatRateBadge(plan.entity)} · +${InterestDepositEngine.formatPaise(preview.postingAmountPaise)}/mo"
                    } else {
                        "Recurring Income"
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = MintAccent
                )
                val statusText = plan.lastPostedPeriodKey?.let { "Last posted: $it" } ?: "Not posted yet"
                Text(
                    text = statusText,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.5.sp,
                    color = MintSoft.copy(alpha = 0.78f)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (plan.autoPost) "Auto ON" else "Manual",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.5.sp,
                    color = if (plan.autoPost) MintAccent else AmberAccent
                )
                Switch(
                    checked = plan.autoPost,
                    onCheckedChange = onToggleAutoPost,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = EmeraldBg,
                        checkedTrackColor = MintAccent
                    ),
                    modifier = Modifier.testTag("recurring_card_autopost_${plan.id}")
                )
            }
        }
    }
}

@Composable
private fun DirectionTogglePill(
    label: String,
    selected: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.18f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.6f) else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) accent else MintSoft.copy(alpha = 0.65f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = SoraFontFamily,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            color = if (selected) accent else MintSoft.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MethodToggleChip(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) MintAccent.copy(alpha = 0.16f) else EmeraldBg)
            .border(
                width = 1.dp,
                color = if (selected) MintAccent else EmeraldBorder,
                shape = RoundedCornerShape(11.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = if (selected) MintAccent else Color.White
        )
        Text(
            text = subtitle,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 10.sp,
            color = MintSoft.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun PreviewMetricRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.5.sp,
            color = MintSoft.copy(alpha = 0.8f)
        )
        Text(
            text = value,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = valueColor
        )
    }
}
