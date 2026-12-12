package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.FormatUtils
import com.example.domain.SmartSmsParser
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.QuickMode
import com.example.viewmodel.ToastKind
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

    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var amount by remember(initialMode) { mutableStateOf("") }
    var accountId by remember(state.accounts) { mutableStateOf(state.accounts.firstOrNull()?.id) }
    var toAccountId by remember(state.accounts) {
        mutableStateOf(state.accounts.drop(1).firstOrNull()?.id ?: state.accounts.firstOrNull()?.id)
    }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var goalId by remember(state.goals) { mutableStateOf(state.goals.firstOrNull()?.id) }
    var personId by remember(prefillPersonId) { mutableStateOf(prefillPersonId) }
    var party by remember(prefillPersonId) {
        mutableStateOf(state.people.find { it.id == prefillPersonId }?.name ?: "")
    }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(FormatUtils.todayStr()) }

    // Expense scope: "individual" or "split"
    var expenseScope by remember { mutableStateOf("individual") }
    var selectedGroupId by remember(state.groups) { mutableStateOf(state.groups.firstOrNull()?.id) }
    val activeGroup = state.groups.find { it.id == selectedGroupId }
    var paidByParticipantId by remember(activeGroup) {
        mutableStateOf(
            activeGroup?.participants?.find { it.isSelf }?.id
                ?: activeGroup?.participants?.firstOrNull()?.id
        )
    }

    // Bank SMS Paste Box
    var showSmsPasteBox by remember { mutableStateOf(false) }
    var smsRawText by remember { mutableStateOf("") }

    val kindFilter = if (mode == QuickMode.INCOME) "income" else "expense"
    val tree = remember(state.categories, kindFilter) {
        state.categories.filter { it.kind == kindFilter }
    }
    val selectedAccountBalance = state.accounts.find { it.id == accountId }?.balance

    // Live Budget Impact Preview when entering an Expense
    val matchingBudgetInfo: Triple<String, Double, Double>? = remember(mode, categoryId, amount, state.budgets, state.categories) {
        if (mode != QuickMode.EXPENSE) null
        else {
            val enteredAmt = amount.toDoubleOrNull() ?: 0.0
            val catId = categoryId
            val matched = state.budgets.find { b ->
                if (catId == null) false
                else b.categoryId == catId ||
                    state.categories.find { it.id == b.categoryId }?.children?.any { ch -> ch.id == catId } == true ||
                    b.items.any { item -> item.subCategoryId == catId }
            } ?: state.budgets.firstOrNull()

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
        title = "New entry",
        sub = "Record income, individual or group split expense, transfer, or goal deposit",
        footer = {
            PocketBtn(
                text = "Cancel",
                variant = BtnVariant.GHOST,
                onClick = onClose
            )
            PocketBtn(
                text = if (mode == QuickMode.EXPENSE && expenseScope == "split") "Save & Split" else "Save entry",
                testTag = "quick_add_save_button",
                onClick = {
                    if (!isValidYmdDate(date)) {
                        viewModel.showToast("Please enter a valid date (YYYY-MM-DD)", ToastKind.ERROR)
                        return@PocketBtn
                    }
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    if (mode == QuickMode.GOAL) {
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
                        val useSplitGroup = if (mode == QuickMode.EXPENSE && expenseScope == "split") selectedGroupId else null
                        if (mode == QuickMode.EXPENSE && expenseScope == "split" && useSplitGroup == null) {
                            viewModel.showToast("Create or select a split group first", ToastKind.ERROR)
                            return@PocketBtn
                        }
                        viewModel.addTransaction(
                            type = txType,
                            amount = amt,
                            accountId = accountId,
                            toAccountId = toAccountId,
                            categoryId = categoryId,
                            personId = personId,
                            party = party,
                            note = note,
                            date = date,
                            splitGroupId = useSplitGroup,
                            splitPaidByParticipantId = paidByParticipantId,
                            onSuccess = onClose
                        )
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
            onChange = { mode = it; categoryId = null },
            options = listOf(
                SegmentOption(QuickMode.EXPENSE, "Expense"),
                SegmentOption(QuickMode.INCOME, "Income"),
                SegmentOption(QuickMode.TRANSFER, "Transfer"),
                SegmentOption(QuickMode.GOAL, "Goal deposit")
            ),
            modifier = Modifier.fillMaxWidth()
        )

        // Individual vs Split with Group toggle when mode == EXPENSE
        if (mode == QuickMode.EXPENSE) {
            PocketField(
                label = "Expense type",
                hint = if (expenseScope == "split") "Shares equally across group members" else "Personal ledger expense"
            ) {
                SegmentedControl(
                    value = expenseScope,
                    onChange = { expenseScope = it },
                    options = listOf(
                        SegmentOption("individual", "Individual Expense"),
                        SegmentOption("split", "Split with Group (${state.groups.size})")
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        PocketField(
            label = "Amount",
            hint = selectedAccountBalance?.let { "Selected account holds ${FormatUtils.money(it)}" }
        ) {
            PocketMoneyInput(
                value = amount,
                onValueChange = { amount = it },
                placeholder = "0.00"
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
            PocketField(label = if (mode == QuickMode.TRANSFER) "From account" else "Account") {
                PocketSelect(
                    value = accountId,
                    onValueChange = { accountId = it },
                    options = state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") },
                    placeholder = "Choose an account"
                )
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
                        addActionLabel = "+ Add Custom",
                        addDialogTitle = "Add Custom Category",
                        addDialogSubtitle = "Creates a new ${if (kindFilter == "income") "income" else "expense"} main category and selects it",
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
                            addActionLabel = "+ Add Custom",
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
                    capitalization = if (expenseScope == "split" && mode == QuickMode.EXPENSE) {
                        androidx.compose.ui.text.input.KeyboardCapitalization.Sentences
                    } else {
                        androidx.compose.ui.text.input.KeyboardCapitalization.Words
                    }
                )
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
                singleLine = false
            )
        }

        if (mode != QuickMode.TRANSFER && tree.isNotEmpty()) {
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
            }
        }
    }
}
