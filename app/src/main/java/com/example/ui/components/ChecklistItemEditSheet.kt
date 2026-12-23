package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChecklistItemEntity
import com.example.domain.ChecklistPricing
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import java.math.BigDecimal
import java.math.RoundingMode

fun formatPaiseForDecimalInput(paise: Long): String {
    if (paise <= 0L) return ""
    val whole = paise / 100L
    val rem = paise % 100L
    return when {
        rem == 0L -> whole.toString()
        rem % 10L == 0L -> "$whole.${rem / 10L}"
        else -> "$whole.${rem.toString().padStart(2, '0')}"
    }
}

fun parseDecimalInputToPaise(raw: String): Long {
    val clean = raw.trim()
    if (clean.isEmpty()) return 0L
    return runCatching {
        BigDecimal(clean)
            .multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
            .coerceAtLeast(0L)
    }.getOrDefault(0L)
}

fun sanitizeQtyDecimalInput(raw: String): String {
    val sb = StringBuilder()
    var hasDot = false
    for (ch in raw) {
        when {
            ch.isDigit() -> sb.append(ch)
            ch == '.' && !hasDot -> {
                if (sb.isEmpty()) sb.append('0')
                sb.append('.')
                hasDot = true
            }
        }
    }
    val cleaned = sb.toString()
    return if (cleaned.length >= 2 && cleaned[0] == '0' && cleaned[1] != '.') {
        cleaned.trimStart('0').ifEmpty { "0" }
    } else {
        cleaned
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditChecklistItemModal(
    item: ChecklistItemEntity,
    trackCost: Boolean,
    isStudyList: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, quantity: String, estimatedCostPaise: Long) -> Unit
) {
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val prefill = remember(item.id, item.quantity, item.estimatedCost, trackCost) {
        if (trackCost) ChecklistPricing.resolveEditPrefill(item.quantity, item.estimatedCost)
        else null
    }

    val initialTitle = remember(item.id) { item.title }
    val initialQty = remember(item.id, trackCost) {
        if (trackCost) prefill?.qtyText.orEmpty() else item.quantity
    }
    val initialPriceText = remember(item.id, trackCost) {
        if (trackCost) prefill?.unitPriceText.orEmpty() else ""
    }

    var itemTitle by remember(item.id) { mutableStateOf(initialTitle) }
    var itemQty by remember(item.id, trackCost) { mutableStateOf(initialQty) }
    var itemUnitPrice by remember(item.id, trackCost) { mutableStateOf(initialPriceText) }
    var showNameError by remember(item.id) { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val nameFocus = remember { FocusRequester() }
    val qtyFocus = remember { FocusRequester() }
    val priceFocus = remember { FocusRequester() }

    val parsedQty = if (trackCost) ChecklistPricing.parseDecimal(itemQty) else null
    val parsedUnitPrice = if (trackCost) ChecklistPricing.parseDecimal(itemUnitPrice) else null
    val effectiveQty = parsedQty?.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ONE
    val unitPricePaise = parsedUnitPrice?.let { ChecklistPricing.toPaise(it) } ?: 0L
    val computedTotalPaise = if (trackCost && unitPricePaise > 0L) {
        ChecklistPricing.computeTotalPaise(effectiveQty, unitPricePaise)
    } else {
        0L
    }

    val hasUnsavedChanges = itemTitle != initialTitle ||
        itemQty != initialQty ||
        (trackCost && itemUnitPrice != initialPriceText)

    val attemptDismiss: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    val submitSave: () -> Unit = {
        val trimmedTitle = itemTitle.trim()
        if (trimmedTitle.isEmpty()) {
            showNameError = true
            runCatching { nameFocus.requestFocus() }
        } else {
            focusManager.clearFocus()
            keyboardController?.hide()
            if (trackCost) {
                val qtyVal = parsedQty?.takeIf { it > BigDecimal.ZERO }
                val priceVal = parsedUnitPrice?.takeIf { it > BigDecimal.ZERO }
                val (savedQty, savedTotalPaise) = when {
                    priceVal != null && qtyVal != null -> {
                        val totalP = ChecklistPricing.computeTotalPaise(qtyVal, ChecklistPricing.toPaise(priceVal))
                        ChecklistPricing.encodeUnitPricing(qtyVal, priceVal) to totalP
                    }
                    priceVal != null -> {
                        val totalP = ChecklistPricing.computeTotalPaise(BigDecimal.ONE, ChecklistPricing.toPaise(priceVal))
                        "" to totalP
                    }
                    else -> {
                        itemQty.trim() to 0L
                    }
                }
                onSave(trimmedTitle, savedQty, savedTotalPaise)
            } else {
                onSave(trimmedTitle, itemQty.trim(), parseDecimalInputToPaise(
                    BigDecimal.valueOf(item.estimatedCost).setScale(2, RoundingMode.HALF_UP).toPlainString()
                ))
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> target != SheetValue.Hidden }
    )

    LaunchedEffect(Unit) {
        runCatching { nameFocus.requestFocus() }
    }

    BackHandler(enabled = !showDiscardDialog) {
        attemptDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = attemptDismiss,
        sheetState = sheetState,
        containerColor = c.paper50,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.checklist_edit_item_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = c.ink900
                    )
                    Text(
                        text = stringResource(R.string.checklist_edit_item_sub),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = c.ink600
                    )
                }
                IconButton(
                    onClick = attemptDismiss,
                    modifier = Modifier.testTag("checklist_edit_item_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.checklist_modal_cancel),
                        tint = c.ink600
                    )
                }
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            // Scrollable form body
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PocketField(label = stringResource(R.string.checklist_edit_item_name_label)) {
                    PocketInput(
                        value = itemTitle,
                        onValueChange = {
                            itemTitle = it
                            if (showNameError && it.isNotBlank()) showNameError = false
                        },
                        placeholder = if (isStudyList) {
                            stringResource(R.string.checklist_item_name_study_ph)
                        } else {
                            stringResource(R.string.checklist_item_name_ph)
                        },
                        imeAction = ImeAction.Next,
                        onImeAction = { runCatching { qtyFocus.requestFocus() } },
                        modifier = Modifier
                            .focusRequester(nameFocus)
                            .testTag("checklist_edit_item_name_input")
                    )
                    if (showNameError) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.checklist_edit_item_name_err),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.coral
                        )
                    }
                }

                if (trackCost) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.weight(0.42f)) {
                            PocketField(label = stringResource(R.string.checklist_qty_label)) {
                                PocketInput(
                                    value = itemQty,
                                    onValueChange = { itemQty = sanitizeQtyDecimalInput(it) },
                                    placeholder = stringResource(R.string.checklist_qty_ph),
                                    keyboardType = KeyboardType.Decimal,
                                    autoCapitalize = false,
                                    imeAction = ImeAction.Next,
                                    onImeAction = { runCatching { priceFocus.requestFocus() } },
                                    modifier = Modifier
                                        .focusRequester(qtyFocus)
                                        .testTag("checklist_edit_item_qty_input")
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(0.58f)) {
                            PocketField(label = stringResource(R.string.checklist_unit_price_label)) {
                                PocketMoneyInput(
                                    value = itemUnitPrice,
                                    onValueChange = { itemUnitPrice = it },
                                    placeholder = stringResource(R.string.checklist_unit_price_ph),
                                    imeAction = ImeAction.Done,
                                    onImeAction = submitSave,
                                    modifier = Modifier
                                        .focusRequester(priceFocus)
                                        .testTag("checklist_edit_item_cost_input")
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.checklist_unit_price_hint),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = c.ink600
                    )

                    if (unitPricePaise > 0L && parsedUnitPrice != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.brand500.copy(alpha = 0.12f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = ChecklistPricing.formatPreview(
                                    qty = effectiveQty,
                                    unitPrice = parsedUnitPrice,
                                    totalPaise = computedTotalPaise
                                ),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = c.brand600
                            )
                        }
                    }

                    prefill?.legacySavedTotalPaise?.let { legacyTotal ->
                        Text(
                            text = stringResource(
                                R.string.checklist_legacy_saved_total,
                                ChecklistPricing.formatMoneyTotal(legacyTotal)
                            ),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600.copy(alpha = 0.85f)
                        )
                    }
                    prefill?.legacyQtyNote?.let { note ->
                        Text(
                            text = stringResource(R.string.checklist_legacy_qty_note, note),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600.copy(alpha = 0.85f)
                        )
                    }
                } else {
                    PocketField(
                        label = if (isStudyList) {
                            stringResource(R.string.checklist_edit_item_duration_label)
                        } else {
                            stringResource(R.string.checklist_edit_item_qty_label)
                        }
                    ) {
                        PocketInput(
                            value = itemQty,
                            onValueChange = { itemQty = it },
                            placeholder = if (isStudyList) {
                                stringResource(R.string.checklist_item_duration_ph)
                            } else {
                                stringResource(R.string.checklist_item_qty_ph)
                            },
                            imeAction = ImeAction.Done,
                            onImeAction = submitSave,
                            modifier = Modifier
                                .focusRequester(qtyFocus)
                                .testTag("checklist_edit_item_qty_input")
                        )
                    }
                }
            }

            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

            // Sticky footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PocketBtn(
                    text = stringResource(R.string.checklist_modal_cancel),
                    variant = BtnVariant.GHOST,
                    onClick = attemptDismiss,
                    modifier = Modifier.testTag("checklist_edit_item_cancel_btn")
                )
                PocketBtn(
                    text = stringResource(R.string.checklist_edit_item_save),
                    onClick = submitSave,
                    modifier = Modifier.testTag("checklist_edit_item_save_btn")
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(text = stringResource(R.string.checklist_discard_title)) },
            text = { Text(text = stringResource(R.string.checklist_discard_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.checklist_discard_confirm),
                        color = c.coral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(text = stringResource(R.string.checklist_discard_keep))
                }
            }
        )
    }
}
