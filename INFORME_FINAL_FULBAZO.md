# Informe final de preparación de Fulbazo

## Base y alcance

El trabajo se hizo en `feature/fulbazo-finalizacion`, creada desde `origin/develop` en `768958e`. Al iniciar, `origin/main` tenía 11 commits adicionales. Se respetó la base indicada por el equipo. El recordatorio periódico agregado en `main` queda fuera de esta rama. No se fusionaron ramas, no se publicó esta rama y no se cambiaron reglas ni datos de producción.

## Cambios implementados

| Área | Resultado | Archivos principales |
| --- | --- | --- |
| Solicitud de eliminación | Mi perfil ofrece un diálogo de confirmación con contraseña. Firebase reautentica al usuario y la app registra una solicitud de Firestore por UID con hora del servidor. Tras obtener una confirmación de la solicitud, se muestra una confirmación de recepción, se cierra la sesión y se vuelve a Login. El procesador de segunda generación revoca sesiones, limpia datos de cuentas elegibles y elimina Auth al final. La opción se oculta mientras el servicio no está habilitado. | `ProfileScreen.kt`, `ProfileViewModel.kt`, `AuthRepository.kt`, `FirebaseAuthRepository.kt`, `functions/account-deletion.js`, `firestore.rules` |
| Incorporación a un partido | Firestore actualiza el cupo y la invitación o solicitud en una sola transacción. Los reintentos con el mismo resultado son idempotentes y la interfaz distingue partido lleno, cerrado, red y permisos. El envío grupal divide los destinatarios en lotes de cinco, compatibles con el presupuesto de lecturas de las reglas. Los lotes ya confirmados se conservan si falla uno posterior. | `FirestoreInvitationRepository.kt`, `FirestoreJoinRequestRepository.kt`, `MatchParticipation.kt`, `InvitationsViewModel.kt`, `MatchDetailViewModel.kt` |
| Gestión de partidos | El anfitrión puede editar la descripción, cambiar fecha y hora futuras en hora de Lima y cancelar un partido futuro. La reprogramación conserva losa, cupos, jugadores e invitaciones. Al cancelar, las reglas bloquean nuevas respuestas y Cloud Functions cambia los pendientes a `CANCELLED` con marca de cierre, por lotes y con reintentos. Las evaluaciones se habilitan 90 minutos después del inicio, o si el partido ya está marcado como finalizado. | `Match.kt`, `MatchRepository.kt`, `FirestoreMatchRepository.kt`, `MatchDetailScreen.kt`, `MyMatchesViewModel.kt`, `RatePlayersViewModel.kt`, `functions/match-cancellation.js` |
| Recuperación | Login solicita el enlace de restablecimiento de contraseña tras validar el correo. La confirmación es igual para correos registrados y desconocidos. | `LoginUiState.kt`, `LoginViewModel.kt`, `LoginScreen.kt`, `FirebaseAuthRepository.kt` |
| Seguridad | Las reglas exigen invitaciones pendientes, transiciones válidas, reservas de cupos consistentes, partido terminado y puntuaciones de 1 a 5. Limitan los campos permitidos en el perfil público y mantienen la lectura privada restringida al titular. La pantalla de perfil consulta invitaciones enviadas por la propia cuenta para respetar las reglas de listado. El catálogo RTDB conserva lectura pública y escrituras cerradas. | `firestore.rules`, `database.rules.json`, `firebase.json`, `firebase-tests/` |
| Mapa y errores | Se conserva la caché de losas y se diferencian acceso denegado, conexión y catálogo inválido. El mapa puede volver a suscribirse al feed de partidos. El estado de las solicitudes y la iluminación se muestran como información. | `OfflineFirstCourtRepository.kt`, `CourtRepository.kt`, `MapViewModel.kt`, `MapScreen.kt`, `CourtDetailSheet.kt`, `MyMatchesScreen.kt` |
| Privacidad y rendimiento | El widget asocia su caché con la cuenta. Las invitaciones se etiquetan por usuario y se retiran al cambiar de sesión. Se deshabilitan las copias de seguridad de la app. La propuesta de equipos usa alias temporales en Gemini y el resumen omite el apodo explícito. La consulta de calificaciones filtra en Firestore por evaluador y partido. | `NextMatchState.kt`, `NextMatchUpdater.kt`, `InvitationNotifier.kt`, `AndroidManifest.xml`, `data_extraction_rules.xml`, `GeminiAiRepository.kt`, `FirestoreStatsRepository.kt` |

