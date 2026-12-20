package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.InvestmentEntity
import com.example.domain.FormatUtils
import com.example.domain.InvestmentEngine
import com.example.domain.InvestmentSummary
import com.example.domain.TimelinePoint
import com.example.ui.components.BadgeTone
import com.example.ui.components.BtnSize
import com.example.ui.components.BtnVariant
import com.example.ui.components.Panel
import com.example.ui.components.PocketBadge
import com.example.ui.components.PocketBtn
import com.example.ui.components.PocketDateInput
import com.example.ui.components.PocketField
import com.example.ui.components.PocketInput
import com.example.ui.components.PocketModal
import com.example.ui.components.PocketSelect
import com.example.ui.components.SegmentOption
import com.example.ui.components.SegmentedControl
import com.example.ui.components.SelectOption
import com.example.ui.components.isValidYmdDate
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.ToastKind
import com.example.viewmodel.adjustInvestmentCashFlow
import com.example.viewmodel.deleteInvestmentWithUndo
import com.example.viewmodel.logInvestmentValuation
import com.example.viewmodel.observeInvestmentsWithValuations
import com.example.viewmodel.saveInvestment

@Composable
private fun assetTypeLabel(assetType: String): String = when (assetType.lowercase()) {
    "all" -> stringResource(R.string.inv_asset_all)
    "stock" -> stringResource(R.string.inv_asset_stock)
    "mutual_fund" -> stringResource(R.string.inv_asset_mutual_fund)
    "gold" -> stringResource(R.string.inv_asset_gold)
    "property" -> stringResource(R.string.inv_asset_property)
    "fd_rd" -> stringResource(R.string.inv_asset_fd_rd)
    else -> stringResource(R.string.inv_asset_other)
}

private fun assetTypeIcon(assetType: String): ImageVector = when (assetType.lowercase()) {
    "stock" -> Icons.Default.ShowChart
    "mutual_fund" -> Icons.Default.PieChart
    "gold" -> Icons.Default.Diamond
    "property" -> Icons.Default.HomeWork
    "fd_rd" -> Icons.Default.Savings
    else -> Icons.Default.AccountBalance
}

