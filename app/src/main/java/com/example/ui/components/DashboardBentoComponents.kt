package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.DashboardData
import com.example.domain.FormatUtils
import com.example.domain.InvestmentEngine
import com.example.domain.MemberExpenseReportEngine
import com.example.domain.PortfolioSummary
import com.example.domain.ReportPeriodPreset
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Compact dark-emerald inner summary card inside the Hero Card.
 * Replaces negative savings-rate rings with an "Over Spent" coral pill when expenses exceed income.
 */
@Composable
fun MonthlySummaryInsetCard(
    monthIncome: Double,
    monthExpense: Double,
    monthNet: Double,
    savingsRate: Double
) {
    val isOverSpent = monthNet < 0.0
    val safeSavedPct = if (isOverSpent || monthIncome <= 0.0) 0 else savingsRate.roundToInt().coerceIn(0, 100)
    val pillBg = if (isOverSpent) Color(0xFFFF6B5E).copy(alpha = 0.20f) else Color(0xFF4EE0B0).copy(alpha = 0.18f)
    val pillBorder = if (isOverSpent) Color(0xFFFF8E80).copy(alpha = 0.45f) else Color(0xFF4EE0B0).copy(alpha = 0.45f)
    val pillText = if (isOverSpent) Color(0xFFFF9B90) else Color(0xFF5CF0BE)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.dash_monthly_summary_title),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp,
                color = Color.White.copy(alpha = 0.92f)
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(1.dp, pillBorder, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
                    .testTag("hero_monthly_status_pill")
            ) {
                Text(
                    text = if (isOverSpent) {
                        stringResource(R.string.dash_monthly_over_spent)
                    } else {
                        stringResource(R.string.dash_monthly_saved_pct, safeSavedPct)
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = pillText,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MonthlyMetricCol(
                label = stringResource(R.string.dash_monthly_income_label),
                value = FormatUtils.money(monthIncome, compact = true),
                valueColor = Color(0xFF4EE0B0),
                modifier = Modifier.weight(1f),
                align = Alignment.Start
            )
            MonthlyMetricCol(
                label = stringResource(R.string.dash_monthly_spent_label),
                value = FormatUtils.money(monthExpense, compact = true),
                valueColor = Color(0xFFFF8E80),
                modifier = Modifier.weight(1f),
                align = Alignment.CenterHorizontally
            )
            MonthlyMetricCol(
                label = stringResource(R.string.dash_monthly_leftover_label),
                value = FormatUtils.money(monthNet, compact = true),
                valueColor = if (isOverSpent) Color(0xFFFF9B90) else Color.White,
                modifier = Modifier.weight(1f),
                align = Alignment.End
            )
        }
    }
}

@Composable
private fun MonthlyMetricCol(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    align: Alignment.Horizontal = Alignment.Start
) {
    Column(
        modifier = modifier,
        horizontalAlignment = align,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.58f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Slim single-line shortcut strip for the Family Member / Staff & Asset Expense Report.
 */
@Composable
fun CompactMemberReportStrip(
    state: AppUiState,
    testTag: String,
    onClick: () -> Unit
) {
    val c = PocketTheme.colors
    val isBusinessWorkspace = state.activeProfile.isBusinessOrWorkWorkspace()
    val thisMonthRange = remember {
        MemberExpenseReportEngine.resolveDateRange(ReportPeriodPreset.THIS_MONTH, "", "")
    }
    val monthSummary = remember(state.txs, state.familyMembers, thisMonthRange) {
        MemberExpenseReportEngine.buildSummary(state.txs, state.familyMembers, thisMonthRange)
    }
    val title = stringResource(
        if (isBusinessWorkspace) R.string.dash_report_business_title
        else R.string.dash_report_family_title
    )
    val generalStr = MemberExpenseReportEngine.formatMinorUnits(monthSummary.generalExpensePaise, compact = true)
    val specificStr = MemberExpenseReportEngine.formatMinorUnits(monthSummary.specificExpensePaise, compact = true)
    val subtitle = stringResource(
        if (isBusinessWorkspace) R.string.dash_report_business_sub
        else R.string.dash_report_family_sub,
        generalStr,
        specificStr
    )

    val cardBg = if (c.isDark) Color(0xFF10221C) else c.paper50
    val cardBorder = if (c.isDark) c.mint.copy(alpha = 0.18f) else c.ink900.copy(alpha = 0.08f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(c.brand500, c.brand700))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isBusinessWorkspace) Icons.Default.Badge else Icons.Default.SupervisedUserCircle,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = c.ink900,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                color = c.ink600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = title,
            tint = if (c.isDark) c.mint else c.brand600,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Crisp Compose Canvas circular progress ring for Bento module cards.
 */
@Composable
fun BentoCircularProgressRing(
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
                text = "${FormatUtils.bn(progressPercent.coerceAtLeast(0.0).roundToInt())}%",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = c.ink900,
                maxLines = 1
            )
            Text(
                text = centerLabel,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 9.sp,
                color = c.ink600,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BentoCardShell(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = PocketTheme.colors
    val cardBg = if (c.isDark) Color(0xFF0F201A) else c.paper50
    val cardBorder = if (c.isDark) Color.White.copy(alpha = 0.09f) else c.ink900.copy(alpha = 0.08f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (c.isDark) {
                    Brush.verticalGradient(listOf(Color(0xFF132922), cardBg))
                } else {
                    Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.06f), cardBg))
                }
            )
            .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = c.ink900,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accentColor.copy(alpha = if (c.isDark) 0.22f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        content()
    }
}

