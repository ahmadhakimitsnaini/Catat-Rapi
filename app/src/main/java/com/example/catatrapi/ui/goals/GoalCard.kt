package com.example.catatrapi.ui.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.GoalStatus
import com.example.catatrapi.ui.components.CatatRapiProgressBar
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.dashboard.iconForGoalName
import com.example.catatrapi.ui.theme.catatColors
import java.util.Locale

/**
 * Goal Card sesuai Figma (3:36693 & 3:36704):
 * Latar #1C1C1F, radius 20dp, ikon Lucide + judul + GoalStatusBadge, nominal 18sp SemiBold,
 * progress bar 8dp #B2F45B, serta detail persen & sisa hari/tenggat.
 */
@Composable
fun GoalCard(
    item: GoalListItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showReorderControls: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.catatColors
    val pctText = String.format(Locale.forLanguageTag("id-ID"), "%.1f%%", item.progress * 100f)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(id = iconForGoalName(item.goal.name)),
                    contentDescription = null,
                    tint = colors.lime,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = item.goal.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (showReorderControls && (onMoveUp != null || onMoveDown != null)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onMoveUp?.invoke() },
                            enabled = onMoveUp != null,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_chevron_up),
                                contentDescription = "Naikkan prioritas",
                                tint = if (onMoveUp != null) colors.lime else colors.outline,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { onMoveDown?.invoke() },
                            enabled = onMoveDown != null,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_chevron_down),
                                contentDescription = "Turunkan prioritas",
                                tint = if (onMoveDown != null) colors.lime else colors.outline,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    GoalStatusBadge(status = item.status)
                }
            }

            Text(
                text = CurrencyFormatter.format(item.savedAmount),
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            CatatRapiProgressBar(progress = item.progress)

            Text(
                text = "$pctText dari ${CurrencyFormatter.format(item.goal.targetAmount)}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val deadlineLine = if (item.status == GoalStatus.ACHIEVED) {
                "Target tercapai · tenggat ${DateFormatterId.short(item.goal.deadline)}"
            } else {
                "${remainingDaysLabel(item.daysRemaining)} · tenggat ${DateFormatterId.short(item.goal.deadline)}"
            }
            Text(
                text = deadlineLine,
                style = MaterialTheme.typography.labelSmall,
                color = if (item.daysRemaining < 0 && item.status != GoalStatus.ACHIEVED) {
                    colors.error
                } else {
                    colors.muted
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
