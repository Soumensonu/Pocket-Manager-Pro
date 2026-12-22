package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.BudgetPlanKeys
import com.example.domain.FormatUtils
import com.example.domain.SmartSmsParser
import com.example.ui.screens.budgetTemplateIcon
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppScreen
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.QuickMode
import com.example.viewmodel.ToastKind
import com.example.viewmodel.createNoteAndReturnId
import com.example.viewmodel.observeBudgetTemplatesWithItems
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAddModal(
    open: Boolean,
    initialMode: QuickMode,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit
) {
    if (!open) return
    val c = PocketTheme.colors
    val context = LocalContext.current
    val prefillPersonId by viewModel.quickAddPrefillPersonId.collectAsStateWithLifecycle()
    val initialScope by viewModel.quickAddInitialScope.collectAsStateWithLifecycle()
    val editingTx by viewModel.quickAddEditTx.collectAsStateWithLifecycle()
    val isEditing = editingTx != null
    val formKey = editingTx?.id ?: -1

    var mode by remember(initialMode, formKey) { mutableStateOf(initialMode) }
    var amount by remember(initialMode, formKey) {
        mutableStateOf(
            editingTx?.amount?.let { amt ->
                if (amt % 1.0 == 0.0) amt.toLong().toString() else amt.toString()
            } ?: ""
        )
    }
    var accountId by remember(state.accounts, formKey) {
        mutableStateOf(editingTx?.accountId ?: state.accounts.firstOrNull()?.id)
    }
    var toAccountId by remember(state.accounts, formKey) {
        mutableStateOf(
            editingTx?.toAccountId
                ?: state.accounts.drop(1).firstOrNull()?.id
                ?: state.accounts.firstOrNull()?.id
        )
    }
    var categoryId by remember(formKey) { mutableStateOf(editingTx?.categoryId) }
    var goalId by remember(state.goals) { mutableStateOf(state.goals.firstOrNull()?.id) }
    var personId by remember(prefillPersonId, formKey) {
        mutableStateOf(editingTx?.personId ?: prefillPersonId)
    }
    var party by remember(prefillPersonId, formKey) {
        mutableStateOf(
            editingTx?.party
                ?: state.people.find { it.id == prefillPersonId }?.name
                ?: ""
        )
    }
    var note by remember(formKey) { mutableStateOf(editingTx?.note ?: "") }
    var linkedNoteId by remember(formKey) { mutableStateOf(editingTx?.linkedNoteId) }
    var showLinkNotePicker by remember(formKey) { mutableStateOf(false) }
    var showNoteCreator by remember(formKey) { mutableStateOf(false) }
    var date by remember(formKey) { mutableStateOf(editingTx?.date ?: FormatUtils.todayStr()) }
    var selectedBudgetPlanKey by remember(formKey) { mutableStateOf<String?>(editingTx?.budgetPlanKey) }
    var addCategoryDialogOpen by remember(formKey) { mutableStateOf(false) }
    var newCategoryName by remember(formKey) { mutableStateOf("") }

    val budgetTemplatesFlow = remember(viewModel) { viewModel.observeBudgetTemplatesWithItems() }
    val savedBudgetTemplates by budgetTemplatesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val templateNamesById = remember(savedBudgetTemplates) {
        savedBudgetTemplates.associate { it.template.id to it.template.name }
    }
    val templateIconsById = remember(savedBudgetTemplates) {
        savedBudgetTemplates.associate { it.template.id to it.template.iconKey }
    }

    // Expense scope: "individual" or "split" (new expense only)
    var expenseScope by remember(formKey, initialScope) {
        mutableStateOf(if (!isEditing && initialMode == QuickMode.EXPENSE) initialScope else "individual")
    }
    var selectedGroupId by remember(state.groups) { mutableStateOf(state.groups.firstOrNull()?.id) }
    val activeGroup = state.groups.find { it.id == selectedGroupId }
    var paidByParticipantId by remember(activeGroup) {
        mutableStateOf(
            activeGroup?.participants?.find { it.isSelf }?.id
                ?: activeGroup?.participants?.firstOrNull()?.id
        )
    }
    var splitAffectAccountBalance by remember(formKey) { mutableStateOf(true) }
    val isSplitExpenseMode = !isEditing && mode == QuickMode.EXPENSE && expenseScope == "split"
    val selectedSplitPayer = activeGroup?.participants?.find { it.id == paidByParticipantId }
        ?: activeGroup?.participants?.find { it.isSelf }
    val isSplitPayerSelf = selectedSplitPayer?.isSelf ?: true

    // Workspace-aware Expense Allocation ("general" by default, or "member")
    val isBusinessWorkspace = state.activeProfile.isBusinessOrWorkWorkspace()
    val activeFamilyMembers = remember(state.familyMembers) {
        state.familyMembers.filter { it.isActive }
    }
    var expenseForMode by remember(formKey) {
        mutableStateOf(
            if (editingTx?.type == "expense" && editingTx?.beneficiaryMemberId != null) "member" else "general"
        )
    }
    var beneficiaryMemberId by remember(formKey) {
        mutableStateOf<Int?>(
            if (editingTx?.type == "expense") editingTx?.beneficiaryMemberId else null
        )
    }

    // Processing / Convenience Fee state (auto-shown for Credit Cards, toggleable for any transaction)
    var showOptionalFee by remember(formKey) { mutableStateOf(false) }
    var feeAmount by remember(formKey) { mutableStateOf("") }
    var feeBearer by remember(formKey) { mutableStateOf("self") } // "self" or "recoverable"
    var feePartyName by remember(formKey) { mutableStateOf("") }
    val launchFeeContactPicker = rememberContactPickerLauncher { pickedName, _ ->
        if (pickedName.isNotBlank()) feePartyName = pickedName
    }

    // Bank SMS Paste Box
    var showSmsPasteBox by remember { mutableStateOf(false) }
    var smsRawText by remember { mutableStateOf("") }

    val kindFilter = if (mode == QuickMode.INCOME) "income" else "expense"
    val tree = remember(state.categories, kindFilter) {
        state.categories.filter { it.kind == kindFilter }
    }
    val selectedAccountObj = state.accounts.find { it.id == accountId }
    val selectedAccountBalance = selectedAccountObj?.balance
    val isSelectedCard = selectedAccountObj?.isCreditCard == true

    val defaultGroupLabel = stringResource(R.string.budget_tpl_default_group_name)
    val matchingPlanOptions = remember(date, state.budgets, templateNamesById, templateIconsById, defaultGroupLabel) {
        if (!isValidYmdDate(date)) emptyList()
        else BudgetPlanKeys.activePlanOptionsForDate(
            budgets = state.budgets,
            date = date,
            templateNamesById = templateNamesById,
            templateIconsById = templateIconsById,
            defaultGroupLabel = defaultGroupLabel
        )
    }
    val hasArchivedPlanSelection = remember(selectedBudgetPlanKey, matchingPlanOptions) {
        selectedBudgetPlanKey != null && matchingPlanOptions.none { it.planKey == selectedBudgetPlanKey }
    }
    val showBudgetAssignRow = mode == QuickMode.EXPENSE &&
        !isSplitExpenseMode &&
        (matchingPlanOptions.any { it.isEvent } ||
            matchingPlanOptions.size >= 2 ||
            editingTx?.budgetPlanKey != null ||
            selectedBudgetPlanKey != null)

    // Live Budget Impact Preview when entering an Expense (strictly isolated by selectedBudgetPlanKey)
    val matchingBudgetInfo: Triple<String, Double, Double>? = remember(
        mode,
        date,
        categoryId,
        amount,
        selectedBudgetPlanKey,
        state.budgets,
        state.categories
    ) {
        if (mode != QuickMode.EXPENSE) null
        else {
            val enteredAmt = amount.toDoubleOrNull() ?: 0.0
            val catId = categoryId
            val eligible = state.budgets.filter { b ->
                val inDate = if (isValidYmdDate(date)) date in b.startDate..b.endDate else true
                if (!inDate) return@filter false
                if (selectedBudgetPlanKey != null) {
                    b.planKey == selectedBudgetPlanKey
                } else {
                    !BudgetPlanKeys.isEventBudget(b.entity)
                }
            }
            val matched = eligible.find { b ->
                if (catId == null) false
                else b.categoryId == catId ||
                    state.categories.find { it.id == b.categoryId }?.children?.any { ch -> ch.id == catId } == true ||
                    b.items.any { item -> item.subCategoryId == catId }
            } ?: eligible.firstOrNull()

            matched?.let { b ->
                val matchingBucket = if (catId != null) {
                    b.items.find { item -> item.subCategoryId == catId }
                } else null
                val currentSpent = matchingBucket?.actual ?: b.spent
                val limit = matchingBucket?.planned ?: b.amount
                val label = matchingBucket?.let { "${b.name} › ${it.label}" } ?: b.name
                val projected = currentSpent + enteredAmt
                val pct = if (limit > 0.0) (projected / limit) * 100.0 else 0.0
                Triple(label, limit - projected, pct)
            }
        }
    }

    fun applyParsedSms(raw: String) {
        val parsed = SmartSmsParser.parsePaymentText(raw, "Manual Paste")
        if (parsed == null) {
            viewModel.showToast("Could not detect amount/payment from text", ToastKind.WARN)
            return
        }
        mode = if (parsed.type == "income") QuickMode.INCOME else QuickMode.EXPENSE
        amount = if (parsed.amount % 1.0 == 0.0) parsed.amount.toLong().toString() else parsed.amount.toString()
        party = parsed.partyOrMerchant
        note = parsed.rawText.take(90)
        if (!parsed.accountHint.isNullOrBlank()) {
            val matchedAcc = state.accounts.find {
                it.name.contains(parsed.accountHint, ignoreCase = true) ||
                    (it.institution?.contains(parsed.accountHint, ignoreCase = true) == true)
            }
            if (matchedAcc != null) accountId = matchedAcc.id
        }
        showSmsPasteBox = false
        viewModel.showToast("Auto-filled ${FormatUtils.money(parsed.amount)} (${parsed.type})", ToastKind.SUCCESS)
    }

    PocketModal(
        open = open,
        onClose = onClose,
        title = if (isEditing) "Edit entry" else "New entry",
        sub = if (isEditing) {
            if (isBusinessWorkspace) {
                "Update amount, source account, category, or allocation"
            } else {
                "Update amount, source account, category, or beneficiary member"
            }
        } else {
            "Record income, individual or group split expense, transfer, or goal deposit"
        },
        footer = {
            PocketBtn(
                text = "Cancel",
                variant = BtnVariant.GHOST,
                onClick = onClose
            )
            PocketBtn(
                text = when {
                    isEditing -> "Save changes"
                    mode == QuickMode.EXPENSE && expenseScope == "split" -> "Save & Split"
                    else -> "Save entry"
                },
                testTag = "quick_add_save_button",
                onClick = {
                    if (!isValidYmdDate(date)) {
                        viewModel.showToast("Please enter a valid date (YYYY-MM-DD)", ToastKind.ERROR)
                        return@PocketBtn
                    }
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    if (!isEditing && mode == QuickMode.GOAL) {
                        val gId = goalId
                        if (gId == null) {
                            viewModel.showToast("Pick a goal first", ToastKind.ERROR)
                            return@PocketBtn
                        }
                        viewModel.recordGoalTransaction(
                            goalId = gId,
                            mode = "deposit",
                            amount = amt,
                            accountId = accountId,
                            categoryId = null,
                            date = date,
                            note = note,
                            onSuccess = onClose
                        )
                    } else {
                        val txType = when (mode) {
                            QuickMode.INCOME -> "income"
                            QuickMode.TRANSFER -> "transfer"
                            else -> "expense"
                        }
                        val useSplitGroup = if (!isEditing && mode == QuickMode.EXPENSE && expenseScope == "split") selectedGroupId else null
                        if (!isEditing && mode == QuickMode.EXPENSE && expenseScope == "split" && useSplitGroup == null) {
                            viewModel.showToast("Create or select a split group first", ToastKind.ERROR)
                            return@PocketBtn
                        }
                        val isIndividualExpense = txType == "expense" && useSplitGroup == null
                        if (isIndividualExpense && expenseForMode == "member" && beneficiaryMemberId == null) {
                            viewModel.showToast(
                                if (isBusinessWorkspace) {
                                    "Please select a person, asset, or project"
                                } else {
                                    "Please select who this expense is for"
                                },
                                ToastKind.ERROR
                            )
                            return@PocketBtn
                        }
                        val resolvedBeneficiaryId = if (isIndividualExpense && expenseForMode == "member") {
                            beneficiaryMemberId
                        } else {
                            null
                        }
                        val targetEdit = editingTx
                        val resolvedBudgetPlanKey = if (isIndividualExpense) selectedBudgetPlanKey else null
                        if (targetEdit != null) {
                            viewModel.updateTransaction(
                                txId = targetEdit.id,
                                type = txType,
                                amount = amt,
                                accountId = accountId,
                                toAccountId = toAccountId,
                                categoryId = categoryId,
                                personId = personId,
                                party = party,
                                note = note,
                                date = date,
                                beneficiaryMemberId = resolvedBeneficiaryId,
                                updateLinkedNote = true,
                                linkedNoteId = linkedNoteId,
                                updateBudgetPlanKey = true,
                                budgetPlanKey = resolvedBudgetPlanKey,
                                onSuccess = onClose
                            )
                        } else {
                            val parsedFee = if (isSelectedCard || showOptionalFee) (feeAmount.toDoubleOrNull() ?: 0.0) else 0.0
                            if (parsedFee > 0.0 && feeBearer == "recoverable" && feePartyName.isBlank()) {
                                viewModel.showToast("Enter who should reimburse this processing fee", ToastKind.ERROR)
                                return@PocketBtn
                            }
                            viewModel.addTransaction(
                                type = txType,
                                amount = amt,
                                accountId = if (isSplitExpenseMode && (!isSplitPayerSelf || !splitAffectAccountBalance)) null else accountId,
                                toAccountId = toAccountId,
                                categoryId = categoryId,
                                personId = personId,
                                party = party,
                                note = note,
                                date = date,
                                splitGroupId = useSplitGroup,
                                splitPaidByParticipantId = paidByParticipantId,
                                splitAffectAccountBalance = isSplitPayerSelf && splitAffectAccountBalance,
                                beneficiaryMemberId = resolvedBeneficiaryId,
                                feeAmount = parsedFee,
                                feeBearer = feeBearer,
                                feePartyName = feePartyName.trim(),
                                linkedNoteId = linkedNoteId,
                                budgetPlanKey = resolvedBudgetPlanKey,
                                onSuccess = onClose
                            )
                        }
                    }
                }
            )
        }
    ) {
        // Smart Bank / UPI SMS Bar
        WellBox(padding = 10.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Sms,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Auto-fill from Bank / UPI SMS",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = c.ink900
                        )
                        Text(
                            text = "Paste a payment message to detect amount & merchant",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink600
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PocketBtn(
                        text = "Clipboard",
                        size = BtnSize.XS,
                        variant = BtnVariant.OUTLINE,
                        icon = { Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(12.dp)) },
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
                            if (clipText.isBlank()) {
                                showSmsPasteBox = !showSmsPasteBox
                            } else {
                                applyParsedSms(clipText)
                            }
                        }
                    )
                    PocketBtn(
                        text = if (showSmsPasteBox) "Hide" else "Paste SMS",
                        size = BtnSize.XS,
                        variant = BtnVariant.NEUTRAL,
                        onClick = { showSmsPasteBox = !showSmsPasteBox }
                    )
                }
            }
            if (showSmsPasteBox) {
                Spacer(modifier = Modifier.height(8.dp))
                PocketInput(
                    value = smsRawText,
                    onValueChange = { smsRawText = it },
                    placeholder = "e.g. Rs. 450.00 debited from A/c XX4821 via UPI to Zomato...",
                    singleLine = false,
                    autoCapitalize = false
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    PocketBtn(
                        text = "Detect & Fill",
                        size = BtnSize.SM,
                        onClick = { applyParsedSms(smsRawText) }
                    )
                }
            }
        }

        SegmentedControl(
            value = mode,
            onChange = { nextMode ->
                mode = nextMode
                categoryId = null
                if (nextMode != QuickMode.EXPENSE) {
                    expenseForMode = "general"
                    beneficiaryMemberId = null
                }
            },
            options = buildList {
                add(SegmentOption(QuickMode.EXPENSE, "Expense"))
                add(SegmentOption(QuickMode.INCOME, "Income"))
                add(SegmentOption(QuickMode.TRANSFER, "Transfer"))
                if (!isEditing && state.featureFlags.goalsAndBudgets) {
                    add(SegmentOption(QuickMode.GOAL, "Goal deposit"))
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        // Quick multi-item Expense Templates row (new individual expense only)
        if (!isEditing && mode == QuickMode.EXPENSE && expenseScope == "individual") {
            QuickTemplatesChipRow(
                state = state,
                viewModel = viewModel,
                onManageClick = {
                    onClose()
                    viewModel.navigateTo(AppScreen.EXPENSE_TEMPLATES)
                }
            )
        }

        // Individual vs Split with Group toggle when mode == EXPENSE (new entries)
        if (!isEditing && mode == QuickMode.EXPENSE && state.featureFlags.splitAndShare) {
            PocketField(
                label = "Expense type",
                hint = if (expenseScope == "split") "Shares equally across group members" else "Personal ledger expense"
            ) {
                SegmentedControl(
                    value = expenseScope,
                    onChange = { nextScope ->
                        expenseScope = nextScope
                        if (nextScope == "split") {
                            expenseForMode = "general"
                            beneficiaryMemberId = null
                        }
                    },
                    options = listOf(
                        SegmentOption("individual", "Individual Expense"),
                        SegmentOption("split", "Split with Group (${state.groups.size})")
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // General Expense vs Member-specific / Specific Person, Asset, or Project Allocation (Expense transactions only)
        if (mode == QuickMode.EXPENSE && expenseScope == "individual") {
            PocketField(
                label = "Expense for",
                hint = if (expenseForMode == "member") {
                    if (isBusinessWorkspace) {
                        "Tracked for a specific staff member, asset, or project (separate from Paid By account)"
                    } else {
                        "Tracked specifically for one family member (separate from Paid By account)"
                    }
                } else {
                    if (isBusinessWorkspace) {
                        "General business overhead (rent, utilities, office supplies)"
                    } else {
                        "Household / collective expense (groceries, rent, electricity)"
                    }
                }
            ) {
                SegmentedControl(
                    value = expenseForMode,
                    onChange = { nextAlloc ->
                        expenseForMode = nextAlloc
                        if (nextAlloc == "general") {
                            beneficiaryMemberId = null
                        } else if (beneficiaryMemberId == null) {
                            beneficiaryMemberId = activeFamilyMembers.firstOrNull()?.id
                        }
                    },
                    options = listOf(
                        SegmentOption("general", "General Expense"),
                        SegmentOption(
                            "member",
                            if (isBusinessWorkspace) "Specific Person / Asset / Project" else "Member-specific"
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_allocation_selector")
                )
            }

            if (expenseForMode == "member") {
                val memberDropdownOptions = remember(activeFamilyMembers, state.familyMembers, beneficiaryMemberId) {
                    val opts = activeFamilyMembers.map { m ->
                        val label = if (m.relationship.equals(m.name, ignoreCase = true)) {
                            m.name
                        } else {
                            "${m.name} (${m.relationship})"
                        }
                        SelectOption<Int?>(m.id, label)
                    }.toMutableList()
                    val selectedId = beneficiaryMemberId
                    if (selectedId != null && activeFamilyMembers.none { it.id == selectedId }) {
                        state.familyMembers.find { it.id == selectedId }?.let { inactive ->
                            opts.add(0, SelectOption<Int?>(inactive.id, "${inactive.name} (Inactive)"))
                        }
                    }
                    opts
                }
                PocketField(
                    label = "Expense For *",
                    hint = if (isBusinessWorkspace) {
                        "Choose the staff member, asset, or project"
                    } else {
                        "Choose the beneficiary family member"
                    }
                ) {
                    CustomizableDropdownField(
                        value = beneficiaryMemberId,
                        onValueChange = { beneficiaryMemberId = it },
                        options = memberDropdownOptions,
                        placeholder = if (isBusinessWorkspace) "Select staff, asset, or project" else "Select family member",
                        addActionLabel = if (isBusinessWorkspace) "+ Add New" else "+ Add Member",
                        addDialogTitle = if (isBusinessWorkspace) "Add Staff / Asset / Project" else "Add Family Member",
                        addDialogSubtitle = "Saved to this workspace and selected for this expense",
                        addInputLabel = if (isBusinessWorkspace) "Name" else "Member Name",
                        addInputPlaceholder = if (isBusinessWorkspace) {
                            "e.g. Rajesh (Driver), Truck WB-04, Site A"
                        } else {
                            "e.g. Wife, Father, Aarav"
                        },
                        secondaryInputLabel = if (isBusinessWorkspace) "Type (optional)" else "Relationship (optional)",
                        secondaryInputPlaceholder = if (isBusinessWorkspace) {
                            "e.g. Staff / Employee, Vehicle, Machine, Project"
                        } else {
                            "e.g. Wife, Son, Father, Mother, Other"
                        },
                        secondaryKeyboardType = KeyboardType.Text,
                        onAddCustom = { memberName, rel ->
                            viewModel.addFamilyMember(
                                name = memberName,
                                relationship = rel.ifBlank { "Other" }
                            ) { newId ->
                                beneficiaryMemberId = newId
                            }
                        },
                        testTag = "expense_for_member_dropdown"
                    )
                }
            }
        }

        PocketField(
            label = "Amount",
            hint = selectedAccountBalance?.let { "Selected account holds ${FormatUtils.money(it)}" }
        ) {
            PocketMoneyInput(
                value = amount,
                onValueChange = { amount = it },
                placeholder = "0.00",
                imeAction = ImeAction.Next
            )
        }

        // Live Over-Budget Warning / Status Indicator
        if (mode == QuickMode.EXPENSE && matchingBudgetInfo != null) {
            val budgetLabel = matchingBudgetInfo.first
            val remainingAfter = matchingBudgetInfo.second
            val projectedPct = matchingBudgetInfo.third
            val isOver = remainingAfter < 0.0
            val isNear = projectedPct >= 80.0 && !isOver
            val bannerColor = if (isOver) c.coral else if (isNear) Color(0xFFB4791B) else c.brand600
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bannerColor.copy(alpha = 0.12f))
                    .border(1.dp, bannerColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isOver || isNear) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = bannerColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isOver) "OVER BUDGET WARNING · $budgetLabel"
                        else if (isNear) "APPROACHING BUDGET LIMIT · $budgetLabel"
                        else "Budget check · $budgetLabel",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = bannerColor
                    )
                    Text(
                        text = if (isOver) "Exceeds planned limit by ${FormatUtils.money(-remainingAfter)} (${FormatUtils.pct(projectedPct)} used)"
                        else "${FormatUtils.money(max(0.0, remainingAfter))} remaining after this entry (${FormatUtils.pct(projectedPct)} used)",
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 11.5.sp,
                        color = c.ink900
                    )
                }
            }
        }

        // Split Group Options when Expense + Split is chosen
        if (mode == QuickMode.EXPENSE && expenseScope == "split") {
            WellBox(padding = 12.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = c.brand600, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Group Split Configuration",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.ink900
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (state.groups.isEmpty()) {
                    Text(
                        text = "No split groups found. Open 'Split & Shares' from the menu to create a group first.",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = c.coral
                    )
                } else {
                    PocketField(label = "Select split group") {
                        PocketSelect(
                            value = selectedGroupId,
                            onValueChange = {
                                selectedGroupId = it
                                val grp = state.groups.find { g -> g.id == it }
                                paidByParticipantId = grp?.participants?.find { p -> p.isSelf }?.id
                                    ?: grp?.participants?.firstOrNull()?.id
                            },
                            options = state.groups.map {
                                SelectOption(it.id, "${it.name} (${it.participants.size} members)")
                            }
                        )
                    }
                    if (activeGroup != null && activeGroup.participants.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        PocketField(label = "Paid by member") {
                            CustomizableDropdownField(
                                value = paidByParticipantId,
                                onValueChange = { paidByParticipantId = it },
                                options = activeGroup.participants.map {
                                    SelectOption<Int?>(it.id, if (it.isSelf) "${it.name} (You)" else it.name)
                                },
                                addActionLabel = "+ Add New Person",
                                addDialogTitle = "Add Group Member",
                                addDialogSubtitle = "Adds this member to '${activeGroup.name}' and selects them as payer",
                                addInputLabel = "Member Name",
                                addInputPlaceholder = "e.g. Priya Sharma",
                                secondaryInputLabel = "Mobile Number (optional)",
                                onAddCustom = { memberName, memberPhone ->
                                    viewModel.addQuickGroupMember(
                                        groupId = activeGroup.id,
                                        name = memberName,
                                        phone = memberPhone
                                    ) { newParticipantId ->
                                        paidByParticipantId = newParticipantId
                                    }
                                },
                                testTag = "quick_add_split_paid_by_dropdown"
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (isSplitPayerSelf) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.brand600.copy(alpha = 0.08f))
                                    .border(1.dp, c.brand600.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Affect Account Balance",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = c.ink900
                                    )
                                    Text(
                                        text = if (splitAffectAccountBalance) "Deducts from your selected account" else "Tracks split only — accounts untouched",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.5.sp,
                                        color = c.ink600
                                    )
                                }
                                androidx.compose.material3.Switch(
                                    checked = splitAffectAccountBalance,
                                    onCheckedChange = { splitAffectAccountBalance = it },
                                    modifier = Modifier.testTag("quick_add_split_affect_account_switch")
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFB4791B).copy(alpha = 0.12f))
                                    .border(1.dp, Color(0xFFB4791B).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Paid externally by ${selectedSplitPayer?.name ?: "member"} — your account balances will not be affected.",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = c.ink900
                                )
                            }
                        }
                        val amtVal = amount.toDoubleOrNull() ?: 0.0
                        if (amtVal > 0) {
                            val perHead = amtVal / max(1, activeGroup.participants.size)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Equal split: ${FormatUtils.money(perHead)} per person across ${activeGroup.participants.size} members",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = c.brand600
                            )
                        }
                    }
                }
            }
        }

        if (mode == QuickMode.GOAL) {
            PocketField(
                label = "Which goal",
                hint = state.goals.find { it.id == goalId }?.let { "${FormatUtils.money(it.saved)} saved so far" }
            ) {
                PocketSelect(
                    value = goalId,
                    onValueChange = { goalId = it },
                    options = state.goals.map { SelectOption(it.id, "${it.name} — target ${FormatUtils.money(it.targetAmount)}") },
                    placeholder = "Choose a goal"
                )
            }
            PocketField(label = "Deposit from account") {
                PocketSelect(
                    value = accountId,
                    onValueChange = { accountId = it },
                    options = state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") },
                    placeholder = "Choose an account"
                )
            }
        } else {
            if (!isSplitExpenseMode || (isSplitPayerSelf && splitAffectAccountBalance)) {
                PocketField(
                    label = when (mode) {
                        QuickMode.TRANSFER -> "From account"
                        QuickMode.EXPENSE -> if (isSplitExpenseMode) "Paid From Account" else "Paid by (Source Account)"
                        else -> "Account"
                    }
                ) {
                    PocketSelect(
                        value = accountId,
                        onValueChange = { accountId = it },
                        options = state.accounts.map {
                            val label = if (it.isCreditCard) {
                                "${it.name} (Card) — Due ${com.example.domain.MemberExpenseReportEngine.formatMinorUnits(it.currentDuePaise)}"
                            } else {
                                "${it.name} — ${FormatUtils.money(it.balance)}"
                            }
                            SelectOption(it.id, label)
                        },
                        placeholder = "Choose an account"
                    )
                }
                if (selectedAccountObj != null && selectedAccountObj.isCreditCard) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.brand50)
                            .border(1.dp, c.brand600.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Card Due: ${com.example.domain.MemberExpenseReportEngine.formatMinorUnits(selectedAccountObj.currentDuePaise)}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = c.coral
                        )
                        Text(
                            text = "Avail Limit: ${com.example.domain.MemberExpenseReportEngine.formatMinorUnits(selectedAccountObj.availableLimitPaise)}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = c.brand700
                        )
                    }
                }
                if (!isEditing && (isSelectedCard || showOptionalFee)) {
                    WellBox(padding = 10.dp) {
                        PocketField(
                            label = "Processing / Convenience Fee (optional)",
                            hint = if (isSelectedCard) "Auto-shown for credit cards" else "Optional bank or platform charge"
                        ) {
                            PocketMoneyInput(
                                value = feeAmount,
                                onValueChange = { feeAmount = it },
                                placeholder = "0",
                                imeAction = ImeAction.Next
                            )
                        }
                        if ((feeAmount.toDoubleOrNull() ?: 0.0) > 0.0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            PocketField(label = "Who bears this fee?") {
                                SegmentedControl(
                                    value = feeBearer,
                                    onChange = { feeBearer = it },
                                    options = listOf(
                                        SegmentOption("self", "I bear it (Expense)"),
                                        SegmentOption("recoverable", "Recoverable")
                                    )
                                )
                            }
                            if (feeBearer == "recoverable") {
                                Spacer(modifier = Modifier.height(6.dp))
                                PocketField(label = "Recover from (Person)") {
                                    PocketInput(
                                        value = feePartyName,
                                        onValueChange = { feePartyName = it },
                                        placeholder = "Person name",
                                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                                        trailingIcon = {
                                            ContactPickerIconButton(
                                                onClick = launchFeeContactPicker,
                                                testTag = "quick_add_fee_pick_contact_btn"
                                            )
                                        }
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Logged as a separate Bank Charges & Fees expense.",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 10.5.sp,
                                    color = c.brand700
                                )
                            }
                        }
                    }
                } else if (!isEditing && mode != QuickMode.GOAL) {
                    Text(
                        text = "+ Add Processing / Convenience Fee",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = c.brand700,
                        modifier = Modifier
                            .clickable { showOptionalFee = true }
                            .padding(vertical = 4.dp)
                            .testTag("quick_add_toggle_fee_btn")
                    )
                }
            }
            if (mode == QuickMode.TRANSFER) {
                PocketField(label = "To account") {
                    PocketSelect(
                        value = toAccountId,
                        onValueChange = { toAccountId = it },
                        options = state.accounts
                            .filter { it.id != accountId }
                            .map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") },
                        placeholder = "Choose destination account"
                    )
                }
            } else {
                val activeMainCat = remember(tree, categoryId) {
                    tree.find { main ->
                        main.id == categoryId || main.children.any { sub -> sub.id == categoryId }
                    }
                }
                val selectedMainId: Int? = activeMainCat?.id
                val selectedSubId: Int? = activeMainCat?.children?.find { it.id == categoryId }?.id

                PocketField(label = "Category") {
                    CustomizableDropdownField(
                        value = selectedMainId,
                        onValueChange = { newMainId -> categoryId = newMainId },
                        options = listOf(SelectOption<Int?>(null, "Choose a category")) +
                            tree.map { main -> SelectOption<Int?>(main.id, main.name) },
                        placeholder = "Choose a category",
                        addActionLabel = "+ Add New Category",
                        addDialogTitle = "Add New Category",
                        addDialogSubtitle = "Creates a new ${if (kindFilter == "income") "income" else "expense"} category in ${state.activeProfile.name} and selects it",
                        addInputLabel = "Category Name",
                        addInputPlaceholder = if (kindFilter == "income") "e.g. Freelance, Bonus" else "e.g. Pet Care, Gym",
                        onAddCustom = { catName, _ ->
                            viewModel.addQuickCategory(
                                name = catName,
                                kind = kindFilter,
                                parentId = null
                            ) { newCatId ->
                                categoryId = newCatId
                            }
                        },
                        testTag = "quick_add_category_dropdown"
                    )
                }
                if (activeMainCat != null) {
                    PocketField(label = "Sub-category", hint = "Optional under ${activeMainCat.name}") {
                        CustomizableDropdownField(
                            value = selectedSubId,
                            onValueChange = { newSubId ->
                                categoryId = newSubId ?: activeMainCat.id
                            },
                            options = listOf(SelectOption<Int?>(null, "${activeMainCat.name} (General)")) +
                                activeMainCat.children.map { sub -> SelectOption<Int?>(sub.id, sub.name) },
                            placeholder = "${activeMainCat.name} (General)",
                            addActionLabel = "+ Add New Sub-category",
                            addDialogTitle = "Add Sub-category",
                            addDialogSubtitle = "Added under '${activeMainCat.name}' and selected automatically",
                            addInputLabel = "Sub-category Name",
                            addInputPlaceholder = "e.g. Coffee, Metro Pass",
                            onAddCustom = { subName, _ ->
                                viewModel.addQuickCategory(
                                    name = subName,
                                    kind = kindFilter,
                                    parentId = activeMainCat.id
                                ) { newSubId ->
                                    categoryId = newSubId
                                }
                            },
                            testTag = "quick_add_subcategory_dropdown"
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PocketField(label = "Date", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = date,
                    onValueChange = { date = it },
                    placeholder = "YYYY-MM-DD"
                )
            }
            PocketField(
                label = if (mode == QuickMode.GOAL) "Reference" else if (expenseScope == "split" && mode == QuickMode.EXPENSE) "Expense title" else "Paid to / merchant",
                modifier = Modifier.weight(1f)
            ) {
                PocketInput(
                    value = party,
                    onValueChange = { party = it },
                    placeholder = if (expenseScope == "split") "e.g. Dinner at Spice Villa" else "Optional",
                    imeAction = ImeAction.Next,
                    capitalization = if (expenseScope == "split" && mode == QuickMode.EXPENSE) {
                        androidx.compose.ui.text.input.KeyboardCapitalization.Sentences
                    } else {
                        androidx.compose.ui.text.input.KeyboardCapitalization.Words
                    }
                )
            }
        }

        if (showBudgetAssignRow) {
            PocketField(
                label = stringResource(R.string.budget_assign_label),
                hint = if (selectedBudgetPlanKey != null) {
                    stringResource(R.string.budget_assign_hint_scoped)
                } else {
                    null
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("quick_add_budget_assign_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isRegularSelected = selectedBudgetPlanKey == null
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(
                                if (isRegularSelected) {
                                    c.brand600.copy(alpha = if (c.isDark) 0.28f else 0.14f)
                                } else {
                                    c.paper200.copy(alpha = 0.6f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (isRegularSelected) c.brand600 else c.ink900.copy(alpha = 0.12f),
                                shape = CircleShape
                            )
                            .clickable { selectedBudgetPlanKey = null }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("budget_assign_chip_regular"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.budget_assign_regular),
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = if (isRegularSelected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = if (isRegularSelected) (if (c.isDark) c.mint else c.brand700) else c.ink700,
                            maxLines = 1
                        )
                    }

                    matchingPlanOptions.forEach { option ->
                        val isSelected = selectedBudgetPlanKey == option.planKey
                        val chipAccent = if (option.isEvent) {
                            if (c.isDark) Color(0xFFF2B455) else Color(0xFFB45309)
                        } else {
                            if (c.isDark) c.mint else c.brand600
                        }
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) {
                                        chipAccent.copy(alpha = if (c.isDark) 0.24f else 0.14f)
                                    } else {
                                        c.paper200.copy(alpha = 0.6f)
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) chipAccent else c.ink900.copy(alpha = 0.12f),
                                    shape = CircleShape
                                )
                                .clickable { selectedBudgetPlanKey = option.planKey }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("budget_assign_chip_${option.planKey}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (!option.iconKey.isNullOrBlank()) {
                                Icon(
                                    imageVector = budgetTemplateIcon(option.iconKey),
                                    contentDescription = null,
                                    tint = if (isSelected) chipAccent else c.ink600,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = option.label,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = if (isSelected) chipAccent else c.ink800,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (hasArchivedPlanSelection) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(c.coral.copy(alpha = if (c.isDark) 0.22f else 0.12f))
                                .border(1.dp, c.coral.copy(alpha = 0.6f), CircleShape)
                                .clickable { selectedBudgetPlanKey = null }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("budget_assign_chip_archived"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.budget_assign_archived),
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = c.coral,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.budget_assign_remove_archived_desc),
                                tint = c.coral,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }

        if (mode != QuickMode.TRANSFER && mode != QuickMode.GOAL) {
            PocketField(label = "Contact profile", hint = "Optional") {
                CustomizableDropdownField(
                    value = personId,
                    onValueChange = {
                        personId = it
                        if (party.isBlank() && it != null) {
                            party = state.people.find { p -> p.id == it }?.name ?: ""
                        }
                    },
                    options = listOf(SelectOption<Int?>(null, "No linked profile")) +
                        state.people.map { p ->
                            SelectOption<Int?>(
                                p.id,
                                if (!p.phone.isNullOrBlank()) "${p.name} · ${p.phone}" else p.name
                            )
                        },
                    addActionLabel = "+ Add New Person",
                    addDialogTitle = "Add New Person",
                    addDialogSubtitle = "Saves to your People directory and links to this transaction",
                    addInputLabel = "Full Name",
                    addInputPlaceholder = "e.g. Rahul Das",
                    secondaryInputLabel = "Mobile Number (optional)",
                    onAddCustom = { personName, personPhone ->
                        viewModel.addQuickPerson(
                            name = personName,
                            phone = personPhone
                        ) { newId, cleanName, _ ->
                            personId = newId
                            if (party.isBlank()) {
                                party = cleanName
                            }
                        }
                    },
                    testTag = "quick_add_person_dropdown"
                )
            }
        }

        PocketField(label = "Note") {
            PocketInput(
                value = note,
                onValueChange = { note = it },
                placeholder = "Anything worth remembering...",
                singleLine = false,
                imeAction = ImeAction.Done
            )
        }

        if (mode != QuickMode.GOAL && state.featureFlags.notesAndChecklists) {
            val selectedLinkedNote = remember(linkedNoteId, state.notes) {
                linkedNoteId?.let { id -> state.notes.find { it.id == id } }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.paper200.copy(alpha = 0.55f))
                    .border(
                        width = 1.dp,
                        color = if (selectedLinkedNote != null) c.brand400 else c.ink900.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { showLinkNotePicker = true }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("quick_add_link_note_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = "Link note",
                    tint = if (selectedLinkedNote != null) c.brand600 else c.ink600,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedLinkedNote?.title ?: "Link Note (Optional)",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = c.ink900,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (selectedLinkedNote != null) {
                            "${noteWordCount(selectedLinkedNote.content)} words attached · Tap to change"
                        } else {
                            "Attach an existing or new long Note"
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = c.ink600
                    )
                }
                if (selectedLinkedNote != null) {
                    IconButton(onClick = { linkedNoteId = null }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove linked note",
                            tint = c.coral,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (mode != QuickMode.TRANSFER && mode != QuickMode.GOAL) {
            Text(
                text = "Quick category chips",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = c.ink600
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tree.take(8).forEach { cat ->
                    val targetId = cat.children.firstOrNull()?.id ?: cat.id
                    val selected = categoryId == targetId || categoryId == cat.id
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) c.brand50 else c.paper200.copy(alpha = 0.6f))
                            .border(
                                1.dp,
                                if (selected) c.brand400 else c.ink900.copy(alpha = 0.1f),
                                CircleShape
                            )
                            .clickable { categoryId = targetId }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(cat.color))
                        )
                        Text(
                            text = cat.name,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = c.ink800
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.brand50)
                        .border(1.dp, c.brand600.copy(alpha = 0.45f), CircleShape)
                        .clickable {
                            newCategoryName = ""
                            addCategoryDialogOpen = true
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("quick_add_new_category_chip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "+ Add New Category",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = c.brand700
                    )
                }
            }
        }
    }

    PocketModal(
        open = addCategoryDialogOpen,
        onClose = { addCategoryDialogOpen = false },
        title = "Add New Category",
        sub = "Saved to ${state.activeProfile.name} (${if (kindFilter == "income") "Income" else "Expense"}) and selected immediately",
        footer = {
            PocketBtn(
                text = "Cancel",
                variant = BtnVariant.GHOST,
                onClick = { addCategoryDialogOpen = false }
            )
            PocketBtn(
                text = "Save & Select",
                variant = BtnVariant.PRIMARY,
                enabled = newCategoryName.trim().isNotBlank(),
                testTag = "quick_add_new_category_save_btn",
                onClick = {
                    val clean = newCategoryName.trim()
                    if (clean.isNotBlank()) {
                        viewModel.addQuickCategory(
                            name = clean,
                            kind = kindFilter,
                            parentId = null
                        ) { newCatId ->
                            categoryId = newCatId
                        }
                        addCategoryDialogOpen = false
                    }
                }
            )
        }
    ) {
        PocketField(label = "Category Name") {
            PocketInput(
                value = newCategoryName,
                onValueChange = { newCategoryName = it },
                placeholder = if (kindFilter == "income") "e.g. Freelance, Bonus" else "e.g. Pet Care, Gym",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            )
        }
    }

    LinkNotePickerDialog(
        open = showLinkNotePicker,
        notes = state.notes,
        currentLinkedNoteId = linkedNoteId,
        onDismiss = { showLinkNotePicker = false },
        onSelectNote = { id -> linkedNoteId = id },
        onCreateNew = { showNoteCreator = true }
    )

    NoteReaderEditorDialog(
        open = showNoteCreator,
        existingNote = null,
        initialTitleSuggestion = party.trim().ifBlank { "Transaction note" },
        onDismiss = { showNoteCreator = false },
        onSave = { title, content, tagsCsv ->
            viewModel.createNoteAndReturnId(title, content, tagsCsv) { newId ->
                linkedNoteId = newId
            }
        }
    )
}