@Composable
private fun BentoPairStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false
) {
    val c = PocketTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 9.5.sp,
            color = c.ink600,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BentoActionChip(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(accentColor.copy(alpha = 0.14f))
            .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(9.dp))
            .padding(vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = accentColor,
            maxLines = 1
        )
    }
}

/**
 * Budgets Bento Grid card with centered circular progress ring and "+ Set Budget" empty CTA.
 */
@Composable
fun BentoBudgetsCard(
    dash: DashboardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val s = dash.summary
    val isOver = s.budgetProgress > 100.0
    val accent = if (isOver) c.coral else if (c.isDark) c.mint else c.brand600

    BentoCardShell(
        title = stringResource(R.string.dash_bento_budgets_title),
        icon = Icons.Default.PieChart,
        accentColor = accent,
        testTag = "bento_card_budgets",
        onClick = onClick,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            BentoCircularProgressRing(
                progressPercent = s.budgetProgress,
                ringColor = accent,
                centerLabel = stringResource(R.string.dash_bento_used_label)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BentoPairStat(
                label = stringResource(R.string.dash_bento_planned_label),
                value = FormatUtils.money(s.budgetTotal, compact = true),
                valueColor = c.ink900,
                modifier = Modifier.weight(1f)
            )
            BentoPairStat(
                label = stringResource(R.string.dash_bento_spent_label),
                value = FormatUtils.money(s.budgetSpent, compact = true),
                valueColor = if (isOver) c.coral else c.ink800,
                modifier = Modifier.weight(1f),
                alignEnd = true
            )
        }
        if (s.activeEventCount > 0) {
            val eventLabel = when {
                s.budgetShowingEventsOnly && s.activeEventCount == 1 ->
                    stringResource(R.string.dash_bento_event_only_one, s.activeEventCount)
                s.budgetShowingEventsOnly ->
                    stringResource(R.string.dash_bento_event_only_many, s.activeEventCount)
                s.activeEventCount == 1 ->
                    stringResource(R.string.dash_bento_event_badge_one, s.activeEventCount)
                else ->
                    stringResource(R.string.dash_bento_event_badge_many, s.activeEventCount)
            }
            Text(
                text = eventLabel,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                color = if (c.isDark) Color(0xFFF2B455) else Color(0xFFB45309),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bento_budgets_event_badge")
            )
        }
        if (dash.budgets.isEmpty()) {
            BentoActionChip(
                label = stringResource(R.string.dash_bento_set_budget),
                accentColor = if (c.isDark) c.mint else c.brand600
            )
        }
    }
}

/**
 * Savings Goals Bento Grid card with warm amber/gold circular progress ring and "+ Add Goal" empty CTA.
 */
