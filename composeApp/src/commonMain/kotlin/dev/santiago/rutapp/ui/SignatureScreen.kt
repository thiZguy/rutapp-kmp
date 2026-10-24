package dev.santiago.rutapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.santiago.rutapp.domain.Delivery
import kotlin.math.roundToInt

/**
 * Estado de la firma: lista de trazos (cada trazo = lista de puntos).
 * Se exporta como SVG (vectorial): pesa pocos KB, ideal para subir con mala señal,
 * y no requiere APIs de bitmap por plataforma.
 */
class SignatureState {
    val strokes = mutableStateListOf<List<Offset>>()
    var current by mutableStateOf<List<Offset>>(emptyList())
    var size by mutableStateOf(IntSize.Zero)

    val isEmpty: Boolean get() = strokes.isEmpty() && current.isEmpty()

    fun clear() {
        strokes.clear()
        current = emptyList()
    }

    fun toSvg(): String {
        val d = strokes.filter { it.size > 1 }.joinToString(" ") { pts ->
            "M${pts.first().x.roundToInt()} ${pts.first().y.roundToInt()} " +
                pts.drop(1).joinToString(" ") { "L${it.x.roundToInt()} ${it.y.roundToInt()}" }
        }
        return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${size.width} ${size.height}">""" +
            """<path d="$d" fill="none" stroke="black" stroke-width="4" stroke-linecap="round"/></svg>"""
    }
}

@Composable
fun SignaturePad(state: SignatureState, modifier: Modifier = Modifier, ink: Color = Color.Black) {
    Canvas(
        modifier
            .onSizeChanged { state.size = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { state.current = listOf(it) },
                    onDrag = { change, _ ->
                        change.consume()
                        state.current = state.current + change.position
                    },
                    onDragEnd = {
                        state.strokes.add(state.current)
                        state.current = emptyList()
                    },
                    onDragCancel = {
                        state.strokes.add(state.current)
                        state.current = emptyList()
                    },
                )
            },
    ) {
        val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        (state.strokes + listOf(state.current)).forEach { pts ->
            if (pts.size > 1) {
                val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(path, ink, style = stroke)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureScreen(
    delivery: Delivery,
    isOnline: Boolean,
    onBack: () -> Unit,
    onConfirm: (signatureSvg: String) -> Unit,
) {
    val state = remember { SignatureState() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Firma de recepción", fontWeight = FontWeight.Bold) },
                navigationIcon = { TextButton(onClick = onBack) { Text("‹ Volver") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text(delivery.recipient, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(delivery.address, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(16.dp))
            Text("Firme dentro del recuadro", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(8.dp))
            SignaturePad(
                state,
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.height(12.dp))
            if (!isOnline) {
                Text(
                    "Sin señal: la entrega se guardará en el teléfono y se subirá automáticamente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Amber,
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = state::clear, modifier = Modifier.weight(1f)) { Text("Limpiar") }
                Button(
                    onClick = { onConfirm(state.toSvg()) },
                    enabled = !state.isEmpty,
                    modifier = Modifier.weight(1f),
                ) { Text("Confirmar entrega") }
            }
        }
    }
}