## Eliminación de cuenta y política de retención

La aplicación oculta la opción hasta que un administrador habilite
`configuracion/eliminarCuenta` con `habilitado: true` y
`politica: solo-sin-historial-v1`. La solicitud requiere el UID propio y
autenticación reciente. El documento tiene estados `PENDING`, `CLEANING`,
`DONE`, `BLOCKED_HISTORY` y `BLOCKED_POLICY`. Firestore bloquea el acceso
normal de cuentas pendientes o en limpieza, manteniendo la lectura de la
solicitud propia. La confirmación de la app indica recepción, y el estado
`DONE` solo se escribe después de eliminar Auth.

Con el esquema conocido, el procesador comprueba elegibilidad antes de
revocar sesiones. Retira relaciones operativas, datos privados, perfil,
apodo, autoevaluación y pertenencia a grupos ajenos. Si la cuenta organizó
un partido futuro, conserva el registro cancelado sin el UID del anfitrión.
Si participaba en un partido futuro ajeno, libera el cupo. Los reintentos
vuelven a comprobar el estado y toleran documentos y cuentas ya eliminados.
Si un partido empieza durante el proceso y todavía hay datos por modificar,
se detiene esa etapa y el trabajo queda para revisión. Un administrador
puede reintentar una tarea en `CLEANING` actualizando `reintentarEn` con
una marca de tiempo del servidor después de resolver la causa.

### Opciones para que el equipo decida

| Opción | Efecto y consecuencias |
| --- | --- |
| Activar solo para cuentas sin historial protegido | Es la política implementada. Si hay partidos históricos, comentarios, valoraciones, reportes propios, resúmenes propios, enlaces de partidos sin datos verificables o subcolecciones desconocidas, la cuenta y sus datos se conservan para revisión. |
| Conservar historial desidentificado | Preserva la información útil para otros jugadores. Requiere revisar referencias indirectas, identificadores compuestos, texto libre, reportes relacionados y resúmenes de IA. Sustituir un nombre en pantalla por una etiqueta no basta si los registros siguen siendo enlazables. |
| Eliminar historial según una política acordada | Reduce la retención de datos, pero puede alterar estadísticas, contextos de moderación y el historial de terceros. Requiere definir los registros que se deben conservar, los plazos y cómo recalcular agregados. |

No se eligió ni activó en un proyecto real ninguna de estas políticas
durante el trabajo. El resultado de auditoría del proceso conserva el
UID y las marcas de tiempo. El equipo debe aprobar también su plazo de
retención, el tratamiento de copias de seguridad y el canal de confirmación
para usuarios que perdieron el acceso después de solicitar el borrado.

### Qué hace falta para staging y para activar el servicio

