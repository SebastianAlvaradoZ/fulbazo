# Informe final de preparación de Fulbazo

## Base y alcance

El trabajo se hizo en `feature/fulbazo-finalizacion`, creada desde `origin/develop` en `768958e`. Al iniciar, `origin/main` tenía 11 commits adicionales. Se respetó la base indicada por el equipo. El recordatorio periódico agregado en `main` queda fuera de esta rama. No se fusionaron ramas, no se publicó esta rama y no se cambiaron reglas ni datos de producción.

## Cambios implementados

| Área | Resultado | Archivos principales |
| --- | --- | --- |
| Solicitud de eliminación | Mi perfil ofrece un diálogo de confirmación con contraseña. Firebase reautentica al usuario y la app registra una solicitud de Firestore por UID con hora del servidor. Tras obtener una confirmación de la solicitud, se cierra la sesión y se vuelve a Login. | `ProfileScreen.kt`, `ProfileViewModel.kt`, `AuthRepository.kt`, `FirebaseAuthRepository.kt`, `firestore.rules` |
| Incorporación a un partido | Firestore actualiza el cupo y la invitación o solicitud en una sola transacción. Los reintentos con el mismo resultado son idempotentes y la interfaz distingue partido lleno, cerrado, red y permisos. | `FirestoreInvitationRepository.kt`, `FirestoreJoinRequestRepository.kt`, `MatchParticipation.kt`, `InvitationsViewModel.kt`, `MatchDetailViewModel.kt` |
| Gestión de partidos | El anfitrión puede editar la descripción y cancelar un partido futuro con confirmación. El listado muestra las solicitudes e invitaciones pendientes como canceladas cuando el partido se cancela. Las reglas impiden aceptarlas. Las evaluaciones se habilitan 90 minutos después del inicio, o si el partido ya está marcado como finalizado. | `Match.kt`, `MatchRepository.kt`, `FirestoreMatchRepository.kt`, `MatchDetailScreen.kt`, `MyMatchesViewModel.kt`, `RatePlayersViewModel.kt` |
| Recuperación | Login solicita el enlace de restablecimiento de contraseña tras validar el correo. La confirmación es igual para correos registrados y desconocidos. | `LoginUiState.kt`, `LoginViewModel.kt`, `LoginScreen.kt`, `FirebaseAuthRepository.kt` |
| Seguridad | Las reglas exigen invitaciones pendientes, transiciones válidas, reservas de cupos consistentes, partido terminado y puntuaciones de 1 a 5. Limitan los campos permitidos en el perfil público y mantienen la lectura privada restringida al titular. La pantalla de perfil consulta invitaciones enviadas por la propia cuenta para respetar las reglas de listado. El catálogo RTDB conserva lectura pública y escrituras cerradas. | `firestore.rules`, `database.rules.json`, `firebase.json`, `firebase-tests/` |
| Mapa y errores | Se conserva la caché de losas y se diferencian acceso denegado, conexión y catálogo inválido. El mapa puede volver a suscribirse al feed de partidos. El estado de las solicitudes y la iluminación se muestran como información. | `OfflineFirstCourtRepository.kt`, `CourtRepository.kt`, `MapViewModel.kt`, `MapScreen.kt`, `CourtDetailSheet.kt`, `MyMatchesScreen.kt` |
| Privacidad y rendimiento | El widget asocia su caché con la cuenta. Las invitaciones se etiquetan por usuario y se retiran al cambiar de sesión. Se deshabilitan las copias de seguridad de la app. La propuesta de equipos usa alias temporales en Gemini y el resumen omite el apodo explícito. La consulta de calificaciones filtra en Firestore por evaluador y partido. | `NextMatchState.kt`, `NextMatchUpdater.kt`, `InvitationNotifier.kt`, `AndroidManifest.xml`, `data_extraction_rules.xml`, `GeminiAiRepository.kt`, `FirestoreStatsRepository.kt` |

## Decisiones pendientes y requisitos para activar la eliminación

