package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.FormatUtils
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padded: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = PocketTheme.colors
    val shape = RoundedCornerShape(20.dp)
    val baseMod = modifier
        .shadow(
            elevation = if (c.isDark) 6.dp else 4.dp,
            shape = shape,
            ambientColor = c.ink950.copy(alpha = 0.25f),
            spotColor = c.ink950.copy(alpha = 0.28f)
        )
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(c.paper50, c.paper50.copy(alpha = 0.92f))
            )
        )
        .border(1.dp, c.ink900.copy(alpha = if (c.isDark) 0.14f else 0.09f), shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .let { if (padded) it.padding(16.dp) else it }

    Column(modifier = baseMod, content = content)
}

@Composable
fun PanelHead(
    title: String,
    sub: String? = null,
    icon: (@Composable () -> Unit)? = null,
    right: (@Composable () -> Unit)? = null
) {
    val c = PocketTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(listOf(c.paper50, c.paper200))
                        )
                        .border(1.dp, c.ink900.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    icon()
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = c.ink900
                )
                if (!sub.isNullOrBlank()) {
                    Text(
                        text = sub,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = c.ink600
                    )
                }
            }
        }
        if (right != null) {
            Spacer(modifier = Modifier.width(8.dp))
            right()
        }
    }
}

@Composable
fun SectionLabel(
    text: String,
    icon: (@Composable () -> Unit)? = null
) {
    val c = PocketTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            icon()
        }
        Text(
            text = text.uppercase(),
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            letterSpacing = 1.4.sp,
            color = c.ink600
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(c.ink900.copy(alpha = 0.14f), Color.Transparent)
                    )
                )
        )
    }
}

@Composable
fun WellBox(
    modifier: Modifier = Modifier,
    padding: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = PocketTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (c.isDark) c.ink950.copy(alpha = 0.55f) else c.paper200.copy(alpha = 0.72f))
            .border(1.dp, c.ink900.copy(alpha = 0.07f), shape)
            .padding(padding),
        content = content
    )
}

enum class BtnVariant { PRIMARY, NEUTRAL, OUTLINE, AMBER, DANGER, INK, GHOST }
enum class BtnSize { XS, SM, MD, LG }

