package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.CustomDropdownKeys
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.GoalDetail
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.formatBudgetPaiseForInput
import com.example.viewmodel.parseBudgetTemplateAmountPaise
import kotlin.math.roundToInt

val MULTI_GOAL_COLORS = listOf(
    "#b45309", "#0b6b54", "#7c3aed", "#0e7490", "#be123c", "#1d4ed8", "#e2574c"
)

val MULTI_GOAL_ICONS = listOf(
    "target", "laptop", "gift", "bike", "shield-check", "home", "graduation-cap", "car"
)

fun goalIconVector(iconKey: String): ImageVector = when (iconKey.lowercase()) {
    "laptop" -> Icons.Default.Laptop
    "gift" -> Icons.Default.CardGiftcard
    "bike" -> Icons.Default.TwoWheeler
    "shield-check" -> Icons.Default.Shield
    "home" -> Icons.Default.Home
    "graduation-cap" -> Icons.Default.School
    "car" -> Icons.Default.DirectionsCar
    else -> Icons.Default.TrackChanges
}

fun goalIconLabelRes(iconKey: String): Int = when (iconKey.lowercase()) {
    "laptop" -> R.string.goal_icon_laptop
    "gift" -> R.string.goal_icon_gift
    "bike" -> R.string.goal_icon_bike
    "shield-check" -> R.string.goal_icon_shield
    "home" -> R.string.goal_icon_home
    "graduation-cap" -> R.string.goal_icon_edu
    "car" -> R.string.goal_icon_car
    else -> R.string.goal_icon_target
}

