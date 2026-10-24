package dev.santiago.rutapp.platform

import androidx.compose.runtime.Composable
import org.koin.core.module.Module

/** Dependencias que cada plataforma provee (SqlDriver, ConnectivityMonitor). */
expect val platformModule: Module

/** Botón "atrás" del sistema en Android; no-op en iOS (se usa la barra de navegación). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