@Composable
fun BentoGoalsCard(
    dash: DashboardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val s = dash.summary
    val amberAccent = if (c.isDark) Color(0xFFF2B455) else Color(0xFFD97706)
    val featured = s.pinnedGoalSummary
    val ringProgress = (featured?.progress ?: s.goalProgress).coerceIn(0.0, 100.0)
    val displaySaved = featured?.saved ?: s.goalSaved
    val displayTarget = featured?.target ?: s.goalTarget

    val inactiveNote = when {
        s.achievedGoalCount > 0 && s.pausedGoalCount > 0 ->
            stringResource(R.string.dash_bento_goal_inactive_summary, s.achievedGoalCount, s.pausedGoalCount)
        s.achievedGoalCount > 0 ->
            stringResource(R.string.dash_bento_goal_done_summary, s.achievedGoalCount)
        s.pausedGoalCount > 0 ->
            stringResource(R.string.dash_bento_goal_paused_summary, s.pausedGoalCount)
        else -> null
    }

    BentoCardShell(
        title = stringResource(R.string.dash_bento_goals_title),
        icon = Icons.Default.TrackChanges,
        accentColor = amberAccent,
        testTag = "bento_card_goals",
        onClick = onClick,
        modifier = modifier
    ) {
        if (featured != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (featured.isPinned) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = stringResource(R.string.dash_bento_goal_pinned_desc),
                        tint = amberAccent,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = featured.name,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = c.ink900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            BentoCircularProgressRing(
                progressPercent = ringProgress,
                ringColor = amberAccent,
                centerLabel = stringResource(R.string.dash_bento_reached_label)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BentoPairStat(
                label = stringResource(R.string.dash_bento_saved_label),
                value = FormatUtils.money(displaySaved, compact = true),
                valueColor = amberAccent,
                modifier = Modifier.weight(1f)
            )
            BentoPairStat(
                label = stringResource(R.string.dash_bento_target_label),
                value = FormatUtils.money(displayTarget, compact = true),
                valueColor = c.ink800,
                modifier = Modifier.weight(1f),
                alignEnd = true
            )
        }
        when {
            featured != null && featured.isPinned && s.activeGoalCount > 1 -> {
                Text(
                    text = stringResource(R.string.dash_bento_goal_more_active, s.activeGoalCount - 1),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.sp,
                    color = c.ink600,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            featured == null && s.activeGoalCount > 1 -> {
                Text(
                    text = buildString {
                        append(stringResource(R.string.dash_bento_goal_active_count_many, s.activeGoalCount))
                        if (!inactiveNote.isNullOrBlank()) {
                            append(" · ")
                            append(inactiveNote)
                        }
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.sp,
                    color = c.ink600,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            s.activeGoalCount == 0 -> {
                if (!inactiveNote.isNullOrBlank()) {
                    Text(
                        text = inactiveNote,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.sp,
                        color = c.ink600,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BentoActionChip(
                    label = stringResource(R.string.dash_bento_add_goal),
                    accentColor = amberAccent
                )
            }
        }
    }
}

/**
 * Debts & Dues Bento Grid card displaying You Receive, You Owe, and Net line.
 */
@Composable
fun BentoDebtsCard(
    dash: DashboardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val s = dash.summary
    val accent = if (s.overdueCount > 0) c.coral else Color(0xFFE06C75)
    val netPositive = s.netDebt >= 0.0
    val netLabel = if (netPositive) {
        stringResource(R.string.dash_bento_net_owed, FormatUtils.money(abs(s.netDebt), compact = true))
    } else {
        stringResource(R.string.dash_bento_net_owe, FormatUtils.money(abs(s.netDebt), compact = true))
    }

    BentoCardShell(
        title = stringResource(R.string.dash_bento_debts_title),
        icon = Icons.Default.WarningAmber,
        accentColor = accent,
        testTag = "bento_card_debts",
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BentoPairStat(
                label = stringResource(R.string.dash_bento_you_receive),
                value = FormatUtils.money(s.receivable, compact = true),
                valueColor = if (c.isDark) c.mint else c.brand600,
                modifier = Modifier.weight(1f)
            )
            BentoPairStat(
                label = stringResource(R.string.dash_bento_you_owe),
                value = FormatUtils.money(s.payable, compact = true),
                valueColor = c.coral,
                modifier = Modifier.weight(1f),
                alignEnd = true
            )
        }
        HorizontalDivider(color = if (c.isDark) Color.White.copy(alpha = 0.08f) else c.ink900.copy(alpha = 0.07f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = netLabel,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (netPositive) (if (c.isDark) c.mint else c.brand700) else c.coral,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (s.overdueCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.coral.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dash_bento_overdue_count, FormatUtils.bn(s.overdueCount)),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = c.coral,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Split & Shares Bento Grid card displaying Group Spend, You Get Back, and settlement status pill.
 */
@Composable
fun BentoSplitCard(
    dash: DashboardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val s = dash.summary
    val groupSpend = remember(dash.groups) { dash.groups.sumOf { it.totalExpense } }
    val youGetBack = remember(dash.groups) { max(0.0, dash.groups.sumOf { it.myNet }) }
    val isUnsettled = s.splitUnsettled > 0.5
    val accent = if (c.isDark) Color(0xFF4EE0B0) else Color(0xFF0E7490)
    val pillColor = if (isUnsettled) (if (c.isDark) Color(0xFFF2B455) else Color(0xFFB45309)) else (if (c.isDark) c.mint else c.brand600)

    BentoCardShell(
        title = stringResource(R.string.dash_bento_split_title),
        icon = Icons.Default.Groups,
        accentColor = accent,
        testTag = "bento_card_split",
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BentoPairStat(
                label = stringResource(R.string.dash_bento_group_spend),
                value = FormatUtils.money(groupSpend, compact = true),
                valueColor = c.ink900,
                modifier = Modifier.weight(1f)
            )
            BentoPairStat(
                label = stringResource(R.string.dash_bento_you_get_back),
                value = FormatUtils.money(youGetBack, compact = true),
                valueColor = if (c.isDark) c.mint else c.brand600,
                modifier = Modifier.weight(1f),
                alignEnd = true
            )
        }
        HorizontalDivider(color = if (c.isDark) Color.White.copy(alpha = 0.08f) else c.ink900.copy(alpha = 0.07f))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillColor.copy(alpha = 0.14f))
                .border(1.dp, pillColor.copy(alpha = 0.30f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = if (isUnsettled) {
                    stringResource(R.string.dash_bento_unsettled_amt, FormatUtils.money(s.splitUnsettled, compact = true))
                } else {
                    stringResource(R.string.dash_bento_everything_settled)
                },
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = pillColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact Investments Bento card (renders cleanly as a balanced horizontal card when odd-count solo
 * or as a standard half-width card when paired).
 */
@Composable
fun BentoInvestmentsCard(
    portfolio: PortfolioSummary,
    holdingCount: Int,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val isProfit = portfolio.netGainLossPaise >= 0L
    val accent = if (isProfit) (if (c.isDark) c.mint else c.brand600) else c.coral
    val valueStr = MemberExpenseReportEngine.formatMinorUnits(portfolio.totalCurrentValuePaise, compact = true)
    val investedStr = MemberExpenseReportEngine.formatMinorUnits(portfolio.totalInvestedPaise, compact = true)
    val plSign = if (isProfit) "+" else "−"
    val plStr = "$plSign${MemberExpenseReportEngine.formatMinorUnits(abs(portfolio.netGainLossPaise), compact = true)}"

    BentoCardShell(
        title = stringResource(R.string.dash_bento_investments_title),
        icon = Icons.AutoMirrored.Filled.TrendingUp,
        accentColor = accent,
        testTag = "bento_card_investments",
        onClick = onClick,
        modifier = modifier
    ) {
        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BentoPairStat(
                    label = stringResource(R.string.dash_bento_inv_value),
                    value = valueStr,
                    valueColor = c.ink900,
                    modifier = Modifier.weight(1f)
                )
                BentoPairStat(
                    label = stringResource(R.string.dash_bento_inv_invested),
                    value = investedStr,
                    valueColor = c.ink700,
                    modifier = Modifier.weight(1f)
                )
                Column(horizontalAlignment = Alignment.End) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.15f))
                            .border(1.dp, accent.copy(alpha = 0.30f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (holdingCount == 0) {
                                stringResource(R.string.dash_bento_add_investment)
                            } else {
                                "$plStr (${InvestmentEngine.formatSignedPercent(portfolio.netGainLossPercent)})"
                            },
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = accent,
                            maxLines = 1
                        )
                    }
                    if (holdingCount > 0) {
                        Text(
                            text = stringResource(R.string.dash_bento_inv_holdings, holdingCount),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 9.5.sp,
                            color = c.ink600,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BentoPairStat(
                    label = stringResource(R.string.dash_bento_inv_value),
                    value = valueStr,
                    valueColor = c.ink900,
                    modifier = Modifier.weight(1f)
                )
                BentoPairStat(
                    label = stringResource(R.string.dash_bento_inv_invested),
                    value = investedStr,
                    valueColor = c.ink700,
                    modifier = Modifier.weight(1f),
                    alignEnd = true
                )
            }
            HorizontalDivider(color = if (c.isDark) Color.White.copy(alpha = 0.08f) else c.ink900.copy(alpha = 0.07f))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (holdingCount == 0) {
                        stringResource(R.string.dash_bento_add_investment)
                    } else {
                        "$plStr (${InvestmentEngine.formatSignedPercent(portfolio.netGainLossPercent)})"
                    },
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = accent,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Single tabbed card combining "Where it went" (Top 3 categories + interactive Donut) and
 * "Last 14 days" (Income vs Expense trend chart).
 */
@Composable
fun UnifiedInsightsCard(
    dash: DashboardData,
    onSelectCategorySheet: (Int) -> Unit,
    onOpenFullInsights: () -> Unit
) {
    val c = PocketTheme.colors
    var activeTab by remember { mutableStateOf("where") } // "where" | "trend"
    val monthTotalPaise = remember(dash.monthExpense) {
        MemberExpenseReportEngine.toMinorUnits(dash.monthExpense)
    }

    Panel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.dash_unified_insights_title),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = c.ink900
            )
            Text(
                text = stringResource(
                    if (activeTab == "where") R.string.dash_insights_where_sub
                    else R.string.dash_insights_trend_sub
                ),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 10.sp,
                color = c.ink600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        SegmentedControl(
            value = activeTab,
            onChange = { activeTab = it },
            options = listOf(
                SegmentOption("where", stringResource(R.string.dash_insights_tab_where)),
                SegmentOption("trend", stringResource(R.string.dash_insights_tab_trend))
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("unified_insights_toggle")
        )

        Spacer(modifier = Modifier.height(12.dp))

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
            },
            label = "unified_insights_tab"
        ) { tab ->
            if (tab == "where") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (dash.categorySplit.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectCategorySheet(CATEGORY_SHEET_ALL_ID) }
                                .padding(vertical = 2.dp)
                                .testTag("where_it_went_donut_btn")
                        ) {
                            DonutChart(
                                data = dash.categorySplit,
                                centerContent = {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = stringResource(R.string.dash_insights_spent_center),
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 9.5.sp,
                                            color = c.ink600
                                        )
                                        Text(
                                            text = MemberExpenseReportEngine.formatMinorUnits(monthTotalPaise, compact = true),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp,
                                            color = c.ink900
                                        )
                                    }
                                }
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            dash.categorySplit.take(3).forEach { slice ->
                                val slicePaise = remember(slice.value) {
                                    MemberExpenseReportEngine.toMinorUnits(slice.value)
                                }
                                val sliceBp = remember(slicePaise, monthTotalPaise) {
                                    MemberExpenseReportEngine.shareBasisPoints(slicePaise, monthTotalPaise)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectCategorySheet(slice.id) }
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("where_it_went_cat_row_${slice.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColor(slice.color))
                                    )
                                    Text(
                                        text = slice.name,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 12.sp,
                                        color = c.ink700,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = MemberExpenseReportEngine.formatMinorUnits(slicePaise, compact = true),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = c.ink900
                                    )
                                    Text(
                                        text = MemberExpenseReportEngine.formatBasisPointsPct(sliceBp),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 10.5.sp,
                                        color = c.ink600,
                                        modifier = Modifier.width(42.dp),
                                        textAlign = TextAlign.End
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = stringResource(R.string.dash_insights_open_cat_desc, slice.name),
                                        tint = c.ink600.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectCategorySheet(CATEGORY_SHEET_ALL_ID) }
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("where_it_went_all_cats_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.dash_insights_view_all_cats,
                                        FormatUtils.bn(dash.categorySplit.size)
                                    ),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (c.isDark) c.mint else c.brand600
                                )
                            }
                        }
                    } else if (monthTotalPaise > 0L) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectCategorySheet(CATEGORY_SHEET_ALL_ID) }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("where_it_went_uncategorized_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Uncategorized spending this month",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = c.ink900
                                )
                                Text(
                                    text = "${MemberExpenseReportEngine.formatMinorUnits(monthTotalPaise)} · Tap to assign categories",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.ink600
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Inspect uncategorized expenses",
                                tint = c.brand600,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        EmptyStateBox(
                            title = "No spending yet this month",
                            sub = "Add an expense and the breakdown appears here",
                            iconName = "folder"
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TrendChart(data = dash.trend)
                    HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenFullInsights)
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("unified_insights_full_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.dash_insights_full_cta),
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (c.isDark) c.mint else c.brand600
                        )
                    }
                }
            }
        }
    }
}