@Composable
fun PocketBtn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: BtnVariant = BtnVariant.PRIMARY,
    size: BtnSize = BtnSize.MD,
    enabled: Boolean = true,
    block: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    testTag: String? = null
) {
    val c = PocketTheme.colors
    val height = when (size) {
        BtnSize.XS -> 30.dp
        BtnSize.SM -> 36.dp
        BtnSize.MD -> 44.dp
        BtnSize.LG -> 48.dp
    }
    val hPad = when (size) {
        BtnSize.XS -> 10.dp
        BtnSize.SM -> 12.dp
        BtnSize.MD -> 16.dp
        BtnSize.LG -> 20.dp
    }
    val fontSize = when (size) {
        BtnSize.XS -> 11.sp
        BtnSize.SM -> 12.5.sp
        BtnSize.MD -> 13.5.sp
        BtnSize.LG -> 14.5.sp
    }
    val shape = RoundedCornerShape(if (size == BtnSize.XS) 9.dp else 12.dp)

    val (topColor, bottomColor, borderColor, textColor) = when (variant) {
        BtnVariant.PRIMARY -> QuadColor(c.brand500, c.brand700, c.brand800, Color.White)
        BtnVariant.NEUTRAL -> QuadColor(c.paper50, c.paper200, c.paper300, c.ink800)
        BtnVariant.OUTLINE -> QuadColor(c.paper50, c.paper200, c.ink900.copy(alpha = 0.16f), c.ink800)
        BtnVariant.AMBER -> QuadColor(Color(0xFFF3B64F), Color(0xFFD4891A), Color(0xFFA86A10), Color(0xFF231401))
        BtnVariant.DANGER -> QuadColor(Color(0xFFEF6F61), Color(0xFFC93F33), Color(0xFF9C2D24), Color.White)
        BtnVariant.INK -> QuadColor(c.ink800, c.ink950, Color.Black, c.paper50)
        BtnVariant.GHOST -> QuadColor(Color.Transparent, Color.Transparent, Color.Transparent, c.ink700)
    }

    val finalMod = modifier
        .let { if (block) it.fillMaxWidth() else it }
        .let { if (testTag != null) it.testTag(testTag) else it }
        .heightIn(min = height)
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                listOf(
                    if (enabled) topColor else topColor.copy(alpha = 0.45f),
                    if (enabled) bottomColor else bottomColor.copy(alpha = 0.45f)
                )
            )
        )
        .border(
            width = if (variant == BtnVariant.GHOST) 0.dp else 1.dp,
            color = if (enabled) borderColor else borderColor.copy(alpha = 0.35f),
            shape = shape
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = hPad, vertical = 6.dp)

    Row(
        modifier = finalMod,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            CompositionLocalProvider(LocalContentColor provides textColor) {
                icon()
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = if (enabled) textColor else textColor.copy(alpha = 0.55f),
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = fontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class QuadColor(val a: Color, val b: Color, val c: Color, val d: Color)

enum class BadgeTone { NEUTRAL, GOOD, BAD, WARN, BRAND, DARK }

@Composable
fun PocketBadge(
    text: String,
    tone: BadgeTone = BadgeTone.NEUTRAL,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val (bg, fg, ring) = when (tone) {
        BadgeTone.NEUTRAL -> Triple(c.ink900.copy(alpha = 0.08f), c.ink700, c.ink900.copy(alpha = 0.12f))
        BadgeTone.GOOD -> Triple(c.brand50, c.brand700, c.brand200)
        BadgeTone.BAD -> Triple(c.coralSoft, c.coral, c.coral.copy(alpha = 0.25f))
        BadgeTone.WARN -> Triple(c.amberGlow.copy(alpha = 0.16f), Color(0xFFB4791B), c.amberGlow.copy(alpha = 0.32f))
        BadgeTone.BRAND -> Triple(c.brand600, Color.White, Color.Transparent)
        BadgeTone.DARK -> Triple(c.ink900, c.paper50, Color.Transparent)
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, ring, CircleShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            maxLines = 1
        )
    }
}

@Composable
fun PocketBar(
    value: Double,
    modifier: Modifier = Modifier,
    color: Color? = null,
    height: Dp = 8.dp
) {
    val c = PocketTheme.colors
    val barColor = if (value > 100.0) c.coral else (color ?: c.brand500)
    val clamped = value.coerceIn(0.0, 100.0).toFloat() / 100f
    val animatedFraction by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 650),
        label = "barProgress"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(if (c.isDark) c.ink950 else c.paper200)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedFraction)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(barColor.copy(alpha = 0.9f), barColor)
                    )
                )
        )
    }
}

@Composable
fun PocketRing(
    value: Double,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    stroke: Dp = 8.dp,
    color: Color = Color(0xFFE39A2C),
    trackColor: Color = Color.White.copy(alpha = 0.14f),
    centerContent: @Composable () -> Unit
) {
    val clamped = value.coerceIn(0.0, 100.0).toFloat()
    val animatedSweep by animateFloatAsState(
        targetValue = (clamped / 100f) * 360f,
        animationSpec = tween(durationMillis = 750),
        label = "ringSweep"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(stroke / 2)) {
            val strokePx = stroke.toPx()
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedSweep > 0.5f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        centerContent()
    }
}

data class SegmentOption<T>(val value: T, val label: String)

