# RutApp — app de conductores (Kotlin Multiplatform)

Demo para gestión operacional y logística: **viajes asignados**, **registro de entregas con firma digital** y **sincronización con conectividad intermitente**.

## Stack
Kotlin Multiplatform · Compose Multiplatform · Coroutines/Flow · SQLDelight · Ktor · Koin · kotlinx.serialization · WorkManager

## Correr
1. Abrir la carpeta en Android Studio (plugin *Kotlin Multiplatform*) y esperar el Gradle sync.
2. Run `composeApp` en un emulador.
3. Tests: `./gradlew :composeApp:testDebugUnitTest`

iOS: el código (`iosMain`) está listo, pero compilar iOS requiere Mac + Xcode y un `iosApp` que llame a `MainViewController()`.

## Demo en 60 segundos
1. **Ingresar con Microsoft** → lista de viajes.
2. Activar **Simular sin señal**.
3. Abrir un viaje → **Registrar entrega** → firmar → confirmar. Queda "Pendiente de subir".
4. Desactivar el switch → se sincroniza sola y pasa a "Sincronizada".
5. El backend falso falla el 20% de los POST: se ven reintentos con backoff.

## Arquitectura
```
UI (Compose) ──observa──> SQLDelight (fuente de verdad)
                                ^            |
  confirmDelivery: 1 transacción |            | outbox
  (entrega + op en outbox)       |            v
                          SyncEngine ──Ktor──> API
            (al volver la red · al encolar · tick · WorkManager)
```

| Decisión | Por qué |
|---|---|
| DB local como fuente de verdad | La UI funciona igual con o sin red |
| Outbox + `Idempotency-Key` | Reintentar sin duplicar entregas |
| Backoff exponencial (5s→5min), 4xx = no reintentar | No martillar el server; errores de datos no se arreglan reintentando |
| Conflictos: cambio local pendiente gana en el pull | El conductor no pierde lo que registró offline |
| Firma como SVG | Pocos KB para subir con mala señal; sin APIs de bitmap por plataforma |
| `Mutex` en el sync | Una sola sincronización a la vez |
| `expect/actual` solo en el borde | DB driver, conectividad, back handler. Todo lo demás es `commonMain` |

## Qué está simulado (y cómo sería en producción)
- **Backend**: `FakeBackend` con Ktor `MockEngine`. Producción: engine OkHttp/Darwin, misma `TripsApi`.
- **MSAL / Entra ID**: `AuthService` con impl falsa. Producción: MSAL Android + MSAL iOS detrás de la interfaz; token al plugin `Auth` (bearer) de Ktor.
- **Firebase Analytics / Crashlytics**: interfaz `Analytics` con impl a consola. Producción: SDK nativo por plataforma (o GitLive `firebase-kotlin-sdk`) + CrashKiOS en iOS.
- **Sync en background iOS**: `BGTaskScheduler` llamando a `SyncEngine.sync()`.

## Estructura
```
composeApp/src/
  commonMain/  domain · data (repo, api, fake backend) · sync · auth · analytics · di · ui
               sqldelight/…/Driver.sq
  androidMain/ MainActivity · RutApp (Koin + WorkManager) · ConnectivityManager · SyncWorker
  iosMain/     MainViewController · NWPathMonitor · NativeSqliteDriver
  androidUnitTest/ SyncEngineTest (offline→online, backoff, conflictos)
```
