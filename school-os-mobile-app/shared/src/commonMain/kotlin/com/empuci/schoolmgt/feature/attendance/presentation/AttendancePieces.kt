package com.empuci.schoolmgt.feature.attendance.presentation

import com.empuci.schoolmgt.core.ui.theme.LocalSchoolOSStatus
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object AttendancePalette {
    val navy: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val canvas: Color @Composable get() = MaterialTheme.colorScheme.background
    val outline: Color @Composable get() = MaterialTheme.colorScheme.outline
    val primary: Color @Composable get() = MaterialTheme.colorScheme.primary
    val primarySoft: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val good: Color @Composable get() = LocalSchoolOSStatus.current.onSuccess
    val goodSoft: Color @Composable get() = LocalSchoolOSStatus.current.success
    val danger: Color @Composable get() = LocalSchoolOSStatus.current.onError
    val dangerSoft: Color @Composable get() = LocalSchoolOSStatus.current.error
    val warning: Color @Composable get() = LocalSchoolOSStatus.current.onWarning
    val warningSoft: Color @Composable get() = LocalSchoolOSStatus.current.warning
    val purple: Color @Composable get() = MaterialTheme.colorScheme.primary
    val purpleSoft: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
}

internal enum class AttendanceMark(val code: String, val title: String) {
    PRESENT("PRESENT", "Present"),
    ABSENT("ABSENT", "Absent"),
    LATE("LATE", "Late"),
    EXCUSED("EXCUSED", "Excused");

    val tint: Color @Composable get() = when (this) {
        PRESENT -> AttendancePalette.good
        ABSENT -> AttendancePalette.danger
        LATE -> AttendancePalette.warning
        EXCUSED -> AttendancePalette.purple
    }
    val soft: Color @Composable get() = when (this) {
        PRESENT -> AttendancePalette.goodSoft
        ABSENT -> AttendancePalette.dangerSoft
        LATE -> AttendancePalette.warningSoft
        EXCUSED -> AttendancePalette.purpleSoft
    }

    companion object {
        fun from(code: String?): AttendanceMark? = entries.firstOrNull { it.code == code }
    }
}

@Composable
internal fun AttendancePanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, AttendancePalette.outline),
        shadowElevation = 0.dp, shape = RoundedCornerShape(22.dp)) {
        content()
    }
}

@Composable
internal fun AttendancePill(title: String, tint: Color, background: Color) {
    Surface(color = background, shape = RoundedCornerShape(50)) {
        Text(title, Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            color = tint, style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun AttendanceBulkButton(
    mark: AttendanceMark, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = mark.soft.copy(alpha = if (enabled) 1f else 0.5f),
        border = BorderStroke(1.dp, mark.tint.copy(alpha = 0.10f))
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).background(mark.tint, CircleShape))
            Text("All ${mark.title.lowercase()}", color = mark.tint,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
internal fun AttendanceMarkChoice(
    mark: AttendanceMark,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) mark.soft else MaterialTheme.colorScheme.surfaceContainer
    val border = if (selected) mark.tint.copy(alpha = 0.65f) else AttendancePalette.outline
    Surface(
        modifier = modifier.height(42.dp).clip(RoundedCornerShape(11.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = bg.copy(alpha = if (enabled) 1f else 0.6f),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(mark.title, color = if (selected) mark.tint else AttendancePalette.muted,
                fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Clip)
        }
    }
}

@Composable
internal fun AttendanceCountItem(value: Int, caption: String, tint: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, color = tint)
        Text(caption, style = MaterialTheme.typography.labelSmall, color = AttendancePalette.muted,
            maxLines = 1)
    }
}

@Composable
internal fun AttendanceProgress(progress: Float) {
    Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(20.dp))
        .background(AttendancePalette.outline)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(7.dp)
            .clip(RoundedCornerShape(20.dp)).background(AttendancePalette.primary))
    }
}
