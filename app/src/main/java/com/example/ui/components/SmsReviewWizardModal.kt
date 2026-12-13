package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AccountEntity
import com.example.data.DetectedPaymentEntity
import com.example.data.ProfileMetadata
import com.example.domain.CategoryNode
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.SmsWizardWorkspaceContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatSmsTime(receivedAtMillis: Long): String {
    if (receivedAtMillis <= 0L) return ""
    return try {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(receivedAtMillis))
    } catch (_: Exception) {
        ""
    }
}

private fun smartMatchAccount(
    detected: DetectedPaymentEntity,
    accounts: List<AccountEntity>
): Pair<AccountEntity?, Boolean> {
    if (accounts.isEmpty()) return null to false
    val hintDigits = detected.accountHint.orEmpty().filter { it.isDigit() }
    if (hintDigits.length >= 3) {
        accounts.firstOrNull { acct ->
            acct.name.contains(hintDigits, ignoreCase = true) ||
                (acct.institution?.contains(hintDigits, ignoreCase = true) == true)
        }?.let { return it to true }
    }

    val rawLower = "${detected.senderOrApp} ${detected.rawMessage}".lowercase(Locale.ROOT)
    val senderTokens = detected.senderOrApp.lowercase(Locale.ROOT)
        .split(Regex("""[\s/\-]+"""))
        .filter { it.length >= 3 && it !in setOf("bank", "sms", "upi", "pay") }

    if (senderTokens.isNotEmpty()) {
        accounts.firstOrNull { acct ->
            val combined = "${acct.name} ${acct.institution.orEmpty()}".lowercase(Locale.ROOT)
            senderTokens.any { token -> combined.contains(token) }
        }?.let { return it to true }
    }

    // Match card / UPI / bank type heuristics
    if (rawLower.contains("credit card") || rawLower.contains("card")) {
        accounts.firstOrNull { it.type.equals("card", ignoreCase = true) || it.name.contains("card", ignoreCase = true) }
            ?.let { return it to true }
    }
    if (rawLower.contains("upi") || rawLower.contains("gpay") || rawLower.contains("phonepe") || rawLower.contains("paytm")) {
        accounts.firstOrNull { it.type.equals("mobile", ignoreCase = true) || it.name.contains("upi", ignoreCase = true) }
            ?.let { return it to true }
    }
    if (rawLower.contains("bank") || rawLower.contains("a/c") || rawLower.contains("acct")) {
        accounts.firstOrNull { it.type.equals("bank", ignoreCase = true) }
            ?.let { return it to true }
    }

    return accounts.first() to false
}

private fun buildDefaultSmsNote(detected: DetectedPaymentEntity): String {
    val merchant = detected.partyOrMerchant.trim()
    val sender = detected.senderOrApp.trim()
    val hint = detected.accountHint?.takeIf { it.isNotBlank() }?.let { " (••$it)" }.orEmpty()
    return when {
        merchant.isNotBlank() && sender.isNotBlank() && !merchant.equals(sender, ignoreCase = true) ->
            "$merchant · $sender$hint"
        merchant.isNotBlank() -> "$merchant$hint"
        sender.isNotBlank() -> "$sender$hint"
        else -> detected.rawMessage.take(64)
    }
}

