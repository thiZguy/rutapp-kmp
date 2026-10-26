package dev.santiago.rutapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.santiago.rutapp.domain.SyncStatus
import dev.santiago.rutapp.domain.Trip
import dev.santiago.rutapp.platform.isDebugBuild

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsScreen(
    driverName: String,
    trips: List<Trip>,
    sync: SyncStatus,
    simulateOffline: Boolean,
    onSimulateOffline: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onTripClick: (String) -> Unit,
) {
    // Salir borra los datos locales: si hay entregas sin subir, se pide confirmación.
    var confirmSignOut by remember { mutableStateOf(false) }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Entregas sin subir") },
            text = {
                Text("Hay ${sync.pendingCount} entrega(s) que aún no llegan al servidor. Si sales ahora, se borran de este dispositivo.")
            },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("Salir igual") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancelar") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Mis viajes", fontWeight = FontWeight.Bold)
                        Text(driverName, style = MaterialTheme.typography.bodySmall)
                    }
                },
                actions = {
                    TextButton(onClick = { if (sync.pendingCount > 0) confirmSignOut = true else onSignOut() }) {
                        Text("Salir")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SyncBanner(sync, simulateOffline, onSimulateOffline, onSyncNow)
            if (trips.isEmpty()) {
                Text(
                    if (sync.isOnline) "Cargando viajes asignados…" else "Sin viajes en el dispositivo. Conéctate para descargarlos.",
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(trips, key = { it.id }) { trip -> TripCard(trip) { onTripClick(trip.id) } }
                if (isDebugBuild) item {
                    // Demo de Crashlytics: el reporte llega al reabrir la app.
                    TextButton(onClick = { throw RuntimeException("Crash de prueba RutApp") }, modifier = Modifier.padding(16.dp)) {
                        Text("Forzar crash (debug)", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun TripCard(trip: Trip, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(trip.code, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(formatTime(trip.scheduledAt), style = MaterialTheme.typography.bodySmall)
            }
            Text("${trip.origin} → ${trip.destination}", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { if (trip.deliveries.isEmpty()) 0f else trip.deliveredCount.toFloat() / trip.deliveries.size },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            ChipsRow {
                Text(
                    "${trip.deliveredCount}/${trip.deliveries.size} entregas",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                if (trip.isCompleted) Chip("Completado", Green)
                if (trip.hasPendingSync) Chip("Por subir", Amber)
            }
        }
    }
}
