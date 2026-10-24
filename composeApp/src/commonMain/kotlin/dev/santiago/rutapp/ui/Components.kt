package dev.santiago.rutapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.santiago.rutapp.domain.SyncState
import dev.santiago.rutapp.domain.SyncStatus
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

val Green = Color(0xFF00A86B)
val Amber = Color(0xFFE8A200)
val Red = Color(0xFFD93025)

fun formatTime(epochMs: Long): String {
    val t = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}

/** Barra de estado de conectividad + cola de sincronización. */
@Composable
fun SyncBanner(
    sync: SyncStatus,
    simulateOffline: Boolean?,
    onSimulateOffline: (Boolean) -> Unit = {},
    onSyncNow: () -> Unit = {},
) {
    val color = if (sync.isOnline) Green else Red
    Surface(
        color = color.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(color)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (sync.isOnline) "En línea" else "Sin señal — guardando localmente",
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (sync.isSyncing) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else TextButton(onClick = onSyncNow, enabled = sync.isOnline) { Text("Sincronizar") }
            }
            Text(
                buildString {
                    append(if (sync.pendingCount == 0L) "Todo sincronizado" else "${sync.pendingCount} pendiente(s) por subir")
                    sync.lastSyncAt?.let { append(" · último sync ${formatTime(it)}") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            sync.lastError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Red)
            }
            if (simulateOffline != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Simular sin señal", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = simulateOffline, onCheckedChange = onSimulateOffline)
                }
            }
        }
    }
}

@Composable
fun Dot(color: Color) {
    Surface(color = color, shape = CircleShape, modifier = Modifier.size(10.dp)) {}
}

@Composable
fun Chip(text: String, color: Color) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun SyncChip(state: SyncState) = when (state) {
    SyncState.SYNCED -> Chip("Sincronizada", Green)
    SyncState.PENDING -> Chip("Pendiente de subir", Amber)
    SyncState.FAILED -> Chip("Rechazada", Red)
}

@Composable
fun ChipsRow(content: @Composable RowScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}