La solicitud queda **deshabilitada por defecto**. El documento administrativo `configuracion/eliminarCuenta` solo debe habilitarse cuando exista un procesador servidor auditado. Un documento en `solicitudesBorrado/{uid}` representa una solicitud recibida, no una cuenta eliminada.

1. Aprobar qué hacer con comentarios libres, valoraciones, reportes y partidos históricos. Precisar políticas de eliminación o desidentificación y cómo invalidar los resúmenes que dependan de esos datos.
2. Implementar el procesador idempotente con Admin SDK en un proyecto Firebase de staging. Debe registrar el avance, bloquear nuevas escrituras de la cuenta, revocar sesiones, limpiar el perfil público y privado, el apodo y las relaciones, decidir qué hacer con partidos futuros y borrar Auth al final. Debe reanudar con seguridad tras fallos parciales.
3. Probar dos cuentas de staging, incluyendo reautenticación, reintento, fallo temporal y verificación de datos remanentes. Definir la limpieza o el aislamiento de la caché persistente privada de Firestore. El widget y las notificaciones ya tienen separación por sesión. Room contiene el catálogo público y se conserva.
4. Obtener autorización específica para desplegar el procesador, las reglas y los índices. Revisar los perfiles antiguos que puedan conservar campos privados en documentos públicos antes de la activación.

## Otros pendientes

- La cancelación impide nuevas aceptaciones y resuelve su presentación en las listas. Los documentos pendientes conservan su estado almacenado. Falta acordar si se migran o cierran mediante un trabajo de servidor y cómo avisar a los participantes.
- La edición cubre la descripción. Reprogramar fecha, hora, losa o cupos requiere política de notificación y tratamiento de reservas existentes. La duración de 90 minutos es un supuesto de trabajo explícito, compartido por Kotlin y las reglas.
- Quedan por definir la verificación obligatoria de correo y la recuperación de cuentas Auth cuyo registro quedó interrumpido antes de guardar el perfil. No se bloqueó el acceso a cuentas existentes.
- Se deben validar Auth, el enlace de recuperación, App Check, Maps e índices con un entorno de staging. Gemini sigue recibiendo texto de comentarios, que puede incluir datos personales escritos por usuarios. Falta acordar su tratamiento antes de usarlo con datos reales.
- Las consultas generales de partidos, los recordatorios de `main`, el push con app cerrada, la administración del catálogo y CI quedan como trabajo posterior. Ningún cambio de `main` se incorporó automáticamente.

## Validación

- `testDebugUnitTest` con Temurin 25 ARM64. **205 aprobadas**, sin fallos ni omisiones.
- `assembleDebug` con Temurin 25 ARM64. Correcta. APK en `app/build/outputs/apk/debug/app-debug.apk`, excluido de Git.
- Firebase Emulator Suite con el proyecto local `demo-fulbazo`. **11 aprobadas**, diez de Firestore y una de Realtime Database. Incluye la competencia por el último cupo, la transacción de aceptación, el cierre por cancelación, la protección de campos privados y la autenticación reciente para solicitudes de borrado.
- `connectedDebugAndroidTest` inicial en Pixel 6, Android 15. **41 aprobadas, una fallida y cinco omitidas** de 47. Falló `AuthFlowTest.completeRegister_goesToMap` por tiempo de espera. Se omitieron el caso alternativo sin clave de Maps, las pruebas de servicios reales y la captura manual. Se precisó el selector de día del calendario en la prueba de registro.
- Repetición instrumentada sobre la versión final. **13 aprobadas**, sin fallos ni omisiones, en Auth, perfil de jugador, detalle y Mis partidos. Incluyó el registro completo que había fallado. La suite de 47 no se repitió completa tras ese ajuste.
- `git diff --check` pasó. Los commits excluyen las credenciales revisadas, los archivos locales de configuración y los APK.

Para repetir las pruebas de reglas con el proyecto de demostración local:

```sh
npm --prefix firebase-tests install
npx firebase-tools@15.37.0 emulators:exec --project demo-fulbazo --only firestore,database 'npm --prefix firebase-tests test'
```