@Composable
fun goalAccentForStatus(status: String, isCompleted: Boolean): Color {
    val c = PocketTheme.colors
    return when {
        status == "achieved" || isCompleted -> if (c.isDark) c.mint else c.brand600
        status == "paused" -> if (c.isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
        else -> if (c.isDark) Color(0xFFF2B455) else Color(0xFFD97706)
    }
}

/**
 * Compact Compose Canvas circular progress ring used on Savings Goal cards.
 * Uses warm amber/gold for Active, mint/emerald for Achieved, and muted slate for Paused.
 */
@Composable
fun GoalCanvasProgressRing(
    progressPercent: Double,
    ringColor: Color,
    centerLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp,
    strokeWidth: Dp = 7.dp
) {
    val c = PocketTheme.colors
    val clamped = progressPercent.coerceIn(0.0, 100.0)
    val sweepAngle = ((clamped / 100.0) * 360.0).toFloat()
    val trackColor = if (c.isDark) Color.White.copy(alpha = 0.10f) else c.ink900.copy(alpha = 0.08f)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (sweepAngle > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${FormatUtils.bn(clamped.roundToInt())}%",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = c.ink900,
                maxLines = 1
            )
            Text(
                text = centerLabel,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 8.5.sp,
                color = c.ink600,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GoalDiscardDialog(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = {
            Text(
                text = stringResource(R.string.goal_discard_title),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = stringResource(R.string.goal_discard_message),
                fontFamily = PlusJakartaFontFamily
            )
        },
        confirmButton = {
            TextButton(onClick = onDiscard) {
                Text(
                    text = stringResource(R.string.goal_discard_confirm),
                    color = PocketTheme.colors.coral,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) {
                Text(text = stringResource(R.string.goal_discard_keep))
            }
        }
    )
}

/**
 * Non-swipe-dismissible bottom sheet for editing an existing Savings Goal.
 * Features a sticky bottom footer with navigationBarsPadding() + imePadding()
 * and an unsaved-changes discard guard.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditGoalSheet(
    goal: GoalDetail,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit,
    onSave: (
        name: String,
        targetAmountPaise: Long,
        deadline: String?,
        color: String,
        icon: String,
        fulfillmentPlan: String,
        note: String?
    ) -> Unit,
    onValidationError: (String) -> Unit
) {
    val c = PocketTheme.colors
    val initialTargetText = remember(goal.id, goal.targetAmount) {
        formatBudgetPaiseForInput(FinanceEngine.toPaise(goal.targetAmount))
    }
    val initialDeadline = goal.deadline ?: ""
    val initialNote = goal.note ?: ""

    var name by remember(goal.id) { mutableStateOf(goal.name) }
    var targetText by remember(goal.id) { mutableStateOf(initialTargetText) }
    var deadline by remember(goal.id) { mutableStateOf(initialDeadline) }
    var color by remember(goal.id) { mutableStateOf(goal.color) }
    var icon by remember(goal.id) { mutableStateOf(goal.icon) }
    var fulfillmentPlan by remember(goal.id) { mutableStateOf(goal.fulfillmentPlan) }
    var note by remember(goal.id) { mutableStateOf(initialNote) }
    var showDiscard by remember { mutableStateOf(false) }

    val errNameTarget = stringResource(R.string.goal_err_name_target)
    val errDeadline = stringResource(R.string.goal_err_invalid_deadline)

    val hasChanges by remember(
        name, targetText, deadline, color, icon, fulfillmentPlan, note, goal
    ) {
        derivedStateOf {
            name != goal.name ||
                targetText != initialTargetText ||
                deadline != initialDeadline ||
                color != goal.color ||
                icon != goal.icon ||
                fulfillmentPlan != goal.fulfillmentPlan ||
                note != initialNote
        }
    }

    fun requestClose() {
        if (hasChanges) showDiscard = true else onClose()
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )

    BackHandler { requestClose() }

    ModalBottomSheet(
        onDismissRequest = { requestClose() },
        sheetState = sheetState,
        dragHandle = null,
        containerColor = c.paper50,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.goal_edit_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = c.ink900
                    )
                    Text(
                        text = stringResource(R.string.goal_edit_subtitle),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = c.ink600
                    )
                }
                IconButton(
                    onClick = { requestClose() },
                    modifier = Modifier.testTag("goal_edit_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.goal_edit_cancel_cta),
                        tint = c.ink700,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            // Scrollable Form Body
            Column(
                modifier = Modifier
                    .weight(1f, fill = true)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PocketField(label = stringResource(R.string.goal_edit_name_label), modifier = Modifier.weight(1f)) {
                        PocketInput(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = stringResource(R.string.goal_edit_name_placeholder),
                            capitalization = KeyboardCapitalization.Words,
                            modifier = Modifier.testTag("goal_edit_name_input")
                        )
                    }
                    PocketField(label = stringResource(R.string.goal_edit_target_label), modifier = Modifier.weight(1f)) {
                        PocketMoneyInput(
                            value = targetText,
                            onValueChange = { targetText = it },
                            placeholder = "",
                            modifier = Modifier.testTag("goal_edit_target_input")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PocketField(label = stringResource(R.string.goal_edit_deadline_label), modifier = Modifier.weight(1f)) {
                        PocketDateInput(
                            value = deadline,
                            onValueChange = { deadline = it }
                        )
                    }
                    PocketField(label = stringResource(R.string.goal_edit_plan_label), modifier = Modifier.weight(1f)) {
                        val (planOptions, customPlans) = buildStringDropdownOptions(
                            standard = FormatUtils.FULFILLMENT_LABEL.toList(),
                            customValues = state.settings.customDropdownOptions[CustomDropdownKeys.GOAL_FULFILLMENT].orEmpty(),
                            currentValue = fulfillmentPlan,
                            labelResolver = FormatUtils::fulfillmentLabel
                        )
                        CustomizableDropdownField(
                            value = fulfillmentPlan,
                            onValueChange = { fulfillmentPlan = it },
                            options = planOptions,
                            customValues = customPlans,
                            onDeleteCustomOption = { removed ->
                                viewModel.removeCustomDropdownOption(CustomDropdownKeys.GOAL_FULFILLMENT, removed)
                                if (fulfillmentPlan.equals(removed, ignoreCase = true)) {
                                    fulfillmentPlan = "goal_spend"
                                }
                            },
                            addActionLabel = "+ Add Custom",
                            addDialogTitle = "Add Fulfillment Plan",
                            addDialogSubtitle = "Customize what happens when this goal is achieved",
                            addInputLabel = "Fulfillment Plan",
                            addInputPlaceholder = "e.g. Reinvest in FD, Gift to Family",
                            onAddCustom = { label, _ ->
                                viewModel.addCustomDropdownOption(CustomDropdownKeys.GOAL_FULFILLMENT, label)?.let { created ->
                                    fulfillmentPlan = created
                                }
                            },
                            testTag = "goal_edit_fulfillment_dropdown"
                        )
                    }
                }

                PocketField(label = stringResource(R.string.goal_edit_icon_label)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MULTI_GOAL_ICONS.forEach { key ->
                            val selected = icon == key
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) parseHexColor(color).copy(alpha = 0.2f) else c.paper100)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) parseHexColor(color) else c.ink900.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { icon = key },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = goalIconVector(key),
                                    contentDescription = stringResource(goalIconLabelRes(key)),
                                    tint = if (selected) parseHexColor(color) else c.ink700,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                PocketField(label = stringResource(R.string.goal_edit_color_label)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MULTI_GOAL_COLORS.forEach { hex ->
                            val selected = color.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(parseHexColor(hex))
                                    .border(
                                        width = if (selected) 2.dp else 0.dp,
                                        color = c.ink900,
                                        shape = RoundedCornerShape(9.dp)
                                    )
                                    .clickable { color = hex }
                            )
                        }
                    }
                }

                PocketField(label = stringResource(R.string.goal_edit_note_label)) {
                    PocketInput(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = stringResource(R.string.goal_edit_note_placeholder),
                        modifier = Modifier.testTag("goal_edit_note_input")
                    )
                }
            }

            // Sticky Footer
            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.paper50)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PocketBtn(
                    text = stringResource(R.string.goal_edit_cancel_cta),
                    variant = BtnVariant.GHOST,
                    onClick = { requestClose() },
                    modifier = Modifier.weight(0.8f),
                    testTag = "goal_edit_cancel_button"
                )
                PocketBtn(
                    text = stringResource(R.string.goal_edit_save_cta),
                    onClick = {
                        val parsedPaise = parseBudgetTemplateAmountPaise(targetText)
                        if (name.trim().isBlank() || parsedPaise == null || parsedPaise <= 0L) {
                            onValidationError(errNameTarget)
                            return@PocketBtn
                        }
                        if (deadline.isNotBlank() && !isValidYmdDate(deadline)) {
                            onValidationError(errDeadline)
                            return@PocketBtn
                        }
                        onSave(name, parsedPaise, deadline, color, icon, fulfillmentPlan, note)
                    },
                    modifier = Modifier.weight(1.2f),
                    testTag = "goal_edit_save_button"
                )
            }
        }
    }

    if (showDiscard) {
        GoalDiscardDialog(
            onDiscard = {
                showDiscard = false
                onClose()
            },
            onKeepEditing = { showDiscard = false }
        )
    }
}

/**
 * Non-swipe-dismissible bottom sheet to atomically move reserved funds between two goals
 * without touching bank account balances.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalTransferSheet(
    sourceGoal: GoalDetail,
    allGoals: List<GoalDetail>,
    onClose: () -> Unit,
    onConfirm: (targetGoalId: Int, amountPaise: Long, note: String?) -> Unit,
    onValidationError: (String) -> Unit
) {
    val c = PocketTheme.colors
    val destOptions = remember(allGoals, sourceGoal.id) {
        allGoals.filter { it.id != sourceGoal.id }
    }
    var destGoalId by remember(sourceGoal.id, destOptions) {
        mutableStateOf(destOptions.firstOrNull()?.id)
    }
    var amountText by remember(sourceGoal.id) { mutableStateOf("") }
    var note by remember(sourceGoal.id) { mutableStateOf("") }
    var showDiscard by remember { mutableStateOf(false) }

    val sourceAvailablePaise = remember(sourceGoal.saved) { FinanceEngine.toPaise(sourceGoal.saved).coerceAtLeast(0L) }
    val parsedPaise = parseBudgetTemplateAmountPaise(amountText)
    val errDest = stringResource(R.string.goal_err_transfer_dest)
    val errAmount = stringResource(R.string.goal_err_transfer_amount)
    val errExceed = stringResource(
        R.string.goal_err_transfer_exceeds,
        FormatUtils.money(FinanceEngine.fromPaise(sourceAvailablePaise))
    )

    val hasChanges = amountText.isNotBlank() || note.isNotBlank()
    fun requestClose() {
        if (hasChanges) showDiscard = true else onClose()
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )

    BackHandler { requestClose() }

    ModalBottomSheet(
        onDismissRequest = { requestClose() },
        sheetState = sheetState,
        dragHandle = null,
        containerColor = c.paper50,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.goal_transfer_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = c.ink900
                    )
                    Text(
                        text = stringResource(
                            R.string.goal_transfer_subtitle,
                            sourceGoal.name,
                            FormatUtils.money(FinanceEngine.fromPaise(sourceAvailablePaise))
                        ),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = c.ink600
                    )
                }
                IconButton(
                    onClick = { requestClose() },
                    modifier = Modifier.testTag("goal_transfer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.goal_edit_cancel_cta),
                        tint = c.ink700,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.goal_transfer_helper),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = c.ink600
                )

                PocketField(label = stringResource(R.string.goal_transfer_dest_label)) {
                    PocketSelect(
                        value = destGoalId,
                        onValueChange = { destGoalId = it },
                        options = destOptions.map {
                            SelectOption<Int?>(it.id, "${it.name} — ${FormatUtils.money(it.saved)}")
                        }
                    )
                }

                PocketField(label = stringResource(R.string.goal_transfer_amount_label)) {
                    PocketMoneyInput(
                        value = amountText,
                        onValueChange = { amountText = it },
                        placeholder = "",
                        modifier = Modifier.testTag("goal_transfer_amount_input")
                    )
                }

                PocketField(label = stringResource(R.string.goal_transfer_note_label)) {
                    PocketInput(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = stringResource(R.string.goal_transfer_note_placeholder),
                        modifier = Modifier.testTag("goal_transfer_note_input")
                    )
                }

                val targetGoal = destOptions.find { it.id == destGoalId }
                if (parsedPaise != null && parsedPaise > 0L && targetGoal != null) {
                    val exceeds = parsedPaise > sourceAvailablePaise
                    val targetSavedPaise = FinanceEngine.toPaise(targetGoal.saved)
                    val srcAfter = (sourceAvailablePaise - parsedPaise).coerceAtLeast(0L)
                    val dstAfter = targetSavedPaise + parsedPaise
                    WellBox(padding = 12.dp) {
                        Text(
                            text = stringResource(R.string.goal_transfer_preview_title),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.ink600
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (exceeds) {
                            Text(
                                text = stringResource(R.string.goal_transfer_preview_err_exceed),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.coral
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.goal_transfer_preview_source, sourceGoal.name),
                                        fontSize = 11.sp,
                                        color = c.ink600
                                    )
                                    Text(
                                        text = FormatUtils.money(FinanceEngine.fromPaise(srcAfter)),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.ink900,
                                        fontFamily = SpaceGroteskFontFamily
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = stringResource(R.string.goal_transfer_preview_dest, targetGoal.name),
                                        fontSize = 11.sp,
                                        color = c.ink600
                                    )
                                    Text(
                                        text = FormatUtils.money(FinanceEngine.fromPaise(dstAfter)),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (c.isDark) c.mint else c.brand600,
                                        fontFamily = SpaceGroteskFontFamily
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.paper50)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PocketBtn(
                    text = stringResource(R.string.goal_edit_cancel_cta),
                    variant = BtnVariant.GHOST,
                    onClick = { requestClose() },
                    modifier = Modifier.weight(0.8f),
                    testTag = "goal_transfer_cancel_button"
                )
                PocketBtn(
                    text = stringResource(R.string.goal_transfer_confirm_cta),
                    onClick = {
                        val dest = destGoalId
                        if (dest == null || dest == sourceGoal.id) {
                            onValidationError(errDest)
                            return@PocketBtn
                        }
                        if (parsedPaise == null || parsedPaise <= 0L) {
                            onValidationError(errAmount)
                            return@PocketBtn
                        }
                        if (parsedPaise > sourceAvailablePaise) {
                            onValidationError(errExceed)
                            return@PocketBtn
                        }
                        onConfirm(dest, parsedPaise, note)
                    },
                    modifier = Modifier.weight(1.2f),
                    testTag = "goal_transfer_confirm_button"
                )
            }
        }
    }

    if (showDiscard) {
        GoalDiscardDialog(
            onDiscard = {
                showDiscard = false
                onClose()
            },
            onKeepEditing = { showDiscard = false }
        )
    }
}

/**
 * Non-swipe-dismissible bottom sheet for Add Money / Withdraw / Spend goal entries.
 * Uses blank decimal input, sticky footer with navigationBarsPadding() + imePadding(),
 * and unsaved-changes discard protection.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalTxnSheet(
    goal: GoalDetail,
    initialMode: String,
    state: AppUiState,
    onClose: () -> Unit,
    onConfirm: (mode: String, amount: Double, accountId: Int?, note: String) -> Unit
) {
    val c = PocketTheme.colors
    var mode by remember(goal.id, initialMode) { mutableStateOf(initialMode) }
    var amountText by remember(goal.id, initialMode) { mutableStateOf("") }
    var accountId by remember(goal.id, initialMode) { mutableStateOf(state.accounts.firstOrNull()?.id) }
    var note by remember(goal.id, initialMode) { mutableStateOf("") }
    var showDiscard by remember { mutableStateOf(false) }

    val hasChanges = amountText.isNotBlank() || note.isNotBlank()
    fun requestClose() {
        if (hasChanges) showDiscard = true else onClose()
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )

    BackHandler { requestClose() }

    ModalBottomSheet(
        onDismissRequest = { requestClose() },
        sheetState = sheetState,
        dragHandle = null,
        containerColor = c.paper50,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.goal_txn_sheet_title, goal.name),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = c.ink900
                    )
                    Text(
                        text = stringResource(
                            R.string.goal_txn_sheet_sub,
                            FormatUtils.money(goal.saved),
                            FormatUtils.money(goal.remaining)
                        ),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = c.ink600
                    )
                }
                IconButton(onClick = { requestClose() }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.goal_edit_cancel_cta),
                        tint = c.ink700,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SegmentedControl(
                    value = mode,
                    onChange = { mode = it },
                    options = listOf(
                        SegmentOption("deposit", stringResource(R.string.goal_txn_mode_deposit)),
                        SegmentOption("withdraw", stringResource(R.string.goal_txn_mode_withdraw)),
                        SegmentOption("spend", stringResource(R.string.goal_txn_mode_spend))
                    )
                )
                PocketField(label = "Amount") {
                    PocketMoneyInput(
                        value = amountText,
                        onValueChange = { amountText = it },
                        placeholder = "",
                        modifier = Modifier.testTag("goal_txn_amount_input")
                    )
                }
                if (mode != "spend") {
                    PocketField(
                        label = if (mode == "deposit") "Deposit from which account" else "Which account receives the money"
                    ) {
                        PocketSelect(
                            value = accountId,
                            onValueChange = { accountId = it },
                            options = state.accounts.map {
                                SelectOption<Int?>(it.id, "${it.name} — ${FormatUtils.money(it.balance)}")
                            }
                        )
                    }
                }
                PocketField(label = "Note") {
                    PocketInput(value = note, onValueChange = { note = it }, placeholder = "Reason...")
                }

                val parsedPaise = parseBudgetTemplateAmountPaise(amountText)
                if (parsedPaise != null && parsedPaise > 0L) {
                    val savedPaise = FinanceEngine.toPaise(goal.saved)
                    val nextSavedPaise = if (mode == "deposit") savedPaise + parsedPaise else (savedPaise - parsedPaise).coerceAtLeast(0L)
                    val previewAcc = state.accounts.find { it.id == accountId }
                    WellBox(padding = 12.dp) {
                        Text("LIVE PREVIEW", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = c.ink600)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Saved after entry", fontSize = 11.sp, color = c.ink600)
                                Text(
                                    text = FormatUtils.money(FinanceEngine.fromPaise(nextSavedPaise)),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (c.isDark) c.mint else c.brand600,
                                    fontFamily = SpaceGroteskFontFamily
                                )
                            }
                            if (mode != "spend" && previewAcc != null) {
                                val accPaise = FinanceEngine.toPaise(previewAcc.balance)
                                val nextAccPaise = if (mode == "deposit") accPaise - parsedPaise else accPaise + parsedPaise
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${previewAcc.name} after", fontSize = 11.sp, color = c.ink600)
                                    Text(
                                        text = FormatUtils.money(FinanceEngine.fromPaise(nextAccPaise)),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.ink900,
                                        fontFamily = SpaceGroteskFontFamily
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.paper50)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PocketBtn(
                    text = stringResource(R.string.goal_edit_cancel_cta),
                    variant = BtnVariant.GHOST,
                    onClick = { requestClose() },
                    modifier = Modifier.weight(0.8f)
                )
                PocketBtn(
                    text = stringResource(R.string.goal_txn_confirm_cta),
                    onClick = {
                        val amt = parseBudgetTemplateAmountPaise(amountText)?.let { FinanceEngine.fromPaise(it) } ?: 0.0
                        onConfirm(mode, amt, accountId, note)
                    },
                    modifier = Modifier.weight(1.2f),
                    testTag = "goal_txn_confirm_button"
                )
            }
        }
    }

    if (showDiscard) {
        GoalDiscardDialog(
            onDiscard = {
                showDiscard = false
                onClose()
            },
            onKeepEditing = { showDiscard = false }
        )
    }
}