/**
 * Reusable card for a single Pending SMS item in the review queue (Dashboard, Transactions, Notification Center).
 * Displays bank/card name, exact minor-unit amount, date/time, raw SMS snippet, and Decline / Approve & Process actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PendingSmsQueueItemCard(
    detected: DetectedPaymentEntity,
    onDecline: () -> Unit,
    onApproveAndProcess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val amountPaise = remember(detected.amount) {
        MemberExpenseReportEngine.toMinorUnits(detected.amount)
    }
    val formattedAmount = remember(amountPaise) {
        MemberExpenseReportEngine.formatMinorUnits(amountPaise)
    }
    val isIncome = detected.detectedType.equals("income", ignoreCase = true)
    val timeLabel = remember(detected.receivedAt) { formatSmsTime(detected.receivedAt) }
    val dateAndTime = remember(detected.date, timeLabel) {
        buildString {
            append(FormatUtils.shortDate(detected.date))
            if (timeLabel.isNotBlank()) append(" · $timeLabel")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.paper50)
            .border(1.dp, c.ink900.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = detected.senderOrApp.ifBlank { "Bank / Card SMS" },
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = c.ink900,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!detected.accountHint.isNullOrBlank()) {
                        PocketBadge(text = "••${detected.accountHint}", tone = BadgeTone.NEUTRAL)
                    }
                    PocketBadge(
                        text = if (isIncome) "CREDIT" else "DEBIT",
                        tone = if (isIncome) BadgeTone.GOOD else BadgeTone.BAD
                    )
                }
                Text(
                    text = buildString {
                        if (detected.partyOrMerchant.isNotBlank() &&
                            !detected.partyOrMerchant.equals(detected.senderOrApp, ignoreCase = true)
                        ) {
                            append(detected.partyOrMerchant)
                            append(" · ")
                        }
                        append(dateAndTime)
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = c.ink600,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = (if (isIncome) "+" else "-") + formattedAmount,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = if (isIncome) c.brand600 else c.coral
            )
        }

        // Raw SMS snippet box
        Text(
            text = detected.rawMessage,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = c.ink700,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.paper200.copy(alpha = 0.65f))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        )

        // Two explicit actions: Decline vs Approve & Process ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PocketBtn(
                text = "Decline",
                size = BtnSize.SM,
                variant = BtnVariant.OUTLINE,
                modifier = Modifier.weight(0.9f),
                testTag = "pending_sms_decline_${detected.id}",
                icon = {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = onDecline
            )
            PocketBtn(
                text = "Approve & Process →",
                size = BtnSize.SM,
                variant = BtnVariant.PRIMARY,
                modifier = Modifier.weight(1.45f),
                testTag = "pending_sms_approve_${detected.id}",
                onClick = onApproveAndProcess
            )
        }
    }
}

/**
 * 4-Step Guided Entry Wizard for reviewing and saving a detected bank/card SMS into any workspace.
 * Step 1: Workspace & Transaction Type
 * Step 2: Account & Category (plus optional Sub-Category)
 * Step 3: Expense Attribution (General vs Family Member / Staff, Asset & Project) — auto-skipped for Income
 * Step 4: Final Review Summary & Confirm & Save Entry
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsReviewWizardModal(
    detected: DetectedPaymentEntity?,
    state: AppUiState,
    wizardContext: SmsWizardWorkspaceContext?,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit
) {
    if (detected == null) return

    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val amountPaise = remember(detected.id, detected.amount) {
        MemberExpenseReportEngine.toMinorUnits(detected.amount)
    }
    val formattedAmount = remember(amountPaise) {
        MemberExpenseReportEngine.formatMinorUnits(amountPaise)
    }

    var currentStep by remember(detected.id) { mutableIntStateOf(1) }
    var selectedProfileId by remember(detected.id) { mutableStateOf(state.activeProfile.id) }
    var selectedType by remember(detected.id) {
        mutableStateOf(if (detected.detectedType.equals("income", ignoreCase = true)) "income" else "expense")
    }
    var selectedAccountId by remember(detected.id) { mutableStateOf<Int?>(null) }
    var autoMatchedAccountId by remember(detected.id) { mutableStateOf<Int?>(null) }
    var selectedMainCatId by remember(detected.id) { mutableStateOf<Int?>(null) }
    var selectedSubCatId by remember(detected.id) { mutableStateOf<Int?>(null) }
    var expenseForMode by remember(detected.id) { mutableStateOf("general") } // "general" or "member"
    var selectedMemberId by remember(detected.id) { mutableStateOf<Int?>(null) }
    var noteInput by remember(detected.id) { mutableStateOf(buildDefaultSmsNote(detected)) }

    // Inline "+ Add Member / + Add New" modal state for Step 3
    var addMemberOpen by remember(detected.id) { mutableStateOf(false) }
    var newMemberName by remember(detected.id) { mutableStateOf("") }
    var newMemberRel by remember(detected.id) { mutableStateOf("") }

    // Inline "+ Add New Category" modal state for Step 2 quick chip
    var addCategoryOpen by remember(detected.id) { mutableStateOf(false) }
    var newCategoryName by remember(detected.id) { mutableStateOf("") }

    val selectedProfile: ProfileMetadata = remember(state.profiles, selectedProfileId, state.activeProfile) {
        state.profiles.find { it.id == selectedProfileId } ?: state.activeProfile
    }
    val isBusinessWorkspace = remember(selectedProfile) {
        selectedProfile.isBusinessOrWorkWorkspace()
    }
    val isContextReady = wizardContext != null && wizardContext.profile.id == selectedProfileId
    val workspaceAccounts = if (isContextReady) wizardContext!!.accounts else emptyList()
    val workspaceCategories = if (isContextReady) wizardContext!!.categories else emptyList()
    val workspaceMembers = if (isContextReady) wizardContext!!.activeMembers else emptyList()

    // Ensure workspace context is loaded whenever selectedProfileId changes
    LaunchedEffect(detected.id, selectedProfileId) {
        if (wizardContext?.profile?.id != selectedProfileId) {
            viewModel.loadSmsWizardWorkspace(selectedProfileId)
        }
    }

    // Auto-match account whenever workspace accounts finish loading
    LaunchedEffect(detected.id, selectedProfileId, workspaceAccounts) {
        if (workspaceAccounts.isNotEmpty()) {
            val currentStillValid = selectedAccountId != null && workspaceAccounts.any { it.id == selectedAccountId }
            if (!currentStillValid) {
                val (matched, wasSmartMatch) = smartMatchAccount(detected, workspaceAccounts)
                selectedAccountId = matched?.id ?: workspaceAccounts.first().id
                autoMatchedAccountId = if (wasSmartMatch) matched?.id else null
            }
        }
    }

    // Filter main categories by selectedType and clear invalid selections when type/workspace switches
    val filteredMainCats: List<CategoryNode> = remember(workspaceCategories, selectedType) {
        workspaceCategories.filter { it.kind == selectedType }
    }
    LaunchedEffect(selectedProfileId, selectedType, filteredMainCats) {
        if (selectedMainCatId != null && filteredMainCats.none { it.id == selectedMainCatId }) {
            selectedMainCatId = null
            selectedSubCatId = null
        }
    }
    val selectedMainNode = remember(filteredMainCats, selectedMainCatId) {
        filteredMainCats.find { it.id == selectedMainCatId }
    }
    val subCategories = selectedMainNode?.children ?: emptyList()
    LaunchedEffect(selectedMainCatId, subCategories) {
        if (selectedSubCatId != null && subCategories.none { it.id == selectedSubCatId }) {
            selectedSubCatId = null
        }
    }
    LaunchedEffect(selectedProfileId, workspaceMembers) {
        if (selectedMemberId != null && workspaceMembers.none { it.id == selectedMemberId }) {
            selectedMemberId = workspaceMembers.firstOrNull()?.id
        }
    }

    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val stepTitle = when (currentStep) {
        1 -> "Workspace & Type"
        2 -> "Account & Category"
        3 -> if (isBusinessWorkspace) "Staff, Asset or Project" else "Who is this for?"
        else -> "Final Review & Save"
    }

    val effectiveCategoryId = selectedSubCatId ?: selectedMainCatId
    val selectedAccountObj = workspaceAccounts.find { it.id == selectedAccountId }
    val selectedSubObj = subCategories.find { it.id == selectedSubCatId }
    val selectedMemberObj = workspaceMembers.find { it.id == selectedMemberId }

    val canAdvanceFromCurrentStep = when (currentStep) {
        1 -> true
        2 -> isContextReady && selectedAccountId != null
        3 -> selectedType == "income" || expenseForMode == "general" || selectedMemberId != null
        else -> isContextReady && selectedAccountId != null
    }

    PocketModal(
        open = true,
        onClose = {
            dismissKeyboard()
            onClose()
        },
        title = "Process SMS ($formattedAmount)",
        sub = "Step $currentStep of 4 · $stepTitle",
        footer = {
            if (currentStep > 1) {
                PocketBtn(
                    text = "← Back",
                    variant = BtnVariant.GHOST,
                    testTag = "sms_wizard_back_button",
                    onClick = {
                        dismissKeyboard()
                        currentStep = if (currentStep == 4 && selectedType == "income") 2 else (currentStep - 1).coerceAtLeast(1)
                    }
                )
            } else {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    testTag = "sms_wizard_cancel_button",
                    onClick = {
                        dismissKeyboard()
                        onClose()
                    }
                )
            }

            if (currentStep < 4) {
                PocketBtn(
                    text = "Next →",
                    variant = BtnVariant.PRIMARY,
                    enabled = canAdvanceFromCurrentStep,
                    testTag = "sms_wizard_next_button",
                    onClick = {
                        dismissKeyboard()
                        if (currentStep == 2 && selectedType == "income") {
                            expenseForMode = "general"
                            selectedMemberId = null
                            currentStep = 4
                        } else {
                            currentStep = (currentStep + 1).coerceAtMost(4)
                        }
                    }
                )
            } else {
                PocketBtn(
                    text = "Confirm & Save Entry ✓",
                    variant = BtnVariant.PRIMARY,
                    enabled = isContextReady && selectedAccountId != null,
                    testTag = "sms_wizard_confirm_save_button",
                    onClick = {
                        dismissKeyboard()
                        val acctId = selectedAccountId
                        if (acctId == null) {
                            viewModel.showToast("Please select an account first", com.example.viewmodel.ToastKind.ERROR)
                            return@PocketBtn
                        }
                        val resolvedMemberId = if (selectedType == "expense" && expenseForMode == "member") {
                            selectedMemberId
                        } else {
                            null
                        }
                        viewModel.processPendingSmsTransaction(
                            detected = detected,
                            targetProfileId = selectedProfileId,
                            type = selectedType,
                            accountId = acctId,
                            categoryId = effectiveCategoryId,
                            beneficiaryMemberId = resolvedMemberId,
                            note = noteInput,
                            date = detected.date
                        )
                    }
                )
            }
        }
    ) {
        // 4-Segment Progress Indicator
        val stepLabels = listOf("Workspace", "Account", if (selectedType == "income") "Skipped" else "Who For", "Review")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sms_wizard_progress_bar"),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (stepNum in 1..4) {
                    val isSkippedIncomeStep = stepNum == 3 && selectedType == "income"
                    val isFilled = stepNum <= currentStep && !isSkippedIncomeStep
                    val barColor by animateColorAsState(
                        targetValue = when {
                            isSkippedIncomeStep -> c.ink900.copy(alpha = 0.08f)
                            isFilled -> c.brand600
                            else -> c.ink900.copy(alpha = 0.14f)
                        },
                        label = "wizard_step_bar_$stepNum"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                stepLabels.forEachIndexed { idx, label ->
                    val stepNum = idx + 1
                    val isActive = stepNum == currentStep
                    Text(
                        text = "$stepNum. $label",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 10.sp,
                        color = if (isActive) c.brand700 else c.ink600
                    )
                }
            }
        }

        // Compact SMS source banner (visible across steps for immediate reference)
        WellBox(padding = 10.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Sms,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = buildString {
                            append(detected.senderOrApp.ifBlank { "Bank SMS" })
                            if (!detected.accountHint.isNullOrBlank()) append(" ••${detected.accountHint}")
                        },
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = c.ink900,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formattedAmount,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (selectedType == "income") c.brand600 else c.coral
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = detected.rawMessage,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = c.ink600,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        when (currentStep) {
            // ------------------------------------------------------------------
            // STEP 1 OF 4 — WORKSPACE & TRANSACTION TYPE
            // ------------------------------------------------------------------
            1 -> {
                PocketField(
                    label = "Target Workspace",
                    hint = "Choose which workspace database should receive this transaction"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.profiles.forEach { prof ->
                            val isSelected = prof.id == selectedProfileId
                            val profIsBiz = prof.isBusinessOrWorkWorkspace()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (isSelected) c.brand50 else c.paper200.copy(alpha = 0.6f))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) c.brand600 else c.ink900.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(13.dp)
                                    )
                                    .clickable {
                                        dismissKeyboard()
                                        if (selectedProfileId != prof.id) {
                                            selectedProfileId = prof.id
                                            selectedAccountId = null
                                            autoMatchedAccountId = null
                                            selectedMainCatId = null
                                            selectedSubCatId = null
                                            selectedMemberId = null
                                            expenseForMode = "general"
                                            viewModel.loadSmsWizardWorkspace(prof.id)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("sms_wizard_workspace_${prof.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) c.brand600 else c.paper50),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (profIsBiz) Icons.Default.Storefront else Icons.Default.Person,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else c.brand600,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = prof.name,
                                            fontFamily = SoraFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = c.ink900
                                        )
                                        PocketBadge(
                                            text = if (profIsBiz) "Business / Work" else "Personal",
                                            tone = if (profIsBiz) BadgeTone.WARN else BadgeTone.BRAND
                                        )
                                    }
                                    Text(
                                        text = if (profIsBiz) "Staff, Assets & Projects" else "Family Members & personal budget",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.5.sp,
                                        color = c.ink600
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = c.brand600,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                PocketField(
                    label = "Transaction Type",
                    hint = "Pre-filled from SMS wording — tap to override if needed"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isExp = selectedType == "expense"
                        val isInc = !isExp
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (isExp) c.coral.copy(alpha = 0.12f) else c.paper200.copy(alpha = 0.6f))
                                .border(
                                    width = if (isExp) 1.5.dp else 1.dp,
                                    color = if (isExp) c.coral else c.ink900.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(13.dp)
                                )
                                .clickable {
                                    dismissKeyboard()
                                    selectedType = "expense"
                                }
                                .padding(12.dp)
                                .testTag("sms_wizard_type_expense"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SouthEast,
                                    contentDescription = null,
                                    tint = if (isExp) c.coral else c.ink600,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Expense (Debit)",
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = if (isExp) c.coral else c.ink900
                                )
                            }
                            Text(
                                text = "Money spent or paid out",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (isInc) c.brand50 else c.paper200.copy(alpha = 0.6f))
                                .border(
                                    width = if (isInc) 1.5.dp else 1.dp,
                                    color = if (isInc) c.brand600 else c.ink900.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(13.dp)
                                )
                                .clickable {
                                    dismissKeyboard()
                                    selectedType = "income"
                                }
                                .padding(12.dp)
                                .testTag("sms_wizard_type_income"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NorthEast,
                                    contentDescription = null,
                                    tint = if (isInc) c.brand700 else c.ink600,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Income (Credit)",
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = if (isInc) c.brand700 else c.ink900
                                )
                            }
                            Text(
                                text = "Money received or refund",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }
                    }
                }
            }

            // ------------------------------------------------------------------
            // STEP 2 OF 4 — ACCOUNT & CATEGORY
            // ------------------------------------------------------------------
            2 -> {
                if (!isContextReady) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = c.brand600)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Loading ${selectedProfile.name} accounts & categories...",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.5.sp,
                            color = c.ink700
                        )
                    }
                } else {
                    val isAutoMatched = autoMatchedAccountId != null && selectedAccountId == autoMatchedAccountId
                    PocketField(
                        label = if (selectedType == "income") "Receive Into Account" else "Paid By / Source Account",
                        hint = if (isAutoMatched) {
                            "Auto-matched to detected bank/card in ${selectedProfile.name}"
                        } else {
                            "Choose the account in ${selectedProfile.name} whose balance will update"
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isAutoMatched) {
                                PocketBadge(text = "Auto-matched from SMS", tone = BadgeTone.GOOD)
                            }
                            PocketSelect(
                                value = selectedAccountId,
                                onValueChange = { selectedAccountId = it },
                                options = workspaceAccounts.map { acct ->
                                    val label = if (!acct.institution.isNullOrBlank()) {
                                        "${acct.name} (${acct.institution})"
                                    } else {
                                        acct.name
                                    }
                                    SelectOption<Int?>(acct.id, label)
                                },
                                placeholder = "Select account",
                                modifier = Modifier.testTag("sms_wizard_account_select")
                            )
                        }
                    }

                    PocketField(
                        label = "Category",
                        hint = "Select or add a ${if (selectedType == "income") "income" else "expense"} category in ${selectedProfile.name}"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CustomizableDropdownField(
                                value = selectedMainCatId,
                                onValueChange = { newMainId ->
                                    selectedMainCatId = newMainId
                                    selectedSubCatId = null
                                },
                                options = listOf(SelectOption<Int?>(null, "Uncategorized")) +
                                    filteredMainCats.map { cat -> SelectOption<Int?>(cat.id, cat.name) },
                                placeholder = "Select category",
                                addActionLabel = "+ Add New Category",
                                addDialogTitle = "Add New Category",
                                addDialogSubtitle = "Saved to ${selectedProfile.name} (${if (selectedType == "income") "Income" else "Expense"}) and selected immediately",
                                addInputLabel = "Category Name",
                                addInputPlaceholder = if (selectedType == "income") "e.g. Freelance, Bonus" else "e.g. Pet Care, Fuel, Supplies",
                                onAddCustom = { catName, _ ->
                                    viewModel.addCategoryForSmsWizardWorkspace(
                                        profileId = selectedProfileId,
                                        name = catName,
                                        kind = selectedType,
                                        parentId = null
                                    ) { newCatId ->
                                        selectedMainCatId = newCatId
                                        selectedSubCatId = null
                                    }
                                },
                                testTag = "sms_wizard_category_select"
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                filteredMainCats.take(6).forEach { cat ->
                                    val isPicked = selectedMainCatId == cat.id
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (isPicked) c.brand600 else c.paper200)
                                            .border(
                                                1.dp,
                                                if (isPicked) c.brand600 else c.ink900.copy(alpha = 0.08f),
                                                RoundedCornerShape(999.dp)
                                            )
                                            .clickable {
                                                dismissKeyboard()
                                                selectedMainCatId = cat.id
                                                selectedSubCatId = null
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = cat.name,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.sp,
                                            color = if (isPicked) Color.White else c.ink800
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(c.brand50)
                                        .border(1.dp, c.brand600.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                        .clickable {
                                            dismissKeyboard()
                                            newCategoryName = ""
                                            addCategoryOpen = true
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                        .testTag("sms_wizard_add_new_category_chip")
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

                    if (selectedMainNode != null) {
                        PocketField(
                            label = "Sub-Category (Optional)",
                            hint = "Refine under ${selectedMainNode.name}"
                        ) {
                            CustomizableDropdownField(
                                value = selectedSubCatId,
                                onValueChange = { selectedSubCatId = it },
                                options = listOf(SelectOption<Int?>(null, "None (use ${selectedMainNode.name})")) +
                                    subCategories.map { sub -> SelectOption<Int?>(sub.id, sub.name) },
                                placeholder = "Optional sub-category",
                                addActionLabel = "+ Add New Sub-category",
                                addDialogTitle = "Add Sub-category",
                                addDialogSubtitle = "Added under '${selectedMainNode.name}' in ${selectedProfile.name}",
                                addInputLabel = "Sub-category Name",
                                addInputPlaceholder = "e.g. Coffee, Metro Pass",
                                onAddCustom = { subName, _ ->
                                    viewModel.addCategoryForSmsWizardWorkspace(
                                        profileId = selectedProfileId,
                                        name = subName,
                                        kind = selectedType,
                                        parentId = selectedMainNode.id
                                    ) { newSubId ->
                                        selectedSubCatId = newSubId
                                    }
                                },
                                testTag = "sms_wizard_subcategory_select"
                            )
                        }
                    }
                }
            }

            // ------------------------------------------------------------------
            // STEP 3 OF 4 — EXPENSE ATTRIBUTION ("WHO IS THIS FOR?")
            // ------------------------------------------------------------------
            3 -> {
                val specificTitle = if (isBusinessWorkspace) {
                    "Specific Person / Asset / Project"
                } else {
                    "Member-specific"
                }
                val specificSub = if (isBusinessWorkspace) {
                    "Tag to a staff member, vehicle, machine, or project"
                } else {
                    "Tag to a family member for member-wise reports"
                }

                PocketField(
                    label = "Who is this expense for?",
                    hint = "Adapts to ${selectedProfile.name} (${if (isBusinessWorkspace) "Business / Work" else "Personal"})"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isGeneral = expenseForMode == "general"
                        val isSpecific = !isGeneral
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (isGeneral) c.brand50 else c.paper200.copy(alpha = 0.6f))
                                .border(
                                    width = if (isGeneral) 1.5.dp else 1.dp,
                                    color = if (isGeneral) c.brand600 else c.ink900.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(13.dp)
                                )
                                .clickable {
                                    dismissKeyboard()
                                    expenseForMode = "general"
                                    selectedMemberId = null
                                }
                                .padding(12.dp)
                                .testTag("sms_wizard_attr_general"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "General Expense",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (isGeneral) c.brand700 else c.ink900
                            )
                            Text(
                                text = "Shared household or general overhead",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (isSpecific) c.brand50 else c.paper200.copy(alpha = 0.6f))
                                .border(
                                    width = if (isSpecific) 1.5.dp else 1.dp,
                                    color = if (isSpecific) c.brand600 else c.ink900.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(13.dp)
                                )
                                .clickable {
                                    dismissKeyboard()
                                    expenseForMode = "member"
                                    if (selectedMemberId == null) {
                                        selectedMemberId = workspaceMembers.firstOrNull()?.id
                                    }
                                }
                                .padding(12.dp)
                                .testTag("sms_wizard_attr_specific"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = specificTitle,
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (isSpecific) c.brand700 else c.ink900
                            )
                            Text(
                                text = specificSub,
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }
                    }
                }

                if (expenseForMode == "member") {
                    WellBox(padding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBusinessWorkspace) "Select Staff / Asset / Project" else "Select Family Member",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = c.ink900
                            )
                            PocketBtn(
                                text = if (isBusinessWorkspace) "+ Add New" else "+ Add Member",
                                size = BtnSize.XS,
                                variant = BtnVariant.OUTLINE,
                                testTag = "sms_wizard_add_member_button",
                                onClick = {
                                    dismissKeyboard()
                                    newMemberName = ""
                                    newMemberRel = ""
                                    addMemberOpen = true
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (workspaceMembers.isEmpty()) {
                            Text(
                                text = if (isBusinessWorkspace) {
                                    "No staff, assets, or projects added in ${selectedProfile.name} yet. Tap '+ Add New' above."
                                } else {
                                    "No active family members in ${selectedProfile.name}. Tap '+ Add Member' above."
                                },
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink600
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                workspaceMembers.forEach { member ->
                                    val isChosen = selectedMemberId == member.id
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(if (isChosen) c.brand600 else c.paper50)
                                            .border(
                                                width = if (isChosen) 1.5.dp else 1.dp,
                                                color = if (isChosen) c.brand600 else c.ink900.copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(11.dp)
                                            )
                                            .clickable {
                                                dismissKeyboard()
                                                selectedMemberId = member.id
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("sms_wizard_member_${member.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isChosen) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = member.name,
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = if (isChosen) Color.White else c.ink900
                                            )
                                            if (member.relationship.isNotBlank() &&
                                                !member.relationship.equals(member.name, ignoreCase = true)
                                            ) {
                                                Text(
                                                    text = member.relationship,
                                                    fontFamily = PlusJakartaFontFamily,
                                                    fontSize = 10.sp,
                                                    color = if (isChosen) Color.White.copy(alpha = 0.85f) else c.ink600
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

            // ------------------------------------------------------------------
            // STEP 4 OF 4 — FINAL REVIEW & SAVE
            // ------------------------------------------------------------------
            else -> {
                val categoryDisplay = when {
                    selectedMainNode != null && selectedSubObj != null -> "${selectedMainNode.name} → ${selectedSubObj.name}"
                    selectedMainNode != null -> selectedMainNode.name
                    else -> "Uncategorized"
                }
                val expenseForDisplay = when {
                    selectedType == "income" -> "Income (N/A)"
                    expenseForMode == "member" && selectedMemberObj != null -> {
                        if (selectedMemberObj.relationship.isNotBlank() &&
                            !selectedMemberObj.relationship.equals(selectedMemberObj.name, ignoreCase = true)
                        ) {
                            "${selectedMemberObj.name} (${selectedMemberObj.relationship})"
                        } else {
                            selectedMemberObj.name
                        }
                    }
                    else -> "General Expense"
                }

                // Review Summary Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(15.dp))
                        .background(c.brand50.copy(alpha = 0.55f))
                        .border(1.dp, c.brand600.copy(alpha = 0.25f), RoundedCornerShape(15.dp))
                        .padding(14.dp)
                        .testTag("sms_wizard_review_summary_card"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "REVIEW SUMMARY",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 1.sp,
                                color = c.brand700
                            )
                            Text(
                                text = (if (selectedType == "income") "+" else "-") + formattedAmount,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                color = if (selectedType == "income") c.brand700 else c.coral
                            )
                        }
                        PocketBadge(
                            text = if (selectedType == "income") "INCOME" else "EXPENSE",
                            tone = if (selectedType == "income") BadgeTone.GOOD else BadgeTone.BAD
                        )
                    }

                    HorizontalDivider(color = c.brand600.copy(alpha = 0.16f))

                    WizardSummaryRow(
                        label = "Workspace",
                        value = "${selectedProfile.name} (${if (isBusinessWorkspace) "Business / Work" else "Personal"})"
                    )
                    WizardSummaryRow(
                        label = if (selectedType == "income") "Receive Into" else "Account",
                        value = selectedAccountObj?.name ?: "Not selected"
                    )
                    WizardSummaryRow(
                        label = "Category",
                        value = categoryDisplay
                    )
                    if (selectedType == "expense") {
                        WizardSummaryRow(
                            label = "Expense For",
                            value = expenseForDisplay
                        )
                    }
                    WizardSummaryRow(
                        label = "Date",
                        value = FormatUtils.formatDate(detected.date)
                    )
                }

                PocketField(
                    label = "Note / Description",
                    hint = "Pre-filled from parsed merchant & bank SMS — edit freely before saving"
                ) {
                    PocketInput(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        placeholder = "Merchant or description",
                        capitalization = KeyboardCapitalization.Sentences,
                        modifier = Modifier.testTag("sms_wizard_note_input")
                    )
                }
            }
        }
    }

    // Inline "+ Add Member" / "+ Add New" modal for Step 3
    PocketModal(
        open = addMemberOpen,
        onClose = { addMemberOpen = false },
        title = if (isBusinessWorkspace) "Add Staff / Asset / Project" else "Add Family Member",
        sub = "Saved to ${selectedProfile.name} and selected for this SMS transaction",
        footer = {
            PocketBtn(
                text = "Cancel",
                variant = BtnVariant.GHOST,
                onClick = { addMemberOpen = false }
            )
            PocketBtn(
                text = "Save & Select",
                variant = BtnVariant.PRIMARY,
                enabled = newMemberName.trim().isNotBlank(),
                onClick = {
                    val clean = newMemberName.trim()
                    if (clean.isNotBlank()) {
                        viewModel.addMemberForSmsWizardWorkspace(
                            profileId = selectedProfileId,
                            name = clean,
                            relationship = newMemberRel.trim().ifBlank { "Other" }
                        ) { createdId ->
                            selectedMemberId = createdId
                            expenseForMode = "member"
                        }
                        addMemberOpen = false
                    }
                }
            )
        }
    ) {
        PocketField(label = if (isBusinessWorkspace) "Name" else "Member Name") {
            PocketInput(
                value = newMemberName,
                onValueChange = { newMemberName = it },
                placeholder = if (isBusinessWorkspace) "e.g. Rajesh (Driver), Truck WB-04, Site A" else "e.g. Wife, Father, Aarav",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            )
        }
        PocketField(label = if (isBusinessWorkspace) "Type (optional)" else "Relationship (optional)") {
            PocketInput(
                value = newMemberRel,
                onValueChange = { newMemberRel = it },
                placeholder = if (isBusinessWorkspace) "e.g. Staff / Employee, Vehicle, Machine, Project" else "e.g. Wife, Son, Father, Mother, Other",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            )
        }
    }

    PocketModal(
        open = addCategoryOpen,
        onClose = { addCategoryOpen = false },
        title = "Add New Category",
        sub = "Saved to ${selectedProfile.name} (${if (selectedType == "income") "Income" else "Expense"}) and selected immediately",
        footer = {
            PocketBtn(
                text = "Cancel",
                variant = BtnVariant.GHOST,
                onClick = { addCategoryOpen = false }
            )
            PocketBtn(
                text = "Save & Select",
                variant = BtnVariant.PRIMARY,
                enabled = newCategoryName.trim().isNotBlank(),
                testTag = "sms_wizard_add_category_save_btn",
                onClick = {
                    val clean = newCategoryName.trim()
                    if (clean.isNotBlank()) {
                        viewModel.addCategoryForSmsWizardWorkspace(
                            profileId = selectedProfileId,
                            name = clean,
                            kind = selectedType,
                            parentId = null
                        ) { newCatId ->
                            selectedMainCatId = newCatId
                            selectedSubCatId = null
                        }
                        addCategoryOpen = false
                    }
                }
            )
        }
    ) {
        PocketField(label = "Category Name") {
            PocketInput(
                value = newCategoryName,
                onValueChange = { newCategoryName = it },
                placeholder = if (selectedType == "income") "e.g. Freelance, Bonus" else "e.g. Pet Care, Fuel, Supplies",
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            )
        }
    }
}

@Composable
private fun WizardSummaryRow(
    label: String,
    value: String
) {
    val c = PocketTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.sp,
            color = c.ink600
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
            color = c.ink900
        )
    }
}
