package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.CalcEvalResult
import com.example.domain.CalculatorEngine
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay

data class CalcHistoryEntry(
    val expression: String,
    val resultDisplay: String,
    val resultPlain: String
)

// Lightweight in-memory session state (no Room/DB persistence)
object QuickCalculatorSession {
    var expression by mutableStateOf("")
    var lastEvaluatedPlain by mutableStateOf("")
    var history by mutableStateOf<List<CalcHistoryEntry>>(emptyList())
    var showErrorDivZero by mutableStateOf(false)
}

private val CalcBg = Color(0xFF071713)
private val CalcPanel = Color(0xFF0E241E)
private val CalcBorder = Color(0xFF1E4036)
private val CalcKeyNum = Color(0xFF132D26)
private val CalcKeyFunc = Color(0xFF183830)
private val CalcKeyOp = Color(0xFF282414)
private val CalcKeyOpBorder = Color(0xFF6B541C)
private val CalcKeyOpText = Color(0xFFF6C25A)
private val CalcMint = Color(0xFF52E0A1)
private val CalcMintDark = Color(0xFF062118)
private val CalcText = Color(0xFFE9F7F1)
private val CalcMuted = Color(0xFF88B5A3)
private val CalcCoral = Color(0xFFFF7B6E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCalculatorSheet(
    open: Boolean,
    onDismiss: () -> Unit
) {
    if (!open) return

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var copiedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1500)
            copiedFeedback = false
        }
    }

    val expr = QuickCalculatorSession.expression
    val evalResult = remember(expr) { CalculatorEngine.evaluate(expr) }
    val copyablePlain = when (evalResult) {
        is CalcEvalResult.Value -> evalResult.plain
        else -> QuickCalculatorSession.lastEvaluatedPlain.ifBlank { "" }
    }

    val displayText = when {
        QuickCalculatorSession.showErrorDivZero -> stringResource(R.string.calc_div_zero)
        evalResult is CalcEvalResult.DivideByZero -> stringResource(R.string.calc_div_zero)
        evalResult is CalcEvalResult.Value -> evalResult.display
        else -> "0"
    }

    val resultFontSize = when {
        QuickCalculatorSession.showErrorDivZero || evalResult is CalcEvalResult.DivideByZero -> 24.sp
        displayText.length > 16 -> 22.sp
        displayText.length > 12 -> 28.sp
        displayText.length > 9 -> 34.sp
        else -> 40.sp
    }

    val clearErrorIfNeeded = {
        if (QuickCalculatorSession.showErrorDivZero) {
            QuickCalculatorSession.showErrorDivZero = false
        }
    }

    val handleDigit: (String) -> Unit = { d ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clearErrorIfNeeded()
        QuickCalculatorSession.expression = CalculatorEngine.appendDigit(QuickCalculatorSession.expression, d)
    }

    val handleOperator: (Char) -> Unit = { op ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clearErrorIfNeeded()
        QuickCalculatorSession.expression = CalculatorEngine.appendOperator(QuickCalculatorSession.expression, op)
    }

    val handleEquals: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        when (val res = CalculatorEngine.evaluate(QuickCalculatorSession.expression)) {
            is CalcEvalResult.Value -> {
                val rawExpr = QuickCalculatorSession.expression.trim()
                if (rawExpr.isNotEmpty() && rawExpr != res.plain) {
                    val entry = CalcHistoryEntry(
                        expression = rawExpr,
                        resultDisplay = res.display,
                        resultPlain = res.plain
                    )
                    QuickCalculatorSession.history = (listOf(entry) + QuickCalculatorSession.history.filterNot {
                        it.expression == entry.expression && it.resultPlain == entry.resultPlain
                    }).take(5)
                }
                QuickCalculatorSession.lastEvaluatedPlain = res.plain
                QuickCalculatorSession.expression = res.plain
                QuickCalculatorSession.showErrorDivZero = false
            }
            is CalcEvalResult.DivideByZero -> {
                QuickCalculatorSession.showErrorDivZero = true
            }
            is CalcEvalResult.Empty -> Unit
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CalcBg,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CalcBg)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("quick_calculator_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.calc_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = CalcText
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (copyablePlain.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(CalcPanel)
                                .border(1.dp, CalcBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText("Calculator result", copyablePlain)
                                    )
                                    copiedFeedback = true
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("calc_copy_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (copiedFeedback) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.calc_copy_cd),
                                tint = CalcMint,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (copiedFeedback) {
                                    stringResource(R.string.calc_copied_msg)
                                } else {
                                    stringResource(R.string.calc_copy_cd)
                                },
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = CalcMint
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("calc_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.calc_close_cd),
                            tint = CalcMuted
                        )
                    }
                }
            }

            // Recent History Strip (max 5)
            if (QuickCalculatorSession.history.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.calc_history_label),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        color = CalcMuted,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    QuickCalculatorSession.history.forEach { entry ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(CalcPanel)
                                .border(1.dp, CalcBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    clearErrorIfNeeded()
                                    QuickCalculatorSession.expression = entry.resultPlain
                                    QuickCalculatorSession.lastEvaluatedPlain = entry.resultPlain
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${entry.expression} = ${entry.resultDisplay}",
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 11.sp,
                                color = CalcText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Expression & Result Display Well
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CalcPanel)
                    .border(1.dp, CalcBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = expr.ifBlank { stringResource(R.string.calc_empty_hint) },
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 14.sp,
                    color = if (expr.isBlank()) CalcMuted.copy(alpha = 0.65f) else CalcMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = displayText,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = resultFontSize,
                    color = if (QuickCalculatorSession.showErrorDivZero || evalResult is CalcEvalResult.DivideByZero) {
                        CalcCoral
                    } else {
                        CalcText
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_result_display")
                )
            }

            // 5x4 Keypad Grid
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Row 1: C | ⌫ | % | ÷
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalcKeyButton(
                        label = stringResource(R.string.calc_clear),
                        bg = CalcKeyFunc,
                        textColor = CalcCoral,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            QuickCalculatorSession.expression = ""
                            QuickCalculatorSession.lastEvaluatedPlain = ""
                            QuickCalculatorSession.showErrorDivZero = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calc_key_clear")
                    )
                    CalcIconKeyButton(
                        bg = CalcKeyFunc,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clearErrorIfNeeded()
                            QuickCalculatorSession.expression = CalculatorEngine.backspace(QuickCalculatorSession.expression)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calc_key_backspace")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = stringResource(R.string.calc_backspace_cd),
                            tint = CalcText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    CalcKeyButton(
                        label = "%",
                        bg = CalcKeyFunc,
                        textColor = CalcMint,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clearErrorIfNeeded()
                            QuickCalculatorSession.expression = CalculatorEngine.appendPercent(QuickCalculatorSession.expression)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calc_key_percent")
                    )
                    CalcKeyButton(
                        label = "÷",
                        bg = CalcKeyOp,
                        borderColor = CalcKeyOpBorder,
                        textColor = CalcKeyOpText,
                        onClick = { handleOperator('÷') },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calc_key_div")
                    )
                }

                // Row 2: 7 | 8 | 9 | ×
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalcKeyButton("7", Modifier.weight(1f), onClick = { handleDigit("7") })
                    CalcKeyButton("8", Modifier.weight(1f), onClick = { handleDigit("8") })
                    CalcKeyButton("9", Modifier.weight(1f), onClick = { handleDigit("9") })
                    CalcKeyButton(
                        label = "×",
                        bg = CalcKeyOp,
                        borderColor = CalcKeyOpBorder,
                        textColor = CalcKeyOpText,
                        onClick = { handleOperator('×') },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Row 3: 4 | 5 | 6 | −
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalcKeyButton("4", Modifier.weight(1f), onClick = { handleDigit("4") })
                    CalcKeyButton("5", Modifier.weight(1f), onClick = { handleDigit("5") })
                    CalcKeyButton("6", Modifier.weight(1f), onClick = { handleDigit("6") })
                    CalcKeyButton(
                        label = "−",
                        bg = CalcKeyOp,
                        borderColor = CalcKeyOpBorder,
                        textColor = CalcKeyOpText,
                        onClick = { handleOperator('−') },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Row 4: 1 | 2 | 3 | +
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalcKeyButton("1", Modifier.weight(1f), onClick = { handleDigit("1") })
                    CalcKeyButton("2", Modifier.weight(1f), onClick = { handleDigit("2") })
                    CalcKeyButton("3", Modifier.weight(1f), onClick = { handleDigit("3") })
                    CalcKeyButton(
                        label = "+",
                        bg = CalcKeyOp,
                        borderColor = CalcKeyOpBorder,
                        textColor = CalcKeyOpText,
                        onClick = { handleOperator('+') },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Row 5: 00 | 0 | . | =
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalcKeyButton("00", Modifier.weight(1f), fontSize = 18.sp, onClick = { handleDigit("00") })
                    CalcKeyButton("0", Modifier.weight(1f), onClick = { handleDigit("0") })
                    CalcKeyButton(
                        label = ".",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clearErrorIfNeeded()
                            QuickCalculatorSession.expression = CalculatorEngine.appendDecimal(QuickCalculatorSession.expression)
                        }
                    )
                    CalcKeyButton(
                        label = "=",
                        bg = CalcMint,
                        borderColor = CalcMint,
                        textColor = CalcMintDark,
                        fontSize = 24.sp,
                        onClick = handleEquals,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calc_key_equals")
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun CalcKeyButton(
    label: String,
    modifier: Modifier = Modifier,
    bg: Color = CalcKeyNum,
    borderColor: Color = CalcBorder,
    textColor: Color = CalcText,
    fontSize: androidx.compose.ui.unit.TextUnit = 21.sp,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier
            .height(54.dp)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CalcIconKeyButton(
    modifier: Modifier = Modifier,
    bg: Color = CalcKeyFunc,
    borderColor: Color = CalcBorder,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier
            .height(54.dp)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
