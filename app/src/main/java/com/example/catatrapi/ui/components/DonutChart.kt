package com.example.catatrapi.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

data class DonutSliceUi(
    val id: String,
    val label: String,
    val amount: BigDecimal,
    val percentage: BigDecimal,
    val color: Color,
)

@Composable
fun DonutChartWithLegend(
    slices: List<DonutSliceUi>,
    centerTitle: String,
    centerValue: String,
    selectedSliceId: String? = null,
    onSliceSelect: (String?) -> Unit = {},
    chartSize: Dp = 164.dp,
    strokeWidth: Dp = 26.dp,
    modifier: Modifier = Modifier,
) {
    val activeSlice = slices.firstOrNull { it.id == selectedSliceId }
    val displayCenterTitle = activeSlice?.label ?: centerTitle
    val displayCenterValue = activeSlice?.let { formatPercentageId(it.percentage) } ?: centerValue

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(chartSize),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(chartSize)) {
                val baseStrokePx = strokeWidth.toPx()
                val highlightExtraPx = 5.dp.toPx()
                val inset = (baseStrokePx + highlightExtraPx) / 2f
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                if (slices.isEmpty()) {
                    drawArc(
                        color = Color.Gray.copy(alpha = 0.25f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = baseStrokePx, cap = StrokeCap.Butt),
                    )
                } else {
                    val gapDegrees = if (slices.size > 1) 1.5f else 0f
                    var currentStart = -90f
                    slices.forEach { slice ->
                        val rawSweep = (slice.percentage.toFloat() / 100f) * 360f
                        val sweep = (rawSweep - gapDegrees).coerceAtLeast(0.5f)
                        val isSelected = selectedSliceId != null && slice.id == selectedSliceId
                        val alpha = if (selectedSliceId == null || isSelected) 1f else 0.45f
                        drawArc(
                            color = slice.color.copy(alpha = alpha),
                            startAngle = currentStart,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(
                                width = if (isSelected) baseStrokePx + highlightExtraPx else baseStrokePx,
                                cap = StrokeCap.Butt,
                            ),
                        )
                        currentStart += rawSweep
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp),
            ) {
                Text(
                    text = displayCenterTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = displayCenterValue,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            slices.forEach { slice ->
                val isSelected = slice.id == selectedSliceId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable {
                            onSliceSelect(if (isSelected) null else slice.id)
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(slice.color),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = CurrencyFormatter.format(slice.amount),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = formatPercentageId(slice.percentage),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")

fun formatPercentageId(percent: BigDecimal): String {
    val symbols = DecimalFormatSymbols(ID_LOCALE).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    val df = DecimalFormat("#,##0.00", symbols).apply {
        roundingMode = RoundingMode.HALF_UP
    }
    return "${df.format(percent.setScale(2, RoundingMode.HALF_UP))}%"
}