@Composable
fun <T> SegmentedControl(
    value: T,
    onChange: (T) -> Unit,
    options: List<SegmentOption<T>>,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(if (c.isDark) c.ink950.copy(alpha = 0.65f) else c.paper200)
            .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(13.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { opt ->
            val active = opt.value == value
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) c.paper50 else Color.Transparent)
                    .clickable { onChange(opt.value) }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = opt.label,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = if (active) c.ink900 else c.ink600,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun StatCard(
    label: String,
    value: String,
    sub: String? = null,
    tone: BadgeTone = BadgeTone.NEUTRAL,
    icon: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val toneColor = when (tone) {
        BadgeTone.GOOD -> c.brand600
        BadgeTone.BAD -> c.coral
        BadgeTone.WARN -> Color(0xFFB4791B)
        else -> c.ink900
    }
    Panel(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label.uppercase(),
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                color = c.ink600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (icon != null) {
                CompositionLocalProvider(LocalContentColor provides toneColor) {
                    icon()
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            color = toneColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!sub.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = sub,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                color = c.ink600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EmptyStateBox(
    title: String,
    sub: String? = null,
    iconName: String = "wallet",
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    WellBox(
        modifier = modifier.fillMaxWidth(),
        padding = 24.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PocketIco(name = iconName, size = 28.dp, tint = c.ink600.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = c.ink800,
                textAlign = TextAlign.Center
            )
            if (!sub.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = sub,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = c.ink600,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun PocketField(
    label: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val c = PocketTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (label.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = label,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = c.ink700
                )
                if (!hint.isNullOrBlank()) {
                    Text(
                        text = hint,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = c.ink600
                    )
                }
            }
        }
        content()
    }
}

private fun applySmartCapitalization(
    raw: String,
    capitalization: KeyboardCapitalization
): String {
    if (raw.isEmpty() || capitalization == KeyboardCapitalization.None) return raw
    if (capitalization == KeyboardCapitalization.Characters) return raw.uppercase()

    val sb = StringBuilder(raw.length)
    var capNext = true
    for (i in raw.indices) {
        val ch = raw[i]
        when (capitalization) {
            KeyboardCapitalization.Words -> {
                if (capNext && ch.isLowerCase()) {
                    sb.append(ch.uppercaseChar())
                    capNext = false
                } else {
                    sb.append(ch)
                    capNext = ch.isWhitespace()
                }
            }
            else -> {
                // Sentences: capitalize first letter of text, after newline, or after ". " / "! " / "? "
                if (capNext && ch.isLetter()) {
                    sb.append(if (ch.isLowerCase()) ch.uppercaseChar() else ch)
                    capNext = false
                } else {
                    sb.append(ch)
                    if (ch == '\n') {
                        capNext = true
                    } else if ((ch == '.' || ch == '!' || ch == '?')) {
                        // Mark capNext once followed by space
                        capNext = false
                    } else if (ch == ' ' && i > 0 && (raw[i - 1] == '.' || raw[i - 1] == '!' || raw[i - 1] == '?')) {
                        capNext = true
                    } else if (!ch.isWhitespace()) {
                        capNext = false
                    }
                }
            }
        }
    }
    return sb.toString()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PocketInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    leadingText: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    autoCapitalize: Boolean = true,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null
) {
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    val isTextCapable = keyboardType == KeyboardType.Text || keyboardType == KeyboardType.Ascii
    val effectiveCap = if (
        !autoCapitalize ||
        !isTextCapable ||
        placeholder.contains("@") ||
        placeholder.startsWith("YYYY") ||
        placeholder.startsWith("HH:")
    ) {
        KeyboardCapitalization.None
    } else {
        capitalization
    }

    val isNumericFont = keyboardType == KeyboardType.Number ||
        keyboardType == KeyboardType.Decimal ||
        keyboardType == KeyboardType.Phone ||
        keyboardType == KeyboardType.NumberPassword

    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val formatted = if (effectiveCap != KeyboardCapitalization.None) {
                applySmartCapitalization(raw, effectiveCap)
            } else {
                raw
            }
            onValueChange(formatted)
        },
        placeholder = {
            Text(
                text = placeholder,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 13.sp,
                color = c.ink600.copy(alpha = 0.5f)
            )
        },
        prefix = if (leadingText != null) {
            {
                Text(
                    text = "$leadingText ",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = c.ink600
                )
            }
        } else null,
        trailingIcon = trailingIcon,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = effectiveCap,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(
            onNext = {
                if (onImeAction != null) {
                    onImeAction()
                } else {
                    focusManager.moveFocus(FocusDirection.Down)
                }
            },
            onDone = {
                if (onImeAction != null) {
                    onImeAction()
                } else {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            }
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = c.paper50,
            unfocusedContainerColor = c.paper50,
            focusedBorderColor = c.brand400,
            unfocusedBorderColor = c.ink900.copy(alpha = 0.14f),
            focusedTextColor = c.ink900,
            unfocusedTextColor = c.ink900
        ),
        textStyle = LocalTextStyle.current.copy(
            fontFamily = if (isNumericFont) SpaceGroteskFontFamily else PlusJakartaFontFamily,
            fontSize = 13.5.sp
        ),
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusEvent { focusState ->
                if (focusState.isFocused) {
                    coroutineScope.launch {
                        runCatching { bringIntoViewRequester.bringIntoView() }
                        delay(220)
                        runCatching { bringIntoViewRequester.bringIntoView() }
                    }
                }
            }
    )
}

fun sanitizeMoneyInput(raw: String): String {
    val sb = StringBuilder()
    var hasDot = false
    var decimals = 0
    for (ch in raw) {
        when {
            ch.isDigit() -> {
                if (hasDot) {
                    if (decimals < 2) {
                        sb.append(ch)
                        decimals++
                    }
                } else {
                    sb.append(ch)
                }
            }
            ch == '.' && !hasDot -> {
                if (sb.isEmpty()) sb.append('0')
                sb.append('.')
                hasDot = true
            }
        }
    }
    val cleaned = sb.toString()
    // Prevent a blocking leading "0" when typing digits (e.g. "05" -> "5"), while keeping "0", "0.", "0.50"
    return if (cleaned.length >= 2 && cleaned[0] == '0' && cleaned[1] != '.') {
        cleaned.trimStart('0').ifEmpty { "0" }
    } else {
        cleaned
    }
}

@Composable
fun PocketMoneyInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "0",
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null
) {
    PocketInput(
        value = value,
        onValueChange = { raw -> onValueChange(sanitizeMoneyInput(raw)) },
        placeholder = placeholder,
        keyboardType = KeyboardType.Decimal,
        capitalization = KeyboardCapitalization.None,
        autoCapitalize = false,
        leadingText = FormatUtils.currencySymbol(),
        imeAction = imeAction,
        onImeAction = onImeAction,
        modifier = modifier
    )
}

fun formatAutoDateYmd(raw: String, previous: String = ""): String {
    val trimmed = raw.trim()
    val prevTrimmed = previous.trim()
    var digits = trimmed.filter { it.isDigit() }.take(8)
    // If the user hit backspace right after a hyphen and only deleted the hyphen character,
    // drop one trailing digit as well so backspacing never feels stuck.
    if (
        trimmed.length == prevTrimmed.length - 1 &&
        prevTrimmed.endsWith("-") &&
        digits == prevTrimmed.filter { it.isDigit() }.take(8) &&
        digits.isNotEmpty()
    ) {
        digits = digits.dropLast(1)
    }
    return buildString {
        append(digits.take(4))
        if (digits.length > 4) {
            append('-')
            append(digits.substring(4, minOf(6, digits.length)))
        }
        if (digits.length > 6) {
            append('-')
            append(digits.substring(6, minOf(8, digits.length)))
        }
    }
}

fun isValidYmdDate(value: String, allowEmpty: Boolean = false): Boolean {
    val clean = value.trim()
    if (clean.isEmpty()) return allowEmpty
    if (clean.length != 10) return false
    return runCatching {
        val parsed = java.time.LocalDate.parse(clean)
        parsed.year in 1900..2199
    }.getOrDefault(false)
}

fun formatAutoTimeHm(raw: String, previous: String = ""): String {
    val trimmed = raw.trim()
    val prevTrimmed = previous.trim()
    var digits = trimmed.filter { it.isDigit() }.take(4)
    if (
        trimmed.length == prevTrimmed.length - 1 &&
        prevTrimmed.endsWith(":") &&
        digits == prevTrimmed.filter { it.isDigit() }.take(4) &&
        digits.isNotEmpty()
    ) {
        digits = digits.dropLast(1)
    }
    return buildString {
        append(digits.take(2))
        if (digits.length > 2) {
            append(':')
            append(digits.substring(2, minOf(4, digits.length)))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PocketDateInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "YYYY-MM-DD",
    modifier: Modifier = Modifier,
    allowEmpty: Boolean = false
) {
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showDatePicker by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    val isCompleteInvalid = value.length == 10 && !isValidYmdDate(value)
    val isPartialMonthInvalid = value.length >= 7 && run {
        val m = value.substring(5, 7).toIntOrNull() ?: 0
        m !in 1..12
    }
    val hasDateError = isCompleteInvalid || isPartialMonthInvalid

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = { raw ->
                onValueChange(formatAutoDateYmd(raw, value))
            },
            placeholder = {
                Text(
                    text = placeholder,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 13.sp,
                    color = c.ink600.copy(alpha = 0.5f)
                )
            },
            trailingIcon = {
                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        showDatePicker = true
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = "Open calendar picker",
                        tint = if (hasDateError) c.coral else c.brand600,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            singleLine = true,
            isError = hasDateError,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                capitalization = KeyboardCapitalization.None,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = c.paper50,
                unfocusedContainerColor = c.paper50,
                errorContainerColor = c.paper50,
                focusedBorderColor = if (hasDateError) c.coral else c.brand400,
                unfocusedBorderColor = if (hasDateError) c.coral else c.ink900.copy(alpha = 0.14f),
                errorBorderColor = c.coral,
                focusedTextColor = c.ink900,
                unfocusedTextColor = c.ink900,
                errorTextColor = c.coral
            ),
            textStyle = LocalTextStyle.current.copy(
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 13.5.sp
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusEvent { focusState ->
                    if (focusState.isFocused) {
                        coroutineScope.launch {
                            runCatching { bringIntoViewRequester.bringIntoView() }
                            delay(220)
                            runCatching { bringIntoViewRequester.bringIntoView() }
                        }
                    }
                }
        )
        if (hasDateError) {
            Text(
                text = "Invalid date",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = c.coral,
                modifier = Modifier.padding(start = 4.dp, top = 3.dp)
            )
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(value) {
            runCatching {
                java.time.LocalDate.parse(value.take(10))
                    .atStartOfDay(java.time.ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull() ?: System.currentTimeMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = java.time.Instant.ofEpochMilli(millis)
                                .atZone(java.time.ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            onValueChange(picked)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(
                        text = "Select",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = c.brand600
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(
                        text = "Cancel",
                        fontFamily = PlusJakartaFontFamily,
                        color = c.ink600
                    )
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

fun formatTime12HourDisplay(hhMm: String): String {
    val parts = hhMm.trim().split(":")
    val hour24 = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
    val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val period = if (hour24 >= 12) "PM" else "AM"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return String.format(java.util.Locale.US, "%02d:%02d %s", hour12, minute, period)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketTimePickerInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "09:00",
    testTag: String = "pocket_time_picker_input"
) {
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showTimePicker by remember { mutableStateOf(false) }

    val safeTime = value.trim().ifBlank { placeholder }
    val displayTime = remember(safeTime) { formatTime12HourDisplay(safeTime) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.paper50)
            .border(1.dp, c.ink900.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            .clickable {
                focusManager.clearFocus()
                keyboardController?.hide()
                showTimePicker = true
            }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = displayTime,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.5.sp,
            color = c.ink900,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = "Select time",
            tint = c.brand600,
            modifier = Modifier.size(19.dp)
        )
    }

    if (showTimePicker) {
        val parts = safeTime.split(":")
        val initHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
        val initMin = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val timePickerState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMin,
            is24Hour = false
        )

        Dialog(
            onDismissRequest = { showTimePicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 380.dp)
                    .border(1.dp, Color(0xFF245746), RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF0B1A16),
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = Color(0xFF52E0A1),
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = "Select Time",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color(0xFFE9F7F1)
                            )
                        }
                        Text(
                            text = String.format(java.util.Locale.US, "%02d:%02d", timePickerState.hour, timePickerState.minute),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color(0xFF52E0A1)
                        )
                    }

                    TimePicker(
                        state = timePickerState,
                        colors = TimePickerDefaults.colors(
                            clockDialColor = Color(0xFF132C24),
                            selectorColor = Color(0xFF52E0A1),
                            containerColor = Color(0xFF0B1A16),
                            periodSelectorBorderColor = Color(0xFF285F4C),
                            clockDialSelectedContentColor = Color(0xFF0B1A16),
                            clockDialUnselectedContentColor = Color(0xFFD9F0E6),
                            periodSelectorSelectedContainerColor = Color(0xFF52E0A1),
                            periodSelectorUnselectedContainerColor = Color(0xFF132C24),
                            periodSelectorSelectedContentColor = Color(0xFF0B1A16),
                            periodSelectorUnselectedContentColor = Color(0xFF9AC5B4),
                            timeSelectorSelectedContainerColor = Color(0xFF1A4335),
                            timeSelectorUnselectedContainerColor = Color(0xFF132C24),
                            timeSelectorSelectedContentColor = Color(0xFF52E0A1),
                            timeSelectorUnselectedContentColor = Color(0xFFD9F0E6)
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showTimePicker = false },
                            modifier = Modifier.testTag("time_picker_cancel_button")
                        ) {
                            Text(
                                text = "Cancel",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF9AC5B4)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val formatted = String.format(
                                    java.util.Locale.US,
                                    "%02d:%02d",
                                    timePickerState.hour,
                                    timePickerState.minute
                                )
                                onValueChange(formatted)
                                showTimePicker = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF52E0A1),
                                contentColor = Color(0xFF0B1A16)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("time_picker_confirm_button")
                        ) {
                            Text(
                                text = "OK",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

data class SelectOption<out T>(val value: T, val label: String)

@Composable
fun <T> PocketSelect(
    value: T,
    onValueChange: (T) -> Unit,
    options: List<SelectOption<T>>,
    modifier: Modifier = Modifier,
    placeholder: String = "Select"
) {
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.find { it.value == value }?.label ?: placeholder

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.paper50)
                .border(1.dp, c.ink900.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                .clickable {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    expanded = true
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedLabel,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 13.5.sp,
                color = c.ink900,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Select option",
                tint = c.ink600
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(c.paper50)
                .heightIn(max = 320.dp)
        ) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = opt.label,
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 13.sp,
                            color = c.ink900,
                            fontWeight = if (opt.value == value) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onValueChange(opt.value)
                        expanded = false
                    }
                )
            }
        }
    }
}

fun buildStringDropdownOptions(
    standard: List<Pair<String, String>>,
    customValues: List<String>,
    currentValue: String? = null,
    labelResolver: (String) -> String = { it }
): Pair<List<SelectOption<String>>, Set<String>> {
    val result = mutableListOf<SelectOption<String>>()
    val seenKeys = mutableSetOf<String>()
    val customSet = linkedSetOf<String>()

    standard.forEach { (key, label) ->
        if (seenKeys.add(key.lowercase())) {
            result.add(SelectOption(key, label))
        }
    }

    customValues.forEach { raw ->
        val clean = raw.trim()
        if (clean.isNotBlank() && seenKeys.add(clean.lowercase())) {
            result.add(SelectOption(clean, clean))
            customSet.add(clean)
        }
    }

    if (!currentValue.isNullOrBlank() && seenKeys.add(currentValue.lowercase())) {
        result.add(SelectOption(currentValue, labelResolver(currentValue)))
    }

    return result to customSet
}

@Composable
fun <T> CustomizableDropdownField(
    value: T,
    onValueChange: (T) -> Unit,
    options: List<SelectOption<T>>,
    onAddCustom: (primary: String, secondary: String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Select",
    customValues: Set<T> = emptySet(),
    onDeleteCustomOption: ((T) -> Unit)? = null,
    addActionLabel: String = "+ Add Custom",
    addDialogTitle: String = "Add Custom Option",
    addDialogSubtitle: String? = null,
    addInputLabel: String = "Custom Name",
    addInputPlaceholder: String = "Enter custom option",
    secondaryInputLabel: String? = null,
    secondaryInputPlaceholder: String = "+91 98765 43210",
    secondaryKeyboardType: KeyboardType = KeyboardType.Phone,
    testTag: String? = null
) {
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var expanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var primaryInput by remember { mutableStateOf("") }
    var secondaryInput by remember { mutableStateOf("") }

    val selectedLabel = options.find { it.value == value }?.label ?: placeholder
    val triggerModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .let { m -> if (!testTag.isNullOrBlank()) m.testTag(testTag) else m }
        .clip(RoundedCornerShape(12.dp))
        .background(c.paper50)
        .border(1.dp, c.ink900.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
        .clickable {
            focusManager.clearFocus()
            keyboardController?.hide()
            expanded = true
        }
        .padding(horizontal = 12.dp, vertical = 10.dp)

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = triggerModifier,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedLabel,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 13.5.sp,
                color = if (options.any { it.value == value }) c.ink900 else c.ink600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Select option",
                tint = c.ink600
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(c.paper50)
                .heightIn(max = 340.dp)
        ) {
            options.forEach { opt ->
                val isSelected = opt.value == value
                val isCustom = opt.value in customValues
                DropdownMenuItem(
                    text = {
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
                                Text(
                                    text = opt.label,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 13.sp,
                                    color = if (isSelected) c.brand700 else c.ink900,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isCustom) {
                                    Text(
                                        text = "Custom",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.brand700,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(c.brand50)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (isCustom && onDeleteCustomOption != null) {
                                IconButton(
                                    onClick = {
                                        onDeleteCustomOption(opt.value)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove custom option ${opt.label}",
                                        tint = c.ink600,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    },
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onValueChange(opt.value)
                        expanded = false
                    }
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = c.ink900.copy(alpha = 0.08f)
            )

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = addActionLabel,
                            tint = c.brand700,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = addActionLabel.removePrefix("+ ").let { "+ $it" },
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.brand700
                        )
                    }
                },
                onClick = {
                    expanded = false
                    primaryInput = ""
                    secondaryInput = ""
                    showAddDialog = true
                },
                modifier = Modifier.testTag("${testTag ?: "custom_dropdown"}_add_custom")
            )
        }
    }

    PocketModal(
        open = showAddDialog,
        onClose = { showAddDialog = false },
        title = addDialogTitle,
        sub = addDialogSubtitle,
        footer = {
            PocketBtn(
                text = "Cancel",
                onClick = { showAddDialog = false },
                variant = BtnVariant.GHOST
            )
            PocketBtn(
                text = "Save & Select",
                onClick = {
                    val cleanPrimary = primaryInput.trim()
                    if (cleanPrimary.isNotBlank()) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onAddCustom(cleanPrimary, secondaryInput.trim())
                        showAddDialog = false
                    }
                },
                enabled = primaryInput.trim().isNotBlank(),
                variant = BtnVariant.PRIMARY,
                testTag = "${testTag ?: "custom_dropdown"}_save_btn"
            )
        }
    ) {
        PocketField(label = addInputLabel) {
            PocketInput(
                value = primaryInput,
                onValueChange = { primaryInput = it },
                placeholder = addInputPlaceholder,
                capitalization = KeyboardCapitalization.Words,
                modifier = Modifier.testTag("${testTag ?: "custom_dropdown"}_primary_input")
            )
        }
        if (!secondaryInputLabel.isNullOrBlank()) {
            PocketField(label = secondaryInputLabel) {
                PocketInput(
                    value = secondaryInput,
                    onValueChange = { secondaryInput = it },
                    placeholder = secondaryInputPlaceholder,
                    keyboardType = secondaryKeyboardType,
                    capitalization = KeyboardCapitalization.None,
                    autoCapitalize = false,
                    modifier = Modifier.testTag("${testTag ?: "custom_dropdown"}_secondary_input")
                )
            }
        }
    }
}

@Composable
fun PocketModal(
    open: Boolean,
    onClose: () -> Unit,
    title: String,
    sub: String? = null,
    footer: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!open) return
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
        }
    }

    val dismissModal: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        onClose()
    }

    Dialog(
        onDismissRequest = dismissModal,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Panel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                padded = false
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = c.ink900
                        )
                        if (!sub.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = sub,
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink600
                            )
                        }
                    }
                    IconButton(
                        onClick = dismissModal,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close modal",
                            tint = c.ink600
                        )
                    }
                }
                HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
                if (footer != null) {
                    HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        content = footer
                    )
                }
            }
        }
    }
}