@Composable
fun InvestmentsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val invFlow = remember(viewModel) { viewModel.observeInvestmentsWithValuations() }
    val allSummaries by invFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var activeTab by remember { mutableStateOf("portfolio") }
    var editorOpen by remember { mutableStateOf(false) }
    var editingEntity by remember { mutableStateOf<InvestmentEntity?>(null) }
    var logValueTarget by remember { mutableStateOf<InvestmentEntity?>(null) }
    var cashFlowTarget by remember { mutableStateOf<InvestmentEntity?>(null) }
    var deleteCandidate by remember { mutableStateOf<InvestmentSummary?>(null) }

    // Insights filter state
    var assetFilter by remember { mutableStateOf("all") }
    var perfFilter by remember { mutableStateOf("all") }
    var timeframe by remember { mutableStateOf("ALL") }

    val portfolioSummary = remember(allSummaries) {
        InvestmentEngine.computePortfolioSummary(allSummaries)
    }

    val filteredSummaries = remember(allSummaries, assetFilter, perfFilter) {
        InvestmentEngine.filterSummaries(allSummaries, assetType = assetFilter, performance = perfFilter)
    }
    val filteredPortfolio = remember(filteredSummaries) {
        InvestmentEngine.computePortfolioSummary(filteredSummaries)
    }
    val timelinePoints = remember(filteredSummaries, timeframe) {
        InvestmentEngine.buildTimelinePoints(filteredSummaries, timeframe)
    }
    val historyRows = remember(filteredSummaries, timeframe) {
        InvestmentEngine.filterValuationsByTimeframe(filteredSummaries, timeframe)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Dark-emerald & mint portfolio header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        colors = if (c.isDark) {
                            listOf(Color(0xFF0E2920), Color(0xFF091A14))
                        } else {
                            listOf(c.brand600, c.brand800)
                        }
                    )
                )
                .border(
                    1.dp,
                    if (c.isDark) c.mint.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.16f),
                    RoundedCornerShape(22.dp)
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.inv_screen_title),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.inv_screen_subtitle),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                    PocketBtn(
                        text = stringResource(R.string.inv_new_button),
                        variant = BtnVariant.AMBER,
                        size = BtnSize.SM,
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = {
                            editingEntity = null
                            editorOpen = true
                        },
                        testTag = "inv_add_button"
                    )
                }

                // 3-stat portfolio summary strip
                val isProfit = portfolioSummary.netGainLossPaise >= 0L
                val plColor = if (isProfit) Color(0xFF52E0A1) else Color(0xFFFF8A7E)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.inv_total_invested),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = InvestmentEngine.formatPaise(portfolioSummary.totalInvestedPaise, compact = true),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color.White
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.inv_current_value),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = InvestmentEngine.formatPaise(portfolioSummary.totalCurrentValuePaise, compact = true),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color.White
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(plColor.copy(alpha = 0.14f))
                            .border(1.dp, plColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.inv_net_pl),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            text = "${InvestmentEngine.formatSignedPaise(portfolioSummary.netGainLossPaise)} (${InvestmentEngine.formatSignedPercent(portfolioSummary.netGainLossPercent)})",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = plColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Portfolio / Insights segmented toggle
        SegmentedControl(
            value = activeTab,
            onChange = { activeTab = it },
            options = listOf(
                SegmentOption("portfolio", stringResource(R.string.inv_tab_portfolio)),
                SegmentOption("insights", stringResource(R.string.inv_tab_insights))
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inv_tab_selector")
        )

        if (activeTab == "portfolio") {
            if (allSummaries.isEmpty()) {
                Panel {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(c.brand600.copy(alpha = if (c.isDark) 0.22f else 0.12f))
                                .border(1.dp, c.mint.copy(alpha = 0.3f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = if (c.isDark) c.mint else c.brand600,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.inv_empty_title),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = c.ink900,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.inv_empty_body),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.5.sp,
                            color = c.ink600,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        PocketBtn(
                            text = stringResource(R.string.inv_empty_cta),
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            onClick = {
                                editingEntity = null
                                editorOpen = true
                            },
                            testTag = "inv_empty_cta"
                        )
                    }
                }
            } else {
                allSummaries.forEach { summary ->
                    val inv = summary.investment
                    val isGain = summary.gainLossPaise >= 0L
                    val gainColor = if (isGain) (if (c.isDark) c.mint else c.brand600) else c.coral
                    val linkedSipName = inv.recurringPaymentId?.let { rid ->
                        state.recurringPayments.find { it.id == rid }?.name
                    }

                    Panel(modifier = Modifier.testTag("inv_card_${inv.id}")) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(c.brand600.copy(alpha = if (c.isDark) 0.24f else 0.12f))
                                        .border(1.dp, c.mint.copy(alpha = 0.28f), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = assetTypeIcon(inv.assetType),
                                        contentDescription = assetTypeLabel(inv.assetType),
                                        tint = if (c.isDark) c.mint else c.brand600,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = inv.name,
                                        fontFamily = SoraFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = c.ink900,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        PocketBadge(text = assetTypeLabel(inv.assetType), tone = BadgeTone.BRAND)
                                        if (!linkedSipName.isNullOrBlank()) {
                                            PocketBadge(
                                                text = stringResource(R.string.inv_sip_linked_badge, linkedSipName),
                                                tone = BadgeTone.WARN
                                            )
                                        }
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = InvestmentEngine.formatPaise(inv.currentValuePaise),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = c.ink900
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(gainColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${InvestmentEngine.formatSignedPaise(summary.gainLossPaise)} (${InvestmentEngine.formatSignedPercent(summary.gainLossPercent)})",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp,
                                            color = gainColor
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.inv_invested_label,
                                        InvestmentEngine.formatPaise(inv.investedPaise)
                                    ),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.ink600
                                )
                                if (inv.unitsMilli > 0L) {
                                    Text(
                                        text = "· ${stringResource(R.string.inv_units_label, InvestmentEngine.formatUnitsForInput(inv.unitsMilli))}",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.5.sp,
                                        color = c.ink600
                                    )
                                }
                                if (!inv.lastValuationDate.isNullOrBlank()) {
                                    Text(
                                        text = "· ${stringResource(R.string.inv_last_checked, FormatUtils.formatDate(inv.lastValuationDate, true))}",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.sp,
                                        color = c.ink600,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PocketBtn(
                                        text = stringResource(R.string.inv_log_value_button),
                                        size = BtnSize.SM,
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Default.Update,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        onClick = { logValueTarget = inv },
                                        testTag = "inv_log_value_${inv.id}"
                                    )
                                    PocketBtn(
                                        text = stringResource(R.string.inv_add_money_button),
                                        size = BtnSize.SM,
                                        variant = BtnVariant.OUTLINE,
                                        onClick = { cashFlowTarget = inv },
                                        testTag = "inv_add_money_${inv.id}"
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = {
                                            editingEntity = inv
                                            editorOpen = true
                                        },
                                        modifier = Modifier.testTag("inv_edit_${inv.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.inv_edit_desc),
                                            tint = c.ink700,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { deleteCandidate = summary },
                                        modifier = Modifier.testTag("inv_delete_${inv.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = stringResource(R.string.inv_delete_desc),
                                            tint = c.coral,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // INSIGHTS TAB
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.inv_insights_filters_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.ink900
                    )
                    // Asset Type Chips
                    val assetOptions = remember { listOf("all") + InvestmentEngine.ASSET_TYPES }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(assetOptions) { typeKey ->
                            val selected = assetFilter == typeKey
                            InvestmentFilterChip(
                                label = assetTypeLabel(typeKey),
                                selected = selected,
                                onClick = { assetFilter = typeKey }
                            )
                        }
                    }
                    // Performance Chips + Timeframe Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InvestmentFilterChip(
                            label = stringResource(R.string.inv_perf_all),
                            selected = perfFilter == "all",
                            onClick = { perfFilter = "all" }
                        )
                        InvestmentFilterChip(
                            label = stringResource(R.string.inv_perf_profit),
                            selected = perfFilter == "profit",
                            onClick = { perfFilter = "profit" }
                        )
                        InvestmentFilterChip(
                            label = stringResource(R.string.inv_perf_loss),
                            selected = perfFilter == "loss",
                            onClick = { perfFilter = "loss" }
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(InvestmentEngine.TIMEFRAMES) { tf ->
                            val tfLabel = when (tf) {
                                "1M" -> stringResource(R.string.inv_tf_1m)
                                "3M" -> stringResource(R.string.inv_tf_3m)
                                "6M" -> stringResource(R.string.inv_tf_6m)
                                "1Y" -> stringResource(R.string.inv_tf_1y)
                                else -> stringResource(R.string.inv_tf_all)
                            }
                            InvestmentFilterChip(
                                label = tfLabel,
                                selected = timeframe == tf,
                                onClick = { timeframe = tf }
                            )
                        }
                    }
                }
            }

            if (filteredSummaries.isEmpty()) {
                Panel {
                    Text(
                        text = stringResource(R.string.inv_insights_no_match),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 13.sp,
                        color = c.ink600,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                // Performance Timeline Chart
                Panel {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val peakPt = timelinePoints.find { it.isPeak }
                        val dipPt = timelinePoints.find { it.isDip }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.inv_insights_chart_title),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = c.ink900
                            )
                            Text(
                                text = InvestmentEngine.formatPaise(filteredPortfolio.totalCurrentValuePaise, compact = true),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (c.isDark) c.mint else c.brand700
                            )
                        }

                        if (timelinePoints.size < 2) {
                            Text(
                                text = stringResource(R.string.inv_insights_chart_empty),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.sp,
                                color = c.ink600,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            InvestmentTimelineChart(
                                points = timelinePoints,
                                lineColor = if (c.isDark) c.mint else c.brand600,
                                peakColor = Color(0xFF52E0A1),
                                dipColor = c.coral,
                                gridColor = c.ink900.copy(alpha = 0.08f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = FormatUtils.formatDate(timelinePoints.first().date, true),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 10.5.sp,
                                    color = c.ink600
                                )
                                Text(
                                    text = FormatUtils.formatDate(timelinePoints.last().date, true),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 10.5.sp,
                                    color = c.ink600
                                )
                            }
                            if (peakPt != null || dipPt != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    peakPt?.let { p ->
                                        PocketBadge(
                                            text = stringResource(
                                                R.string.inv_insights_peak,
                                                "${InvestmentEngine.formatPaise(p.valuePaise, compact = true)} (${FormatUtils.formatDate(p.date, true)})"
                                            ),
                                            tone = BadgeTone.GOOD
                                        )
                                    }
                                    dipPt?.let { d ->
                                        PocketBadge(
                                            text = stringResource(
                                                R.string.inv_insights_dip,
                                                "${InvestmentEngine.formatPaise(d.valuePaise, compact = true)} (${FormatUtils.formatDate(d.date, true)})"
                                            ),
                                            tone = BadgeTone.BAD
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Best & Worst Performer cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    filteredPortfolio.bestPerformer?.let { best ->
                        PerformerCard(
                            title = stringResource(R.string.inv_insights_best_title),
                            summary = best,
                            accent = if (c.isDark) c.mint else c.brand600,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    filteredPortfolio.worstPerformer?.let { worst ->
                        PerformerCard(
                            title = stringResource(R.string.inv_insights_worst_title),
                            summary = worst,
                            accent = c.coral,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Chronological Valuation Checkpoint History
                Panel {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.inv_insights_history_title),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = c.ink900
                        )
                        if (historyRows.isEmpty()) {
                            Text(
                                text = stringResource(R.string.inv_insights_history_empty),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.sp,
                                color = c.ink600
                            )
                        } else {
                            historyRows.forEachIndexed { idx, row ->
                                if (idx > 0) {
                                    HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                                }
                                val glColor = if (row.gainLossPaise >= 0L) (if (c.isDark) c.mint else c.brand600) else c.coral
                                val deltaColor = if (row.deltaPaise >= 0L) (if (c.isDark) c.mint else c.brand600) else c.coral
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = row.investmentName,
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                color = c.ink900,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${FormatUtils.formatDate(row.entity.date, true)} · ${stringResource(R.string.inv_invested_label, InvestmentEngine.formatPaise(row.entity.investedPaise))}",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = InvestmentEngine.formatPaise(row.entity.valuePaise),
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = c.ink900
                                            )
                                            Text(
                                                text = "${InvestmentEngine.formatSignedPaise(row.gainLossPaise)} (${InvestmentEngine.formatSignedPercent(row.gainLossPercent)})",
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.5.sp,
                                                color = glColor
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (row.hasPrevious) {
                                                stringResource(
                                                    R.string.inv_insights_vs_prev,
                                                    InvestmentEngine.formatSignedPaise(row.deltaPaise),
                                                    InvestmentEngine.formatSignedPercent(row.deltaPercent)
                                                )
                                            } else {
                                                stringResource(R.string.inv_insights_first_check)
                                            },
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 10.5.sp,
                                            color = if (row.hasPrevious) deltaColor else c.ink600
                                        )
                                        if (!row.entity.note.isNullOrBlank()) {
                                            Text(
                                                text = row.entity.note,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 10.5.sp,
                                                color = c.ink600,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(start = 8.dp)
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
    }

    if (editorOpen) {
        InvestmentEditorModal(
            editing = editingEntity,
            state = state,
            onClose = {
                editorOpen = false
                editingEntity = null
            },
            onSave = { name, assetType, linkedAccId, sipId, investedPaise, currentValuePaise, unitsMilli, note ->
                viewModel.saveInvestment(
                    editing = editingEntity,
                    name = name,
                    assetType = assetType,
                    linkedAccountId = linkedAccId,
                    recurringPaymentId = sipId,
                    investedPaise = investedPaise,
                    currentValuePaise = currentValuePaise,
                    unitsMilli = unitsMilli,
                    note = note,
                    onSuccess = {
                        editorOpen = false
                        editingEntity = null
                    }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    logValueTarget?.let { inv ->
        LogValuationModal(
            investment = inv,
            onClose = { logValueTarget = null },
            onSave = { date, valuePaise, note ->
                viewModel.logInvestmentValuation(
                    investment = inv,
                    date = date,
                    marketValuePaise = valuePaise,
                    note = note,
                    onSuccess = { logValueTarget = null }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    cashFlowTarget?.let { inv ->
        InvestmentCashFlowModal(
            investment = inv,
            state = state,
            onClose = { cashFlowTarget = null },
            onSubmit = { isWithdraw, amountPaise, accId, date, note ->
                viewModel.adjustInvestmentCashFlow(
                    investment = inv,
                    isWithdraw = isWithdraw,
                    amountPaise = amountPaise,
                    accountId = accId,
                    date = date,
                    note = note,
                    onSuccess = { cashFlowTarget = null }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    deleteCandidate?.let { summary ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = if (c.isDark) Color(0xFF10211B) else c.paper50,
            title = {
                Text(
                    text = stringResource(R.string.inv_delete_confirm_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = c.ink900
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.inv_delete_confirm_body,
                        summary.investment.name,
                        InvestmentEngine.formatPaise(summary.investment.currentValuePaise),
                        summary.valuationsAsc.size
                    ),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 13.sp,
                    color = c.ink700
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteInvestmentWithUndo(summary)
                        deleteCandidate = null
                    },
                    modifier = Modifier.testTag("inv_confirm_delete_button")
                ) {
                    Text(
                        text = stringResource(R.string.inv_delete_confirm_cta),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = c.coral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text(
                        text = stringResource(R.string.inv_cancel_button),
                        fontFamily = PlusJakartaFontFamily,
                        color = c.ink600
                    )
                }
            }
        )
    }
}

@Composable
private fun InvestmentFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = PocketTheme.colors
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) c.brand600.copy(alpha = if (c.isDark) 0.30f else 0.16f)
                else c.paper200.copy(alpha = 0.6f)
            )
            .border(
                1.dp,
                if (selected) (if (c.isDark) c.mint else c.brand600) else c.ink900.copy(alpha = 0.10f),
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 11.5.sp,
            color = if (selected) (if (c.isDark) c.mint else c.brand700) else c.ink700
        )
    }
}

@Composable
private fun PerformerCard(
    title: String,
    summary: InvestmentSummary,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    Panel(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 10.5.sp,
                color = c.ink600
            )
            Text(
                text = summary.investment.name,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = c.ink900,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = InvestmentEngine.formatSignedPercent(summary.gainLossPercent),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = accent
            )
            Text(
                text = InvestmentEngine.formatSignedPaise(summary.gainLossPaise),
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 11.sp,
                color = c.ink700
            )
        }
    }
}

@Composable
private fun InvestmentTimelineChart(
    points: List<TimelinePoint>,
    lineColor: Color,
    peakColor: Color,
    dipColor: Color,
    gridColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(12.dp))
    ) {
        val w = size.width
        val h = size.height
        val padX = 14f
        val padY = 18f
        val usableW = (w - padX * 2f).coerceAtLeast(1f)
        val usableH = (h - padY * 2f).coerceAtLeast(1f)

        val minVal = points.minOf { it.valuePaise }
        val maxVal = points.maxOf { it.valuePaise }
        val range = (maxVal - minVal).coerceAtLeast(1L)

        // Subtle horizontal gridlines
        for (step in 0..2) {
            val y = padY + (usableH * step / 2f)
            drawLine(
                color = gridColor,
                start = Offset(padX, y),
                end = Offset(w - padX, y),
                strokeWidth = 1.5f
            )
        }

        val coords = points.mapIndexed { idx, pt ->
            val x = padX + if (points.size > 1) usableW * idx / (points.size - 1) else usableW / 2f
            val ratio = if (maxVal == minVal) 0.5f else (pt.valuePaise - minVal).toFloat() / range.toFloat()
            val y = padY + usableH * (1f - ratio)
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                lineTo(coords[i].x, coords[i].y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, h - padY)
            lineTo(coords.first().x, h - padY)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f))
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        coords.forEachIndexed { idx, ptOffset ->
            val pt = points[idx]
            val dotColor = when {
                pt.isPeak -> peakColor
                pt.isDip -> dipColor
                else -> lineColor
            }
            val radius = if (pt.isPeak || pt.isDip) 9f else 5f
            drawCircle(color = dotColor, radius = radius, center = ptOffset)
            if (pt.isPeak || pt.isDip) {
                drawCircle(color = dotColor.copy(alpha = 0.25f), radius = 16f, center = ptOffset)
            }
        }
    }
}

@Composable
private fun InvestmentEditorModal(
    editing: InvestmentEntity?,
    state: AppUiState,
    onClose: () -> Unit,
    onSave: (
        name: String,
        assetType: String,
        linkedAccountId: Int?,
        recurringPaymentId: Int?,
        investedPaise: Long,
        currentValuePaise: Long,
        unitsMilli: Long,
        note: String?
    ) -> Unit,
    onValidationError: (String) -> Unit
) {
    val isEditing = editing != null
    val formKey = editing?.id ?: -1

    var name by remember(formKey) { mutableStateOf(editing?.name ?: "") }
    var assetType by remember(formKey) { mutableStateOf(editing?.assetType ?: "mutual_fund") }
    var linkedAccountId by remember(formKey) { mutableStateOf(editing?.linkedAccountId) }
    var linkedSipId by remember(formKey) { mutableStateOf(editing?.recurringPaymentId) }
    var investedText by remember(formKey) {
        mutableStateOf(editing?.let { InvestmentEngine.formatPaiseForInput(it.investedPaise) } ?: "")
    }
    var currentValText by remember(formKey) {
        mutableStateOf(editing?.let { InvestmentEngine.formatPaiseForInput(it.currentValuePaise) } ?: "")
    }
    var unitsText by remember(formKey) {
        mutableStateOf(editing?.let { InvestmentEngine.formatUnitsForInput(it.unitsMilli) } ?: "")
    }
    var note by remember(formKey) { mutableStateOf(editing?.note ?: "") }

    val errName = stringResource(R.string.inv_err_name_required)
    val errAmount = stringResource(R.string.inv_err_invalid_amount)
    val errUnits = stringResource(R.string.inv_err_invalid_units)
    val noAccLabel = stringResource(R.string.inv_linked_account_none)
    val noSipLabel = stringResource(R.string.inv_linked_sip_none)

    val assetOptions = listOf(
        SelectOption("stock", stringResource(R.string.inv_asset_stock)),
        SelectOption("mutual_fund", stringResource(R.string.inv_asset_mutual_fund)),
        SelectOption("gold", stringResource(R.string.inv_asset_gold)),
        SelectOption("property", stringResource(R.string.inv_asset_property)),
        SelectOption("fd_rd", stringResource(R.string.inv_asset_fd_rd)),
        SelectOption("other", stringResource(R.string.inv_asset_other))
    )
    val accountOptions = remember(state.accounts, noAccLabel) {
        listOf(SelectOption<Int?>(null, noAccLabel)) + state.accounts.map { SelectOption<Int?>(it.id, it.name) }
    }
    val sipOptions = remember(state.recurringPayments, noSipLabel) {
        listOf(SelectOption<Int?>(null, noSipLabel)) +
            state.recurringPayments.filter { !it.direction.equals("income", ignoreCase = true) }
                .map { SelectOption<Int?>(it.id, "${it.name} (${FormatUtils.money(it.amount)})") }
    }

    PocketModal(
        open = true,
        onClose = onClose,
        title = stringResource(if (isEditing) R.string.inv_edit_title else R.string.inv_create_title),
        sub = stringResource(R.string.inv_editor_subtitle),
        footer = {
            PocketBtn(
                text = stringResource(R.string.inv_cancel_button),
                variant = BtnVariant.GHOST,
                onClick = onClose
            )
            PocketBtn(
                text = stringResource(if (isEditing) R.string.inv_update_button else R.string.inv_save_button),
                testTag = "inv_save_button",
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        onValidationError(errName)
                        return@PocketBtn
                    }
                    val invPaise = InvestmentEngine.parseAmountPaise(investedText)
                    val valPaise = InvestmentEngine.parseAmountPaise(currentValText)
                    if (invPaise == null || valPaise == null) {
                        onValidationError(errAmount)
                        return@PocketBtn
                    }
                    val unitsMilli = InvestmentEngine.parseUnitsMilli(unitsText)
                    if (unitsMilli == null) {
                        onValidationError(errUnits)
                        return@PocketBtn
                    }
                    onSave(
                        cleanName,
                        assetType,
                        linkedAccountId,
                        linkedSipId,
                        invPaise,
                        valPaise,
                        unitsMilli,
                        note.trim().takeIf { it.isNotEmpty() }
                    )
                }
            )
        }
    ) {
        PocketField(label = stringResource(R.string.inv_name_label)) {
            PocketInput(
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.inv_name_placeholder),
                modifier = Modifier.testTag("inv_name_input")
            )
        }
        PocketField(label = stringResource(R.string.inv_asset_type_label)) {
            PocketSelect(value = assetType, onValueChange = { assetType = it }, options = assetOptions)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketField(
                label = stringResource(R.string.inv_initial_invested_label),
                modifier = Modifier.weight(1f)
            ) {
                PocketInput(
                    value = investedText,
                    onValueChange = { investedText = it },
                    placeholder = stringResource(R.string.inv_initial_invested_placeholder),
                    leadingText = FormatUtils.currencySymbol(),
                    keyboardType = KeyboardType.Decimal,
                    autoCapitalize = false,
                    modifier = Modifier.testTag("inv_invested_input")
                )
            }
            PocketField(
                label = stringResource(R.string.inv_current_value_label),
                modifier = Modifier.weight(1f)
            ) {
                PocketInput(
                    value = currentValText,
                    onValueChange = { currentValText = it },
                    placeholder = stringResource(R.string.inv_current_value_placeholder),
                    leadingText = FormatUtils.currencySymbol(),
                    keyboardType = KeyboardType.Decimal,
                    autoCapitalize = false,
                    modifier = Modifier.testTag("inv_value_input")
                )
            }
        }
        PocketField(label = stringResource(R.string.inv_linked_account_label)) {
            PocketSelect(value = linkedAccountId, onValueChange = { linkedAccountId = it }, options = accountOptions)
        }
        PocketField(label = stringResource(R.string.inv_linked_sip_label)) {
            PocketSelect(value = linkedSipId, onValueChange = { linkedSipId = it }, options = sipOptions)
        }
        PocketField(label = stringResource(R.string.inv_units_field_label)) {
            PocketInput(
                value = unitsText,
                onValueChange = { unitsText = it },
                placeholder = stringResource(R.string.inv_units_placeholder),
                keyboardType = KeyboardType.Decimal,
                autoCapitalize = false
            )
        }
        PocketField(label = stringResource(R.string.inv_note_label)) {
            PocketInput(
                value = note,
                onValueChange = { note = it },
                placeholder = stringResource(R.string.inv_note_placeholder)
            )
        }
    }
}

@Composable
private fun LogValuationModal(
    investment: InvestmentEntity,
    onClose: () -> Unit,
    onSave: (date: String, marketValuePaise: Long, note: String?) -> Unit,
    onValidationError: (String) -> Unit
) {
    var date by remember(investment.id) { mutableStateOf(FormatUtils.todayStr()) }
    var valueText by remember(investment.id) { mutableStateOf("") }
    var note by remember(investment.id) { mutableStateOf("") }

    val errDate = stringResource(R.string.inv_err_invalid_date)
    val errAmount = stringResource(R.string.inv_err_invalid_amount)

    PocketModal(
        open = true,
        onClose = onClose,
        title = "${stringResource(R.string.inv_log_value_title)} · ${investment.name}",
        sub = stringResource(R.string.inv_log_value_subtitle),
        footer = {
            PocketBtn(
                text = stringResource(R.string.inv_cancel_button),
                variant = BtnVariant.GHOST,
                onClick = onClose
            )
            PocketBtn(
                text = stringResource(R.string.inv_log_save_button),
                testTag = "inv_log_save_button",
                onClick = {
                    if (!isValidYmdDate(date)) {
                        onValidationError(errDate)
                        return@PocketBtn
                    }
                    val paise = InvestmentEngine.parseAmountPaise(valueText)
                    if (paise == null || valueText.isBlank()) {
                        onValidationError(errAmount)
                        return@PocketBtn
                    }
                    onSave(date.trim(), paise, note.trim().takeIf { it.isNotEmpty() })
                }
            )
        }
    ) {
        PocketField(label = stringResource(R.string.inv_log_date_label)) {
            PocketDateInput(value = date, onValueChange = { date = it })
        }
        PocketField(label = stringResource(R.string.inv_log_market_value_label)) {
            PocketInput(
                value = valueText,
                onValueChange = { valueText = it },
                placeholder = stringResource(R.string.inv_current_value_placeholder),
                leadingText = FormatUtils.currencySymbol(),
                keyboardType = KeyboardType.Decimal,
                autoCapitalize = false,
                modifier = Modifier.testTag("inv_log_value_input")
            )
        }
        PocketField(label = stringResource(R.string.inv_note_label)) {
            PocketInput(
                value = note,
                onValueChange = { note = it },
                placeholder = stringResource(R.string.inv_note_placeholder)
            )
        }
    }
}

@Composable
private fun InvestmentCashFlowModal(
    investment: InvestmentEntity,
    state: AppUiState,
    onClose: () -> Unit,
    onSubmit: (isWithdraw: Boolean, amountPaise: Long, accountId: Int?, date: String, note: String?) -> Unit,
    onValidationError: (String) -> Unit
) {
    var mode by remember(investment.id) { mutableStateOf("add") }
    var amountText by remember(investment.id) { mutableStateOf("") }
    var accountId by remember(investment.id) { mutableStateOf(investment.linkedAccountId) }
    var date by remember(investment.id) { mutableStateOf(FormatUtils.todayStr()) }
    var note by remember(investment.id) { mutableStateOf("") }

    val parsedPaise = InvestmentEngine.parseAmountPaise(amountText) ?: 0L
    val isWithdraw = mode == "withdraw"
    val noTransferLabel = stringResource(R.string.inv_cashflow_no_transfer)
    val errDate = stringResource(R.string.inv_err_invalid_date)
    val errPositive = stringResource(R.string.inv_err_positive_amount)

    val accountOptions = remember(state.accounts, noTransferLabel) {
        listOf(SelectOption<Int?>(null, noTransferLabel)) +
            state.accounts.map { SelectOption<Int?>(it.id, "${it.name} (${FormatUtils.money(it.balance)})") }
    }

    PocketModal(
        open = true,
        onClose = onClose,
        title = "${stringResource(R.string.inv_cashflow_title)} · ${investment.name}",
        sub = stringResource(R.string.inv_cashflow_subtitle),
        footer = {
            PocketBtn(
                text = stringResource(R.string.inv_cancel_button),
                variant = BtnVariant.GHOST,
                onClick = onClose
            )
            PocketBtn(
                text = stringResource(
                    if (isWithdraw) R.string.inv_cashflow_withdraw_cta else R.string.inv_cashflow_add_cta,
                    InvestmentEngine.formatPaise(parsedPaise)
                ),
                testTag = "inv_cashflow_submit_button",
                onClick = {
                    if (!isValidYmdDate(date)) {
                        onValidationError(errDate)
                        return@PocketBtn
                    }
                    val paise = InvestmentEngine.parseAmountPaise(amountText)
                    if (paise == null || paise <= 0L) {
                        onValidationError(errPositive)
                        return@PocketBtn
                    }
                    onSubmit(isWithdraw, paise, accountId, date.trim(), note.trim().takeIf { it.isNotEmpty() })
                }
            )
        }
    ) {
        SegmentedControl(
            value = mode,
            onChange = { mode = it },
            options = listOf(
                SegmentOption("add", stringResource(R.string.inv_add_money_button)),
                SegmentOption("withdraw", stringResource(R.string.inv_withdraw_button))
            ),
            modifier = Modifier.fillMaxWidth()
        )
        PocketField(label = stringResource(R.string.inv_cashflow_amount_label)) {
            PocketInput(
                value = amountText,
                onValueChange = { amountText = it },
                placeholder = stringResource(R.string.inv_initial_invested_placeholder),
                leadingText = FormatUtils.currencySymbol(),
                keyboardType = KeyboardType.Decimal,
                autoCapitalize = false,
                modifier = Modifier.testTag("inv_cashflow_amount_input")
            )
        }
        PocketField(label = stringResource(R.string.inv_cashflow_account_label)) {
            PocketSelect(value = accountId, onValueChange = { accountId = it }, options = accountOptions)
        }
        PocketField(label = stringResource(R.string.inv_cashflow_date_label)) {
            PocketDateInput(value = date, onValueChange = { date = it })
        }
        PocketField(label = stringResource(R.string.inv_note_label)) {
            PocketInput(
                value = note,
                onValueChange = { note = it },
                placeholder = stringResource(R.string.inv_note_placeholder)
            )
        }
    }
}
