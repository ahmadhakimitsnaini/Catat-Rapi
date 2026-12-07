package com.example.catatrapi.ui.goals

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.catatrapi.domain.model.GoalStatus
import com.example.catatrapi.ui.components.CatatRapiStatusChip
import com.example.catatrapi.ui.theme.catatColors

/**
 * Status chip target tabungan sesuai Figma Design System (3:41486..3:41488):
 * - ON_TRACK / ACHIEVED: bg #162B21, teks #7DDDA6
 * - DELAYED: bg #302819, teks #F4CC7A
 */
@Composable
fun GoalStatusBadge(
    status: GoalStatus,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    val (bgColor, fgColor, label) = when (status) {
        GoalStatus.ON_TRACK -> Triple(colors.successBg, colors.success, "Sesuai rencana")
        GoalStatus.DELAYED -> Triple(colors.warningBg, colors.warning, "Tertinggal")
        GoalStatus.ACHIEVED -> Triple(colors.successBg, colors.success, "Tercapai")
    }
    CatatRapiStatusChip(
        label = label,
        containerColor = bgColor,
        contentColor = fgColor,
        modifier = modifier,
    )
}
