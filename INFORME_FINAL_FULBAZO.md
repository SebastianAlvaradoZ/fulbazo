# Informe final de preparación de Fulbazo

## Base y alcance

El trabajo se hizo en `feature/fulbazo-finalizacion`, creada desde `origin/develop` en `768958e`. Al iniciar, `origin/main` tenía 11 commits adicionales. Se respetó la base indicada por el equipo. El recordatorio periódico agregado en `main` queda fuera de esta rama. No se fusionaron ramas, no se publicó esta rama y no se cambiaron reglas ni datos de producción.

## Cambios implementados

| Área | Resultado | Archivos principales |
| --- | --- | --- |
| Solicitud de eliminación | Mi perfil ofrece un diálogo de confirmación con contraseña. Firebase reautentica al usuario y la app registra una solicitud de Firestore por UID con hora del servidor. Tras obtener una confirmación de la solicitud, se muestra una confirmación de recepción, se cierra la sesión y se vuelve a Login. El inventario servidor de solo lectura permite contar los datos relacionados sin exponer su contenido ni modificarlos. | `ProfileScreen.kt`, `ProfileViewModel.kt`, `AuthRepository.kt`, `FirebaseAuthRepository.kt`, `firestore.rules` |
| Incorporación a un partido | Firestore actualiza el cupo y la invitación o solicitud en una sola transacción. Los reintentos con el mismo resultado son idempotentes y la interfaz distingue partido lleno, cerrado, red y permisos. | `FirestoreInvitationRepository.kt`, `FirestoreJoinRequestRepository.kt`, `MatchParticipation.kt`, `InvitationsViewModel.kt`, `MatchDetailViewModel.kt` |
| Gestión de partidos | El anfitrión puede editar la descripción, cambiar fecha y hora futuras en hora de Lima y cancelar un partido futuro. La reprogramación conserva losa, cupos, jugadores e invitaciones. Al cancelar, las reglas bloquean nuevas respuestas y Cloud Functions cambia los pendientes a `CANCELLED` con marca de cierre, por lotes y con reintentos. Las evaluaciones se habilitan 90 minutos después del inicio, o si el partido ya está marcado como finalizado. | `Match.kt`, `MatchRepository.kt`, `FirestoreMatchRepository.kt`, `MatchDetailScreen.kt`, `MyMatchesViewModel.kt`, `RatePlayersViewModel.kt`, `functions/match-cancellation.js` |
| Recuperación | Login solicita el enlace de restablecimiento de contraseña tras validar el correo. La confirmación es igual para correos registrados y desconocidos. | `LoginUiState.kt`, `LoginViewModel.kt`, `LoginScreen.kt`, `FirebaseAuthRepository.kt` |
| Seguridad | Las reglas exigen invitaciones pendientes, transiciones válidas, reservas de cupos consistentes, partido terminado y puntuaciones de 1 a 5. Limitan los campos permitidos en el perfil público y mantienen la lectura privada restringida al titular. La pantalla de perfil consulta invitaciones enviadas por la propia cuenta para respetar las reglas de listado. El catálogo RTDB conserva lectura pública y escrituras cerradas. | `firestore.rules`, `database.rules.json`, `firebase.json`, `firebase-tests/` |
| Mapa y errores | Se conserva la caché de losas y se diferencian acceso denegado, conexión y catálogo inválido. El mapa puede volver a suscribirse al feed de partidos. El estado de las solicitudes y la iluminación se muestran como información. | `OfflineFirstCourtRepository.kt`, `CourtRepository.kt`, `MapViewModel.kt`, `MapScreen.kt`, `CourtDetailSheet.kt`, `MyMatchesScreen.kt` |
| Privacidad y rendimiento | El widget asocia su caché con la cuenta. Las invitaciones se etiquetan por usuario y se retiran al cambiar de sesión. Se deshabilitan las copias de seguridad de la app. La propuesta de equipos usa alias temporales en Gemini y el resumen omite el apodo explícito. La consulta de calificaciones filtra en Firestore por evaluador y partido. | `NextMatchState.kt`, `NextMatchUpdater.kt`, `InvitationNotifier.kt`, `AndroidManifest.xml`, `data_extraction_rules.xml`, `GeminiAiRepository.kt`, `FirestoreStatsRepository.kt` |

## Decisiones pendientes y requisitos para activar la eliminación

La solicitud queda **deshabilitada por defecto**. El documento administrativo `configuracion/eliminarCuenta` solo debe habilitarse cuando exista un procesador servidor auditado. Un documento en `solicitudesBorrado/{uid}` representa una solicitud recibida, no una cuenta eliminada.