1. Confirmar el **ID autorizado de staging**, la ubicación de Firestore,
   la región de Functions y el plan Blaze. Habilitar Auth, Firestore,
   Realtime Database y los servicios de eventos de Functions. Facilitar
   la configuración Android de staging y cuentas desechables. No hace
   falta compartir claves de cuenta de servicio. [Cloud Functions](https://firebase.google.com/docs/functions/get-started)
2. Designar quién publica reglas y funciones. Para Functions se requiere
   acceso adecuado de Cloud Functions Admin y Service Account User;
   la identidad de ejecución necesita acceso de lectura y escritura a
   las colecciones aprobadas y permisos de Auth para consultar, deshabilitar,
   revocar y eliminar usuarios. Usar identidad administrada. [Permisos IAM](https://firebase.google.com/docs/projects/iam/permissions)
3. Aprobar la política antes de crear la configuración de activación.
   Verificar el inventario de staging, incluidos perfiles heredados y
   referencias no previstas. No se encontró Firebase Storage en la app
   actual. Si el proyecto externo lo usa, ampliar el inventario y el
   procesador antes de activar el borrado.
4. Aprobar el tratamiento de cuentas con historial, las reglas de caché
   persistente y el cierre de una tarea bloqueada tras una interrupción.
   La caché pública de Room se conserva. Las reglas del servidor bloquean
   escrituras con credenciales antiguas, pero un dispositivo desconectado
   puede seguir teniendo información ya almacenada hasta volver a
   sincronizarse. Los permisos de grupos impiden cambiar el dueño desde
   el cliente. Si se requiere impedir la futura reinserción de un UID
   eliminado en listas de grupos escritas por terceros, validar esos
   cambios desde el servidor antes de la publicación general.

## Otros pendientes

- El cierre persistente está implementado y probado en el emulador. Requiere publicar el disparador y las reglas, con autorización aparte. Los partidos que ya estaban cancelados antes de activar el disparador requieren una ejecución de regularización aprobada. No se implementó un aviso push al cancelar.
- Se puede cambiar la descripción y reprogramar la fecha y hora. Los clientes ven la fecha actualizada desde el mismo documento. No se envían avisos push por reprogramación ni se modifican losa o cupos desde este flujo. La duración de 90 minutos sigue siendo un supuesto de trabajo compartido por Kotlin y las reglas.
- Quedan por definir la verificación obligatoria de correo y la recuperación de cuentas Auth cuyo registro quedó interrumpido antes de guardar el perfil. No se bloqueó el acceso a cuentas existentes.
- El borrado y las reglas se probaron con Auth, Firestore, RTDB y Functions locales. Queda validar en staging el enlace de recuperación, App Check, Maps e índices desplegados. Gemini sigue recibiendo texto de comentarios, que puede incluir datos personales escritos por usuarios. Falta acordar su tratamiento antes de usarlo con datos reales.
- Las consultas generales de partidos, los recordatorios de `main`, el push con app cerrada, la administración del catálogo y CI quedan como trabajo posterior. Ningún cambio de `main` se incorporó automáticamente.

## Validación final

- `testDebugUnitTest` con Temurin 25 ARM64. **206 aprobadas**, sin fallos ni omisiones. `assembleDebug` correcto. APK en `app/build/outputs/apk/debug/app-debug.apk`.
- Firebase Emulator Suite con Node 22 y proyecto ficticio `demo-fulbazo`.
  **20 aprobadas**, 12 de Firestore, una de Realtime Database y siete de integración del servidor.
  Se verificó el borrado de una cuenta desechable mediante un token de Auth,
  la conservación de una cuenta de control, el bloqueo del historial y
  la reanudación mediante una señal administrativa, invitaciones a un grupo de 24 personas y el restablecimiento de contraseña mediante un código emitido por Auth Emulator. No se enviaron correos reales.
- `connectedDebugAndroidTest` completo sobre el código final en Pixel 6 con
  Android 15 y `screenshots=claro`. **43 aprobadas, 0 fallidas y 4 omitidas**
  de 47. La corrida anterior agotó la espera al abrir Perfil en
  `MyStatsFlowTest.profile_showsNicknameAndBothStatsCards`. Se cambió el
  envío a la acción IME del campo de contraseña y se amplió la espera de
  navegación. Pasaron ambas pruebas de estadísticas en la repetición.
- Las cinco omisiones originales se investigaron. La captura pasó con el
  argumento `screenshots=claro`. El detalle de losa en cuadrícula pasó
  desde una compilación de prueba sin clave de Maps. La descarga y
  recuperación de losas pasó con el catálogo público en modo de solo
  lectura y Room en memoria. Las dos pruebas de Gemini real quedan
  pendientes de staging autorizado y un token App Check registrado.
  En total, **45 de 47 casos únicos pasaron** entre la suite completa y las
  dos ejecuciones complementarias.

Los comandos de configuración, pruebas y despliegue autorizado figuran en
[README.md](README.md). No se desplegó a staging ni a producción durante esta
revisión porque no se proporcionó un proyecto de staging autorizado.

## Rúbrica TECSUP

La tabla evalúa la evidencia disponible en esta rama. Los 2,5 puntos son la
meta de evaluación. La rúbrica facilitada no asigna pesos por criterio, así
que la revisión no anticipa una calificación.

| Criterio | Estado | Evidencia comprobada | Qué falta para los 2,5 puntos |
| --- | --- | --- | --- |
| 1. Git y flujo | **CUMPLE** | El historial auditado supera el mínimo: 190 commits descriptivos sin contar merges entre el 10 de noviembre y el 1 de diciembre de 2026. El análisis de 851 blobs del historial no encontró APK, AAB, archivos locales de Firebase ni coincidencias con claves configuradas o patrones comunes. `.gitignore` excluye SDK local, credenciales, paquetes y logs de los emuladores. El único JAR versionado es el wrapper de Gradle, que forma parte del arranque reproducible del proyecto. | Mostrar el historial, el diff y las exclusiones. Confirmar con el docente si interpreta la prohibición de binarios como aplicable también al JAR del wrapper o a los recursos de imagen. |
| 2. MVVM + UDF | **CUMPLE** | `MapViewModel.kt`, `ProfileViewModel.kt` y `MatchDetailViewModel.kt` exponen `StateFlow`; las rutas Compose observan estado y reenvían eventos. `viewModelScope` y Hilt conectan los casos a repositorios separados. `MainActivity.kt` aloja la UI y trata la navegación de entrada. | Mostrar un flujo de ejemplo desde una acción Compose hasta la emisión de estado y el repositorio. La validación inmediata de fecha del diálogo es feedback de UI. El repositorio y las reglas vuelven a validar antes de escribir. |
| 3. Componente de IA | **PARCIAL** | `AiModule.kt` enlaza `GeminiAiRepository.kt` en la app normal. El resumen de reseñas y el reparto de equipos llegan a Firebase AI Logic y tienen estados de carga, error y reintento. Los tests Android ordinarios usan un repositorio falso y el reparto local está indicado por separado. | Ejecutar las dos pruebas de Gemini real con staging y App Check, y demostrar una inferencia real en el flujo de la app. El reparto local, una respuesta de pruebas o un resumen ya guardado no sirven como evidencia de inferencia en vivo. |
| 4. Persistencia | **CUMPLE** | `OfflineFirstCourtRepository.kt`, `CourtDao.kt` y `CourtApi.kt` conectan Room y Retrofit. Las operaciones son asíncronas, se conserva la caché ante fallos y se distinguen los estados. El smoke test del catálogo público verificó descarga, modo avión, caché y reintento, con acceso de solo lectura. | Incluir en la demo la recuperación de conexión y mostrar qué información estaba guardada. |
| 5. Servicios Cloud | **PARCIAL** | Firebase Authentication y Firestore se probaron conjuntamente con cuentas desechables e ID tokens reales emitidos por Auth Emulator. También se verificó Realtime Database y la rama integra Google Maps con un modo sin clave. Los valores locales quedan fuera de Git. | Validar la configuración desplegada de staging con las dos cuentas, los mapas en un dispositivo, App Check y las funciones de segunda generación. Verificar restricciones de la clave de Maps y dejar activa la eliminación solo tras aprobar la política. |
| 6. UI/UX con Material Design 3 | **CUMPLE** | Tema propio claro y oscuro, Compose Material 3, navegación y estados de carga, vacío, error y confirmación. En pares de color muestreados del tema, el contraste va de 6,47:1 en el botón naranja claro a 16,32:1 en el texto principal claro. La suite Compose incluye navegación, errores y capturas. | Pasar una revisión final con texto ampliado y luz ambiente en el teléfono. El muestreo del tema no constituye una auditoría completa de accesibilidad. |
| 7. Publicación en Vitrina | **PARCIAL** | Borrador con título, frase, descripción de 68 caracteres, enlace al repositorio y tres capturas identificadas en la sección siguiente. | Confirmar nombres completos y permiso de publicación del equipo, confirmar docente asesor, adjuntar enlaces finales de demo y pasar la revisión de Vitrina. No se publicó la ficha. |
| 8. Demo y video | **PARCIAL** | Guion de 4 min 15 s y validación en Pixel 6 emulado. ADB solo detectó el emulador. | Hacer una pasada en un teléfono físico con dos cuentas de staging. Grabar y narrar el video de 3 a 5 min con datos de prueba reales, incluida una inferencia sin simulación. Obtener y revisar el enlace de YouTube. |

### Evidencia pendiente de Gemini

| Prueba | Qué verifica | Por qué se omitió |
| --- | --- | --- |
| `GeminiSmokeTest.summarizeReviews_returnsShortText` | Gemini devuelve un resumen no vacío a partir de reseñas de prueba. | Requiere `realGemini=true`, Firebase AI Logic funcional, Internet y un token de App Check de depuración registrado para la app Android de staging. |
| `GeminiSmokeTest.buildTeams_returnsValidSplit` | Gemini devuelve un reparto válido con los IDs esperados y marcado como generado por IA. | Mismos requisitos. Nunca se debe presentar la respuesta local de respaldo como resultado de este smoke test. |

Para ejecutar ambas con el entorno de staging aprobado, instala su configuración
Android y registra el token de App Check en la consola correspondiente.
Usa los campos locales del README y ejecuta el siguiente comando.

```sh
sh ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.vapsa.fulbazo.GeminiSmokeTest \
  -Pandroid.testInstrumentationRunnerArguments.realGemini=true
```

### Ficha para Vitrina

- **Título** · Fulbazo
- **Frase** · Encuentra tu losa, arma tu equipo y juega.
- **Descripción** · Organiza partidos de fútbol en Arequipa y arma equipos equilibrados.
- **Repositorio** · [SebastianAlvaradoZ/fulbazo](https://github.com/SebastianAlvaradoZ/fulbazo). El enlace muestra el repositorio existente. La rama final de esta revisión sigue local.
- **Video y demo** · Enlaces pendientes de grabación, revisión y autorización. Un APK con token de depuración de App Check se usa solo dentro del equipo.
- **Equipo y docente asesor** · Pendientes de confirmación. El README todavía contiene un marcador y el historial Git no acredita la lista oficial.
- **Destino** · [Vitrina](https://vitrina.xrlabs.lat). La ficha se preparó con los campos de la rúbrica proporcionada. No se pudo verificar el formulario web directamente. La publicación requiere revisión docente según la ficha pública de la plataforma. [Vitrina en Google Play](https://play.google.com/store/apps/details?id=com.me7aben.vitrina)

Tres PNG de 1080 × 2400 generados con el código final en el emulador y datos de
prueba. Están en la carpeta local ignorada `captures/vitrina/`. La captura de
Google Maps quedó en carga y la vista de cuadrícula muestra el aviso de la
compilación sin clave. Ambas quedan fuera de la ficha. Para mostrar el mapa,
falta una captura con Google Maps cargado en staging.

| Imagen | Texto alternativo |
| --- | --- |
| `detalle_partido_claro.png` | Detalle con sede, horario, cupos, jugadores y acción para solicitar unirse. |
| `perfil_jugador_claro.png` | Perfil de otro jugador con sus puntuaciones y habilidades. |
| `mi_perfil_claro.png` | Perfil propio con la autoevaluación y la valoración de otros jugadores. |

### Guion narrado de demostración · 4 min 15 s

Antes de grabar, instala en un teléfono el APK de staging con Auth, Maps,
Firestore, AI Logic y App Check configurados. Usa dos cuentas desechables.
Prepara una losa del catálogo y un partido pasado con reseñas guardadas en
Firestore de staging por cuentas de prueba. Prueba por adelantado el acceso,
los permisos y las dos llamadas reales a Gemini. Si una usa un respaldo o
falla, vuelve a grabar una vez resuelto.

| Tiempo | Acción y narración |
| --- | --- |
| 0:00–0:30 | «Fulbazo ayuda a organizar partidos en las losas de Arequipa». Entrar con la primera cuenta y mostrar el mapa y el filtro de una losa. |
| 0:30–1:25 | Crear un partido futuro e invitar a la segunda cuenta. Abrir la bandeja de esa cuenta, aceptar y volver al organizador para mostrar que la incorporación ocupó un único cupo. |
| 1:25–2:00 | Reprogramar fecha y hora y comprobar que ambos usuarios ven el mismo horario, con sus participaciones conservadas. |
| 2:00–3:10 | Abrir el perfil con reseñas reales de prueba y solicitar un resumen nuevo. Desde un partido con jugadores de prueba, generar equipos y mostrar la indicación de resultado de IA. Explicar qué datos usó. |
| 3:10–3:55 | Mostrar perfil, estadísticas y cierre de sesión. Si el equipo aprobó la política y activó el procesador en staging, usar una cuenta desechable separada sin historial para mostrar la solicitud de borrado y su confirmación. |
| 3:55–4:15 | Cerrar con el repositorio y la ficha aprobada. Mencionar las pruebas y dejar fuera correos privados, tokens, claves, perfiles reales y notificaciones personales. |
