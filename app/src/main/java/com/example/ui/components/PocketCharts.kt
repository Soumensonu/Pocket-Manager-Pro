package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CashflowPoint
import com.example.domain.CategorySlice
import com.example.domain.FormatUtils
import com.example.domain.TrendPoint
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Composable
fun TrendChart(
    data: List<TrendPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 210.dp
) {
    val c = PocketTheme.colors
    if (data.isEmpty()) return

    val maxVal = max(1.0, data.maxOf { max(it.income, it.expense) })
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(700),
        label = "trendAnim"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ChartLegendDot(label = "Income", color = c.brand500)
            ChartLegendDot(label = "Expense", color = c.coral)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Peak: ${FormatUtils.money(maxVal, compact = true)}",
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 10.5.sp,
                color = c.ink600
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val w = size.width
            val h = size.height - 20.dp.toPx()
            val n = data.size

            // Grid lines
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(
                    color = c.ink900.copy(alpha = 0.08f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
            }

            if (n < 2) return@Canvas
            val stepX = w / (n - 1).coerceAtLeast(1)

            fun buildSeriesPaths(selector: (TrendPoint) -> Double): Pair<Path, Path> {
                val linePath = Path()
                val fillPath = Path()
                data.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val ratio = ((selector(pt) / maxVal).toFloat() * progress).coerceIn(0f, 1f)
                    val y = h - (ratio * (h - 8.dp.toPx()))
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(w, h)
                fillPath.close()
                return linePath to fillPath
            }

            val (incLine, incFill) = buildSeriesPaths { it.income }
            val (expLine, expFill) = buildSeriesPaths { it.expense }

            drawPath(
                path = incFill,
                brush = Brush.verticalGradient(
                    colors = listOf(c.mint.copy(alpha = 0.36f), c.mint.copy(alpha = 0.02f)),
                    startY = 0f,
                    endY = h
                )
            )
            drawPath(
                path = expFill,
                brush = Brush.verticalGradient(
                    colors = listOf(c.coral.copy(alpha = 0.32f), c.coral.copy(alpha = 0.02f)),
                    startY = 0f,
                    endY = h
                )
            )
            drawPath(
                path = incLine,
                color = c.brand500,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = expLine,
                color = c.coral,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = data.first().label,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 10.sp,
                color = c.ink600
            )
            if (data.size > 2) {
                Text(
                    text = data[data.size / 2].label,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 10.sp,
                    color = c.ink600
                )
            }
            Text(
                text = data.last().label,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 10.sp,
                color = c.ink600
            )
        }
    }
}

