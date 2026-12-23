package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChecklistItemEntity
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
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

    val initialTitle = remember(item.id) { item.title }
    val initialQty = remember(item.id) { item.quantity }
    val initialCostPaise = remember(item.id) {
        parseDecimalInputToPaise(
            BigDecimal.valueOf(item.estimatedCost).setScale(2, RoundingMode.HALF_UP).toPlainString()
        )
    }
    val initialCostText = remember(item.id) { formatPaiseForDecimalInput(initialCostPaise) }

    var itemTitle by remember(item.id) { mutableStateOf(initialTitle) }
    var itemQty by remember(item.id) { mutableStateOf(initialQty) }
    var itemCost by remember(item.id) { mutableStateOf(initialCostText) }
    var showNameError by remember(item.id) { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val nameFocus = remember { FocusRequester() }
    val qtyFocus = remember { FocusRequester() }
    val costFocus = remember { FocusRequester() }

    val hasUnsavedChanges = itemTitle != initialTitle ||
        itemQty != initialQty ||
        (trackCost && itemCost != initialCostText)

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
            val costPaise = if (trackCost) parseDecimalInputToPaise(itemCost) else initialCostPaise
            onSave(trimmedTitle, itemQty.trim(), costPaise)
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
                        imeAction = if (trackCost) ImeAction.Next else ImeAction.Done,
                        onImeAction = {
                            if (trackCost) {
                                runCatching { costFocus.requestFocus() }
                            } else {
                                submitSave()
                            }
                        },
                        modifier = Modifier
                            .focusRequester(qtyFocus)
                            .testTag("checklist_edit_item_qty_input")
                    )
                }

                if (trackCost) {
                    PocketField(label = stringResource(R.string.checklist_item_total_price_label)) {
                        PocketMoneyInput(
                            value = itemCost,
                            onValueChange = { itemCost = it },
                            placeholder = stringResource(R.string.checklist_item_total_price_ph),
                            imeAction = ImeAction.Done,
                            onImeAction = submitSave,
                            modifier = Modifier
                                .focusRequester(costFocus)
                                .testTag("checklist_edit_item_cost_input")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.checklist_item_total_price_hint),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600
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
