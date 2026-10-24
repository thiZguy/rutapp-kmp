package dev.santiago.rutapp.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.santiago.rutapp.domain.Delivery
import dev.santiago.rutapp.domain.DeliveryStatus
import dev.santiago.rutapp.domain.SyncStatus
import dev.santiago.rutapp.domain.Trip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    trip: Trip,
    sync: SyncStatus,
    onBack: () -> Unit,
    onRegisterDelivery: (deliveryId: String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(trip.code, fontWeight = FontWeight.Bold)
                        Text("${trip.origin} → ${trip.destination} · ${formatTime(trip.scheduledAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = { TextButton(onClick = onBack) { Text("‹ Volver") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SyncBanner(sync, simulateOffline = null)
            LazyColumn(Modifier.fillMaxSize()) {
                items(trip.deliveries, key = { it.id }) { d ->
                    DeliveryCard(d, onRegister = { onRegisterDelivery(d.id) })
                }
            }
        }
    }
}

@Composable
private fun DeliveryCard(delivery: Delivery, onRegister: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(delivery.recipient, fontWeight = FontWeight.SemiBold)
            Text(delivery.address, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            if (delivery.status == DeliveryStatus.DELIVERED) {
                ChipsRow {
                    Chip("Entregada ${delivery.deliveredAt?.let(::formatTime).orEmpty()} · firmada", Green)
                    SyncChip(delivery.syncState)
                }
            } else {
                Button(onClick = onRegister, modifier = Modifier.fillMaxWidth()) { Text("Registrar entrega") }
            }
        }
    }
}