@Composable
fun CashflowChart(
    data: List<CashflowPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 210.dp
) {
    val c = PocketTheme.colors
    if (data.isEmpty()) return
    val maxVal = max(1.0, data.maxOf { max(it.income, max(it.expense, max(0.0, it.savings))) })

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ChartLegendDot(label = "Income", color = c.brand500)
            ChartLegendDot(label = "Expense", color = c.coral)
            ChartLegendDot(label = "Savings", color = c.amberGlow)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height - 24.dp)
        ) {
            val w = size.width
            val h = size.height
            val groupCount = data.size.coerceAtLeast(1)
            val groupWidth = w / groupCount
            val barWidth = (groupWidth * 0.22f).coerceAtMost(18.dp.toPx())

            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(
                    color = c.ink900.copy(alpha = 0.08f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            data.forEachIndexed { idx, pt ->
                val centerX = idx * groupWidth + groupWidth / 2f
                val incH = ((pt.income / maxVal).toFloat().coerceIn(0f, 1f)) * (h - 6.dp.toPx())
                val expH = ((pt.expense / maxVal).toFloat().coerceIn(0f, 1f)) * (h - 6.dp.toPx())
                val savH = ((max(0.0, pt.savings) / maxVal).toFloat().coerceIn(0f, 1f)) * (h - 6.dp.toPx())

                drawRoundRect(
                    color = c.brand500,
                    topLeft = Offset(centerX - barWidth * 1.6f, h - incH),
                    size = Size(barWidth, incH.coerceAtLeast(3f)),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
                drawRoundRect(
                    color = c.coral,
                    topLeft = Offset(centerX - barWidth * 0.5f, h - expH),
                    size = Size(barWidth, expH.coerceAtLeast(3f)),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
                drawRoundRect(
                    color = c.amberGlow,
                    topLeft = Offset(centerX + barWidth * 0.6f, h - savH),
                    size = Size(barWidth, savH.coerceAtLeast(3f)),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            data.forEach { pt ->
                Text(
                    text = pt.label,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 10.sp,
                    color = c.ink600
                )
            }
        }
    }
}

@Composable
fun DonutChart(
    data: List<CategorySlice>,
    modifier: Modifier = Modifier,
    size: Dp = 176.dp,
    centerContent: (@Composable () -> Unit)? = null
) {
    val total = data.sumOf { it.value }.coerceAtLeast(1.0)
    val animatedProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(750),
        label = "donutAnim"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size - 20.dp)) {
            val strokePx = 22.dp.toPx()
            var startAngle = -90f
            data.forEach { slice ->
                val sweep = ((slice.value / total).toFloat() * 360f * animatedProgress)
                val gap = if (data.size > 1) 2.5f else 0f
                if (sweep > gap) {
                    drawArc(
                        color = parseHexColor(slice.color),
                        startAngle = startAngle + gap / 2f,
                        sweepAngle = sweep - gap,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                    )
                }
                startAngle += sweep
            }
        }
        if (centerContent != null) {
            centerContent()
        }
    }
}

@Composable
fun CategoryRadar(
    data: List<Pair<String, Double>>,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp
) {
    val c = PocketTheme.colors
    if (data.isEmpty()) return
    val maxVal = max(1.0, data.maxOf { it.second })

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(height - 16.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f * 0.85f
            val n = data.size.coerceAtLeast(3)

            // Concentric radar web
            for (ring in 1..3) {
                val r = radius * (ring / 3f)
                val ringPath = Path()
                for (i in 0 until n) {
                    val angle = (2 * PI * i / n) - PI / 2
                    val x = center.x + (r * cos(angle)).toFloat()
                    val y = center.y + (r * sin(angle)).toFloat()
                    if (i == 0) ringPath.moveTo(x, y) else ringPath.lineTo(x, y)
                }
                ringPath.close()
                drawPath(
                    path = ringPath,
                    color = c.ink900.copy(alpha = 0.12f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Spokes and polygon
            val poly = Path()
            for (i in 0 until n) {
                val angle = (2 * PI * i / n) - PI / 2
                val spokeEnd = Offset(
                    center.x + (radius * cos(angle)).toFloat(),
                    center.y + (radius * sin(angle)).toFloat()
                )
                drawLine(
                    color = c.ink900.copy(alpha = 0.1f),
                    start = center,
                    end = spokeEnd,
                    strokeWidth = 1.dp.toPx()
                )
                val ratio = (data[i].second / maxVal).toFloat().coerceIn(0.08f, 1f)
                val vx = center.x + (radius * ratio * cos(angle)).toFloat()
                val vy = center.y + (radius * ratio * sin(angle)).toFloat()
                if (i == 0) poly.moveTo(vx, vy) else poly.lineTo(vx, vy)
            }
            poly.close()

            drawPath(
                path = poly,
                color = c.brand500.copy(alpha = 0.36f)
            )
            drawPath(
                path = poly,
                color = c.brand600,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

data class ComparisonBarRow(
    val name: String,
    val planned: Double,
    val actual: Double
)

@Composable
fun HorizontalBars(
    data: List<ComparisonBarRow>,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    if (data.isEmpty()) return
    val maxVal = max(1.0, data.maxOf { max(it.planned, it.actual) })

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegendDot(label = "Budget Planned", color = c.brand200)
            ChartLegendDot(label = "Actual Spent", color = c.brand600)
        }
        data.forEach { row ->
            val over = row.actual > row.planned && row.planned > 0
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = row.name,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = c.ink800,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${FormatUtils.money(row.actual, compact = true)} / ${FormatUtils.money(row.planned, compact = true)}",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = if (over) c.coral else c.ink900
                    )
                }
                val plannedRatio = (row.planned / maxVal).toFloat().coerceIn(0.03f, 1f)
                val actualRatio = (row.actual / maxVal).toFloat().coerceIn(0.03f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(plannedRatio)
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(c.brand200)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(actualRatio)
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (over) c.coral else c.brand600)
                    )
                }
            }
        }
    }
}

@Composable
fun SavingsLine(
    data: List<Pair<String, Double>>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp
) {
    val c = PocketTheme.colors
    if (data.isEmpty()) return
    val minVal = data.minOf { it.second }.coerceAtMost(0.0)
    val maxVal = max(minVal + 1.0, data.maxOf { it.second })
    val span = (maxVal - minVal).coerceAtLeast(1.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height - 20.dp)
        ) {
            val w = size.width
            val h = size.height
            val n = data.size.coerceAtLeast(2)
            val stepX = w / (n - 1)
            val path = Path()
            data.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val ratio = ((pt.second - minVal) / span).toFloat().coerceIn(0f, 1f)
                val y = h - ratio * (h - 10.dp.toPx()) - 5.dp.toPx()
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                drawCircle(
                    color = Color(0xFFB45309),
                    radius = 3.5.dp.toPx(),
                    center = Offset(x, y)
                )
            }
            drawPath(
                path = path,
                color = Color(0xFFB45309),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            data.forEach { (label, _) ->
                Text(
                    text = label,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 9.5.sp,
                    color = c.ink600
                )
            }
        }
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    val c = PocketTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.sp,
            color = c.ink700
        )
    }
}
