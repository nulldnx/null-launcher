# null-launcher

Launcher Android minimalista orientado a búsqueda rápida y comandos (`Launcher`).

## Especificaciones

- **Application ID**: `com.nulldnx.launcher`
- **Versión**: `1.0.0` (`versionCode = 1`)
- **SDK**: `minSdk 21` / `targetSdk 34` / `compileSdk 34`
- **Lenguaje**: Kotlin

## Características

- Búsqueda instantánea de apps y contactos (`AppRepository.kt`, `ContactRepository.kt`) con ordenamiento por relevancia de prefijo y lanzamiento con `Enter`.
- **Comandos con punto** (`DotCommands.kt`): `.tema`, `.oculta`, `.power` y más.
- Evaluador matemático integrado (`MathEvaluator.kt`) y acceso directo para chat (`ClickToChatHelper.kt`).
- Bloqueo de pantalla mediante pulsación larga sostenida (`AdminReceiver.kt`, `LauncherAccessibilityService.kt`) y gestión de apps ocultas (`HiddenAppsActivity.kt`).
- Soporte de tema Claro/Oscuro y respeto de *window insets* del teclado.

## Compilación

```bash
./gradlew assembleDebug
```
