# CLAUDE.md

App de muestra KMP (Android + iOS): conductores, entregas con firma, sync offline.
El dueño viene de React Native: explica decisiones de Kotlin en términos simples cuando aplique.

## Comandos
- Build Android: `./gradlew :composeApp:assembleDebug`
- Tests: `./gradlew :composeApp:testDebugUnitTest`
- En Windows usar `gradlew.bat`.

## Reglas
- Lógica en `commonMain`. `expect/actual` solo para APIs de plataforma.
- La UI lee solo de la DB (SQLDelight). Toda escritura que deba llegar al server pasa por el outbox (`TripRepository.confirmDelivery`).
- Mantenerlo simple: nada de capas extra sin una razón que se pueda explicar en una frase.
- Versiones en `gradle/libs.versions.toml`.