data class SpeedDialAction(
    val label: String,
    val subLabel: String? = null,
    val icon: ImageVector = Icons.Default.Add,
    val accentColor: Color? = null,
    val testTag: String? = null,
    val onClick: () -> Unit
)

class SpeedDialConfig(
    val actionsProvider: () -> List<SpeedDialAction>,
    val directClickProvider: () -> (() -> Unit)?,
    val fabTestTag: String = "speed_dial_fab",
    val contentDescription: String = "Primary action"
)

@Stable
class SpeedDialState {
    var config by mutableStateOf<SpeedDialConfig?>(null)
}

val LocalSpeedDialState = compositionLocalOf<SpeedDialState?> { null }

@Composable
fun PocketSpeedDialFab(
    actions: List<SpeedDialAction> = emptyList(),
    onDirectClick: (() -> Unit)? = null,
    fabTestTag: String = "speed_dial_fab",
    contentDescription: String = "Primary action"
) {
    val speedDialState = LocalSpeedDialState.current ?: return
    val currentActions by rememberUpdatedState(actions)
    val currentDirectClick by rememberUpdatedState(onDirectClick)

    val config = remember(fabTestTag, contentDescription) {
        SpeedDialConfig(
            actionsProvider = { currentActions },
            directClickProvider = { currentDirectClick },
            fabTestTag = fabTestTag,
            contentDescription = contentDescription
        )
    }

    DisposableEffect(speedDialState, config) {
        speedDialState.config = config
        onDispose {
            if (speedDialState.config === config) {
                speedDialState.config = null
            }
        }
    }
}

