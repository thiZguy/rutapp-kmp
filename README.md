# RutApp — app de conductores (Kotlin Multiplatform)

Demo para gestión operacional y logística: **viajes asignados**, **registro de entregas con firma digital** y **sincronización con conectividad intermitente**.

## Stack
Kotlin Multiplatform · Compose Multiplatform · Coroutines/Flow · SQLDelight · Ktor · Koin · kotlinx.serialization · WorkManager · Firebase Analytics + Crashlytics (Android) · MSAL / Microsoft Entra ID (Android)

## Correr
0. Firebase: crear un proyecto en console.firebase.google.com, agregar una app Android con package `dev.santiago.rutapp` y copiar el `google-services.json` a `composeApp/` (no se versiona). Habilitar Crashlytics en la consola.
0. Entra ID: ver [Configurar Entra ID](#configurar-entra-id). Sin `auth_config.json` la app no compila.
1. Abrir la carpeta en Android Studio (plugin *Kotlin Multiplatform*) y esperar el Gradle sync.
2. Run `composeApp` en un emulador.
3. Tests: `./gradlew :composeApp:testDebugUnitTest`

iOS: el código (`iosMain`) está listo, pero compilar iOS requiere Mac + Xcode y un `iosApp` que llame a `MainViewController()`.

## Configurar Entra ID
1. En entra.microsoft.com → **Registros de aplicaciones → Nuevo registro**: tipo de cuenta "cualquier directorio organizativo + cuentas Microsoft personales". Sin URI de redirección.
2. Calcular el signature hash del keystore de debug:
   ```
   keytool -exportcert -alias androiddebugkey -keystore ~/.android/debug.keystore -storepass android | openssl sha1 -binary | openssl base64
   ```
3. **Autenticación → Agregar una plataforma → Android**: package `dev.santiago.rutapp` + ese hash. Permiso `User.Read` (Microsoft Graph, viene por defecto).
4. Copiar [`docs/auth_config.example.json`](docs/auth_config.example.json) a `composeApp/src/androidMain/res/raw/auth_config.json` (no se versiona) con el `client_id` y el `redirect_uri` del portal.
5. Si el hash no es `RWDpOCekMA16JR4yV/ShnZATGLk=`, cambiar `android:path` de `BrowserTabActivity` en `AndroidManifest.xml`.

## Demo en 60 segundos
1. **Ingresar con Microsoft** → login real de Microsoft → lista de viajes con tu nombre (de Graph `/me`). Al reabrir la app entra sola (token silencioso).
2. Activar **Simular sin señal**.
3. Abrir un viaje → **Registrar entrega** → firmar → confirmar. Queda "Pendiente de subir".
4. Desactivar el switch → se sincroniza sola y pasa a "Sincronizada".
5. El backend falso falla el 20% de los POST: se ven reintentos con backoff.

## Ver Analytics y Crashlytics en vivo
```
adb shell setprop debug.firebase.analytics.app dev.santiago.rutapp   # eventos en Analytics → DebugView
adb shell setprop log.tag.FirebaseCrashlytics DEBUG                  # logs de Crashlytics en logcat
```
- Eventos: `login`, `screen_view` (login · trips · trip_detail · signature), `simulate_offline`, `delivery_confirmed` (con `online`), `delivery_synced` (con `attempts`). User ID = `oid` de Entra ID, nunca email ni nombre.
- Errores no fatales: fallos de sync y de login (`recordException`). Cada evento queda además como breadcrumb en Crashlytics.
- En builds debug, **Forzar crash (debug)** al final de la lista de viajes. El reporte se envía al reabrir la app.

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
| Backoff exponencial (5s→5min), 4xx = no reintentar (salvo 401) | No martillar el server; errores de datos no se arreglan reintentando. Un 401 es de sesión, no del dato: la entrega se queda en el outbox |
| Conflictos: cambio local pendiente gana en el pull | El conductor no pierde lo que registró offline |
| Firma como SVG | Pocos KB para subir con mala señal; sin APIs de bitmap por plataforma |
| `Mutex` en el sync | Una sola sincronización a la vez |
| `Analytics` detrás de interfaz, implementación en `platformModule` | La lógica no depende de Firebase; los tests usan `ConsoleAnalytics` sin SDK |
| `AuthService` detrás de interfaz, `MsalAuthService` en `androidMain` | MSAL no tiene SDK KMP: una implementación nativa por plataforma, la UI y el sync no cambian |
| Token pedido en cada request (`AuthService.accessToken()`) | MSAL lo da desde caché y lo renueva solo al vencer (~1 h); nunca viaja un token viejo |
| Sin sesión no se sincroniza; al salir se borran los datos locales | Dispositivo compartido: el siguiente conductor no ve datos del anterior. Si hay entregas sin subir, la UI pide confirmación |
| `expect/actual` solo en el borde | DB driver, conectividad, back handler. Todo lo demás es `commonMain` |

## Qué está simulado (y cómo sería en producción)
- **Backend**: `FakeBackend` con Ktor `MockEngine`. Producción: engine OkHttp/Darwin, misma `TripsApi`.
- **MSAL / Entra ID**: real en Android (`MsalAuthService`, modo una cuenta). El token va como `Authorization: Bearer` y `FakeBackend` responde 401 sin él, pero no valida la firma. En producción: un scope propio de la API (`api://<client_id>/...`) en vez de `User.Read`, el backend valida el JWT y se evalúa *shared device mode* para dispositivos compartidos entre conductores. iOS sigue con `FakeMsalAuthService`; en producción, MSAL iOS detrás de la misma interfaz.
- **Firebase Analytics / Crashlytics**: real en Android (`AndroidFirebaseAnalytics`). En iOS sigue `ConsoleAnalytics`; en producción, SDK de Firebase en Swift implementando la misma interfaz `Analytics` + CrashKiOS para que los crashes de Kotlin/Native lleguen simbolizados.
- **Sync en background iOS**: `BGTaskScheduler` llamando a `SyncEngine.sync()`.

## Estructura
```
composeApp/src/
  commonMain/  domain · data (repo, api, fake backend) · sync · auth · analytics · di · ui
               sqldelight/…/Driver.sq
  androidMain/ MainActivity · RutApp (Koin + WorkManager) · ConnectivityManager · SyncWorker · AndroidFirebaseAnalytics · MsalAuthService
  iosMain/     MainViewController · NWPathMonitor · NativeSqliteDriver
  androidUnitTest/ SyncEngineTest (offline→online, backoff, conflictos)
```