1. **Decisiones del equipo.** Aprobar qué se borra, qué se desidentifica y qué se retiene, con plazos, para comentarios, valoraciones, reportes, partidos históricos y resúmenes de IA. Decidir si los partidos futuros del anfitrión se cancelan o se transfieren y cómo avisar a sus participantes. Acordar limpieza de caché privada de Firestore, tratamiento de copias históricas y canal para confirmar el resultado final.
2. **Proyecto Firebase de staging.** Confirmar ID, ubicación de Firestore y región de Functions, plan Blaze para desplegar y disponibilidad de Auth, Firestore, Cloud Functions de segunda generación y sus servicios de eventos. Facilitar una app Android de staging y cuentas de prueba. Las credenciales deben quedar en la consola o en el mecanismo de acceso del equipo. [Cloud Functions y plan Blaze](https://firebase.google.com/docs/functions/get-started) · [Ubicaciones de Functions](https://firebase.google.com/docs/functions/locations)
3. **Permisos delegados.** Identificar quién desplegará Rules y Functions. Para Functions, delegar los roles `roles/cloudfunctions.admin` y `roles/iam.serviceAccountUser` sobre la cuenta de ejecución, además del acceso de publicación de reglas para quien corresponda. El futuro procesador necesita leer, listar y mutar los documentos previstos de Firestore y consultar, revocar y eliminar usuarios de Auth. Si el inventario del proyecto identifica datos de cuenta fuera de Firestore, conceder acceso adicional solo a los almacenes y rutas aprobados. Usar la identidad administrada de ejecución, sin claves JSON en el repositorio. [Permisos IAM de Firebase](https://firebase.google.com/docs/projects/iam/permissions)
4. **Procesador y activación.** A partir de la política aprobada, implementar bloqueo de escrituras de cuentas pendientes, revocación de sesiones, limpieza reanudable y borrado de Auth al final. Validar con cuentas desechables que los datos propios desaparecen y las referencias legítimas de terceros quedan consistentes. Revisar también perfiles antiguos, reportes ligados a los comentarios y resúmenes derivados. Habilitar `configuracion/eliminarCuenta.habilitado` solo después de la aprobación y las pruebas de staging. El inventario actual es una ayuda de planificación y no se expone como endpoint.

## Otros pendientes

- El cierre persistente está implementado y probado en el emulador. Requiere publicar el disparador y las reglas, con autorización aparte. Los partidos que ya estaban cancelados antes de activar el disparador requieren una ejecución de regularización aprobada. No se implementó un aviso push al cancelar.
- Se puede cambiar la descripción y reprogramar la fecha y hora. Los clientes ven la fecha actualizada desde el mismo documento. No se envían avisos push por reprogramación ni se modifican losa o cupos desde este flujo. La duración de 90 minutos sigue siendo un supuesto de trabajo compartido por Kotlin y las reglas.
- Quedan por definir la verificación obligatoria de correo y la recuperación de cuentas Auth cuyo registro quedó interrumpido antes de guardar el perfil. No se bloqueó el acceso a cuentas existentes.
- Se deben validar Auth, el enlace de recuperación, App Check, Maps e índices con un entorno de staging. Gemini sigue recibiendo texto de comentarios, que puede incluir datos personales escritos por usuarios. Falta acordar su tratamiento antes de usarlo con datos reales.
- Las consultas generales de partidos, los recordatorios de `main`, el push con app cerrada, la administración del catálogo y CI quedan como trabajo posterior. Ningún cambio de `main` se incorporó automáticamente.

## Validación

- `testDebugUnitTest` con Temurin 25 ARM64. **206 aprobadas**, sin fallos ni omisiones.
- `assembleDebug` con Temurin 25 ARM64. Correcta. APK en `app/build/outputs/apk/debug/app-debug.apk`, excluido de Git.
- Firebase Emulator Suite con el proyecto local `demo-fulbazo`. **14 aprobadas**, once de Firestore, una de Realtime Database y dos de integración con el código servidor. Incluye reprogramación autorizada, competencia por el último cupo, cierre real de 202 pendientes con reintento y un inventario de datos que no modifica documentos. Validado también con Node 22.23.5, el mismo major configurado para Functions.
- `connectedDebugAndroidTest` completo después de los últimos cambios, Pixel 6 con Android 15. **42 aprobadas, 0 fallidas y 5 omitidas** de 47. Pasó el registro que había fallado en la corrida anterior. Se omitieron el caso alternativo sin clave de Maps, tres pruebas manuales de servicios reales y la captura manual.
- `git diff --check` pasó. Los commits excluyen las credenciales revisadas, los archivos locales de configuración y los APK.

Estos comandos repiten las pruebas con el proyecto de demostración local.

```sh
npm --prefix firebase-tests install
npm --prefix functions ci
npx firebase-tools@15.37.0 emulators:exec --project demo-fulbazo --only firestore,database,functions 'npm --prefix firebase-tests test && node --test functions/test/*.test.js'
```