@Composable
fun PocketSpeedDialFabOverlay(
    config: SpeedDialConfig?,
    screenKey: Any,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(screenKey) {
        expanded = false
    }

    if (config == null) return
    val actions = config.actionsProvider()
    val directClick = config.directClickProvider()
    if (actions.isEmpty() && directClick == null) return

    val isMultiAction = directClick == null && actions.size > 1
    val iconRotation by animateFloatAsState(
        targetValue = if (expanded && isMultiAction) 45f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "speedDialIconRotation"
    )

    BackHandler(enabled = expanded && isMultiAction) {
        expanded = false
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Soft dimming scrim when Speed Dial menu is expanded
        AnimatedVisibility(
            visible = expanded && isMultiAction,
            enter = fadeIn(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(150))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF040D0B).copy(alpha = 0.48f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        expanded = false
                    }
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isMultiAction) {
                val total = actions.size
                actions.forEachIndexed { index, action ->
                    val staggerDelay = (total - 1 - index).coerceAtLeast(0) * 35
                    val pillAccent = action.accentColor ?: c.brand600
                    AnimatedVisibility(
                        visible = expanded,
                        enter = fadeIn(tween(durationMillis = 180, delayMillis = staggerDelay)) +
                            slideInVertically(tween(durationMillis = 210, delayMillis = staggerDelay)) { it / 2 } +
                            scaleIn(tween(durationMillis = 210, delayMillis = staggerDelay), initialScale = 0.86f),
                        exit = fadeOut(tween(durationMillis = 120)) +
                            slideOutVertically(tween(durationMillis = 130)) { it / 3 } +
                            scaleOut(tween(durationMillis = 130), targetScale = 0.88f)
                    ) {
                        Row(
                            modifier = Modifier
                                .let { if (action.testTag != null) it.testTag(action.testTag) else it }
                                .shadow(
                                    elevation = 8.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    ambientColor = Color.Black.copy(alpha = 0.32f),
                                    spotColor = Color.Black.copy(alpha = 0.35f)
                                )
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(c.paper50, c.paper100)
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = pillAccent.copy(alpha = 0.28f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    expanded = false
                                    action.onClick()
                                }
                                .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = action.label,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = c.ink900
                                )
                                if (!action.subLabel.isNullOrBlank()) {
                                    Text(
                                        text = action.subLabel,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.5.sp,
                                        color = c.ink600
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(pillAccent, pillAccent.copy(alpha = 0.82f))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = action.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Primary Floating Action Button (Emerald 3D Rounded Square)
            val fabShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .testTag(config.fabTestTag)
                    .shadow(
                        elevation = 10.dp,
                        shape = fabShape,
                        ambientColor = c.brand700.copy(alpha = 0.45f),
                        spotColor = c.brand700.copy(alpha = 0.55f)
                    )
                    .clip(fabShape)
                    .background(
                        Brush.verticalGradient(
                            colors = if (expanded && isMultiAction) {
                                listOf(c.ink800, c.ink950)
                            } else {
                                listOf(c.brand500, c.brand700)
                            }
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        color = Color.White.copy(alpha = 0.24f),
                        shape = fabShape
                    )
                    .clickable {
                        if (isMultiAction) {
                            expanded = !expanded
                        } else {
                            directClick?.invoke()
                                ?: actions.firstOrNull()?.onClick?.invoke()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = config.contentDescription,
                    tint = Color.White,
                    modifier = Modifier
                        .size(26.dp)
                        .rotate(iconRotation)
                )
            }
        }
    }
}

