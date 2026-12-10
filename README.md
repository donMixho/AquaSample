# ![Logo AquaSample](docs/diseno/logo.png)

# AquaSample · ALDEMAR SpA

App móvil para registrar, contar y revisar muestras de choritos, con trazabilidad por **centro, tren, línea y fecha**. Funciona sin internet y sincroniza con un backend propio cuando vuelve la conexión.

**Equipo Los Royales (N° 4)** · DSY1105 Desarrollo de Aplicaciones Móviles · DUOC UC · **APK v1.2** (versionCode 3)

| Integrante | Rol en el equipo |
|---|---|
| Franco Ruz | Líder |
| Antoine Rivas | Frontend |
| Matías Mena | Backend |
| Leandro Ruiz | Tester |

---

## 1. Qué hace la app

| Rol | Qué puede hacer |
|---|---|
| **Operador** | Crea la muestra (formulario, foto y conteo), la guarda como borrador o la envía, y reenvía las muestras observadas. |
| **Supervisor** | Revisa: valida, observa con comentario, corrige el conteo y elimina. Ve el dashboard y exporta. |
| **Analista** | Solo consulta: historial con filtros, dashboard y exportación PDF/CSV. |
| **Administrador** | Todo lo anterior, más **Gestión de cuentas** (rol y activar/desactivar) y la vista de permisos por rol. |

```mermaid
flowchart LR
    A[Operador crea muestra<br/>formulario + foto + conteo] -->|Guardar borrador| B[BORRADOR<br/>solo en el teléfono]
    B -->|Enviar| C[PENDIENTE_REVISION]
    A -->|Guardar muestra| C
    C -->|Supervisor valida| D[VALIDADA]
    C -->|Supervisor observa| E[OBSERVADA]
    E -->|Operador corrige y reenvía| F[CORREGIDA]
    F -->|Supervisor valida| D
    D --> G[Analista: historial y exportar PDF/CSV]
```

### Datos de muestra

- **Centros**: Centro Huar (Isla Huar, Calbuco), Centro Chidhuapi, Centro Calbuco y Centro Quellón.
- **Modo demostración** (botón en el login): tres muestras de ejemplo (`MUE-2026-001` validada, `-002` observada, `-003` pendiente) en una base separada que no se sincroniza.
- **Cuentas que crea el backend**: `anto.supervisor@aldemar.cl` y `anto.rivas@duocuc.cl` (Supervisor) y `analista@aldemar.cl` (Analista).
- Todos los datos y fotos son ficticios.

---

## 2. Antes de la defensa (checklist)

1. **Backend**: `cd backend` → `mvn spring-boot:run` → abrir <http://localhost:8080/swagger-ui.html>.
2. **Teléfono por USB** con la APK firmada instalada → `adb reverse tcp:8080 tcp:8080`.
3. En la app: menú ⋮ → **Mi perfil** → URL `http://127.0.0.1:8080/api/`.
4. **Administrador**: en Swagger, `POST /api/auth/token` con `{"username":"defensa","role":"ADMIN"}` → **Authorize** (pegar solo el token) → `PUT /api/users/{tu-correo}` con `{"email":"tu-correo","role":"ADMIN","active":true}`. Cerrar sesión y volver a entrar en la app.
5. Abrir `aldemar` en Android Studio y dejar listos los archivos de la tabla de la sección 3.
6. Tener una imagen en la galería del teléfono, el tablero de Trello y los commits propios en GitHub.
7. **Usuarios de prueba por rol** (las contraseñas las entrega el equipo; no se escriben aquí):
   - Operador: `operador.prueba@aldemar.cl`
   - Supervisor: `supervisor.prueba@aldemar.cl`
   - Analista: `analista.prueba@aldemar.cl`
8. **Demo sin conexión**: activar el modo avión → aparece el aviso "Sin conexión" → crear y guardar la muestra (queda en el teléfono) → quitar el modo avión → pulsar **Sincronizar ahora** en la franja de pendientes → revisarla con `GET /api/samples/{code}` en Swagger.
9. **Plan B**:
   - Proyectar el celular en el computador con **scrcpy** (`scrcpy` con el teléfono por USB), por si el proyector no muestra bien la pantalla.
   - Tener un **video de respaldo de Swagger** (token, Authorize, GET/POST/PUT/DELETE) por si el backend o la red fallan durante la defensa.

---

## 3. Guion de la defensa (15 min)

Flujo sugerido por la pauta: **operador** crea la muestra, saca la foto, marca y ajusta el conteo y la envía → **supervisor** la revisa y valida → **analista** consulta el historial y exporta.

Las rutas de la app son relativas a `aldemar/app/src/main/java/com/aldemar/aquasample/`.

| # | Qué mostrar | Dónde está el código | Qué explicar |
|---|---|---|---|
| 1 | APK instalada y firmada | `aldemar/app/build.gradle.kts` (`signingConfigs`) | La firma lee `keystore.properties`; el `.jks` no está en GitHub (sección 5). |
| 2 | Arquitectura MVVM | `ui/screens/` → `ui/viewmodel/` → `data/repository/` → `data/local/` y `data/remote/` | La pantalla solo dibuja; el ViewModel tiene el estado (`StateFlow`) y las reglas; el Repository decide si va a Room o al backend. |
| 3 | Formulario con errores | `ui/viewmodel/SampleValidation.kt`, `SampleCreateViewModel.kt` | Dejar tren vacío o tramo `0`: los mensajes por campo salen del ViewModel (`fieldErrors`), no de la pantalla. |
| 4 | Foto con cámara y galería | `ui/components/CameraCapture.kt`, `ui/screens/sample/PhotoCaptureScreen.kt`, `data/repository/PhotoStorage.kt` | CameraX + selector de fotos. El permiso de cámara se pide en tiempo de ejecución. La foto queda en almacenamiento privado (`filesDir/images`) con el código de la muestra en el nombre. |
| 5 | Conteo sobre la foto | `ui/components/MarkedPhotoViewer.kt`, `ui/screens/sample/CountObservationsScreen.kt` | Zoom, marcas, deshacer y ajuste manual: total = marcas + ajuste. |
| 6 | Guardar sin internet | `data/local/entity/SampleEntity.kt`, `data/local/dao/SampleDao.kt`, `worker/SyncSamplesWorker.kt`, `data/remote/backend/SampleSyncer.kt` | Room guarda la muestra como `PENDIENTE_SINCRONIZACION`. WorkManager la envía cuando hay red: POST y, si responde 409, PUT por `code`, así no se duplican IDs. |
| 7 | Revisión del supervisor | `ui/screens/review/SupervisorReviewScreen.kt`, `ui/viewmodel/SupervisorReviewViewModel.kt` | Validar, observar (exige comentario), corregir y eliminar. El badge cambia de color con animación. |
| 8 | Historial, dashboard y exportar | `ui/screens/home/HomeScreen.kt`, `ui/screens/dashboard/DashboardScreen.kt`, `data/export/ReportExporter.kt` | Filtros por centro, tren, línea, estado y fechas. El PDF/CSV trae fecha, centro, tren, línea, total y revisión (solo muestras validadas). |
| 9 | Estados y animaciones | `HomeScreen.kt` (`AnimatedVisibility`), `ui/components/StatusBadge.kt` (`animateColorAsState`), `ui/components/NetworkStatus.kt` (`rememberIsOnline`), `worker/SyncSamplesWorker.kt` (`SyncScheduler.syncManual`) | Cargando, error con "Reintentar", lista vacía y aviso de muestras pendientes de sincronizar. Aviso **"Sin conexión"** con `AnimatedVisibility`: `NetworkStatus.kt` escucha la red del sistema y la franja aparece y desaparece sola. Botón **"Sincronizar ahora"** en la franja de pendientes: encola un envío con nombre propio y `REPLACE`, para no esperar detrás de un reintento (no aparece en modo demostración). |
| 10 | Backend y Swagger | `backend/.../SampleController.java`, `UserAccountController.java`, `ApiSecurity.java` | Entidades `SampleRecord` y `UserAccount`; los permisos por rol están en `ApiSecurity`. Probar un GET, POST, PUT o DELETE en Swagger y repetir el alta desde la app. |
| 11 | API externa | `data/remote/marine/OpenMeteoMarineApi.kt`, `ui/components/MarineConditionsCard.kt` | Open-Meteo Marine con su propio Retrofit, separado del backend propio. Es un dato **referencial estimado**, no una medición del centro. |
| 12 | Pruebas unitarias | `aldemar/app/src/test/...` (por ejemplo `SampleValidationTest`, `EftFeaturesTest`) | Ejecutar una prueba y mostrar el reporte JaCoCo (sección 4). Con MockK se simulan el repositorio, el backend y Firebase. Prueba de interfaz (Compose) del **formulario inválido**: `aldemar/app/src/androidTest/.../FormFlowTest.kt` (`emptyTrainAndLineShowRequiredErrorUnderEachField` y `zeroSectionLengthShowsItsErrorMessage`). |
| 13 | Administrador | `ui/components/AccountsDialog.kt`, `ui/viewmodel/AccountsViewModel.kt` | Cambiar el rol de una cuenta: el backend lo aplica en el siguiente request y la app lo lee al iniciar sesión. |
| 14 | Mis aportes | GitHub (commits) y Trello | Qué pantallas, reglas, servicios o pruebas hice yo. |

**Cambios en vivo típicos que puede pedir el docente:**
- **Validación del tramo o la cantidad**: `SampleValidation.validateLength` / `validateCount` (el límite del tramo es `SampleFormat.MAX_LENGTH_CM`).
- **Marcas, conteo u observaciones**: `SampleCreateViewModel` (`addMarker`, `undoLastMarker`, `updateCount`) y `SampleValidation.validateObservations`.
- **Cambiar un dato o estado y verlo en el backend**: editar desde la revisión → sincroniza → revisar con `GET /api/samples/{code}` en Swagger.

**POO y excepciones (ejemplos):** `sealed class Screen` (rutas), `interface AuthRepository` con dos implementaciones (Firebase y la de pruebas), `abstract class AquaSampleDatabase : RoomDatabase()`, `enum class UserRole` con los permisos de cada rol, y `try/catch` en los ViewModels con mensajes en pantalla.

**Room en vivo:** Android Studio → App Inspection → Database Inspector → `aquasample_aldemar.db` (cuenta real) o `aquasample_demo.db` (demostración).

```sql
SELECT code, center, train, line, manualCount, reviewStatus, syncStatus
FROM samples ORDER BY timestamp DESC LIMIT 10;
```

---

## 4. Instalación, pruebas y endpoints

**Requisitos**: Android Studio, JDK 21 para Gradle, SDK 35, `google-services.json` en `aldemar/app/`. Backend con JDK 17+ y Maven.

```bash
# Backend (H2 local; perfil MySQL en application-mysql.yml)
cd backend && mvn spring-boot:run

# App: pruebas + cobertura + APK firmada
cd aldemar && ./gradlew testDebugUnitTest jacocoTestReport assembleRelease
#   cobertura → app/build/reports/jacoco/jacocoTestReport/html/index.html
#   APK       → app/build/outputs/apk/release/app-release.apk

# Backend: pruebas + cobertura
cd backend && mvn test        # → target/site/jacoco/index.html
```

**Resultados (08-12-2026):**

| Proyecto | Pruebas | Cobertura de líneas (JaCoCo) |
|---|---|---|
| App Android (unitarias) | 106 de 106 | 95,7 % total · `ui/viewmodel` 95,4 % · `data/repository` 94,9 % |
| Backend | 13 de 13 | 95,3 % |

**Pruebas de interfaz (Compose UI Test, en el teléfono)** — `aldemar/app/src/androidTest/` (16 pruebas en total):

| Prueba de `FormFlowTest` | Qué verifica | Resultado |
|---|---|---|
| `createSampleSurvivesActivityRecreationAndAppearsInHistory` | Crea una muestra completa (formulario, foto, conteo), sobrevive a la rotación y aparece en el historial; el operador no ve "Validar" ni "Observar". | OK en Samsung A35 (27-10-2026, 9 de 9 pruebas de interfaz) |
| `emptyTrainAndLineShowRequiredErrorUnderEachField` | Tren y línea vacíos: "Este campo es obligatorio." bajo cada campo y no avanza a la foto. | Nueva; compila, pendiente de correr en el teléfono |
| `zeroSectionLengthShowsItsErrorMessage` | Tramo `0`: "La longitud debe ser mayor que cero." bajo el campo y no avanza. | Nueva; compila, pendiente de correr en el teléfono |

```bash
# Con el teléfono por USB (adb devices debe mostrarlo)
cd aldemar && ./gradlew connectedDebugAndroidTest
#   reporte → app/build/reports/androidTests/connected/index.html
```

> ⚠️ `connectedDebugAndroidTest` instala la versión debug y **desinstala la app del teléfono al terminar** (se borran sus datos locales). Si ya está instalada la APK release, puede pedir desinstalarla antes por la firma distinta. Después, volver a instalar la release: `adb install -r app/build/outputs/apk/release/app-release.apk`.

**Endpoints propios** (documentados en Swagger: <http://localhost:8080/swagger-ui.html>):

| Método | Ruta | Quién |
|---|---|---|
| `POST` | `/api/auth/token` | Público (token local para la defensa sin internet) |
| `GET` | `/api/samples`, `/api/samples/validated`, `/api/samples/{code}` | Cualquier rol activo |
| `POST` / `PUT` | `/api/samples`, `/api/samples/{code}` | Operador, Supervisor, Admin |
| `PUT` | `/api/samples/{code}/review` | Supervisor, Admin |
| `PUT` | `/api/samples/{code}/photo-metadata` | Operador, Supervisor, Admin |
| `DELETE` | `/api/samples/{code}` | Supervisor, Admin |
| `GET` | `/api/users/me` | Cualquier usuario autenticado |
| `GET` / `PUT` | `/api/users`, `/api/users/{email}` | Admin |

El backend acepta tokens de Firebase (la app) y tokens locales (Swagger). Si el correo está en `user_account`, manda el rol que asignó el Administrador; una cuenta desactivada no tiene acceso. Sin token responde 401; con un rol sin permiso, 403.

**API externa**: Open-Meteo Marine (`https://marine-api.open-meteo.com`), con caché en DataStore para verla sin conexión.

**Conexión de la app con el backend**: emulador `http://10.0.2.2:8080/api/`; teléfono por USB con `adb reverse tcp:8080 tcp:8080` y `http://127.0.0.1:8080/api/`. El modo demostración no sincroniza.

---

## 5. Firma de la APK

1. Crear la llave **una vez**: `keytool -genkeypair -v -keystore aquasample-release.jks -alias aquasample -keyalg RSA -keysize 2048 -validity 10000` (en `aldemar/`).
2. Copiar `aldemar/keystore.properties.example` a `aldemar/keystore.properties` y completar las contraseñas.
3. `./gradlew assembleRelease` (o Build → Generate Signed App Bundle / APK en Android Studio).

`*.jks` y `keystore.properties` están en `.gitignore`: la llave y las contraseñas nunca se suben a GitHub ni a AVA.

---

## 6. Evidencia

**Swagger**

![Documentación Swagger](docs/imagenes/documentacion-swagger.png)

**Integración app ↔ backend** (`AquaSampleBackendApi.kt` / `SampleController.java`)

![Integración — Android](docs/imagenes/microservicio_android.png)

![Integración — Backend](docs/imagenes/microservicio_backend.png)

**Pruebas unitarias en Android Studio**

![SampleValidationTest](<docs/imagenes/Captura de pantalla 2026-12-03 162318.png>)

![SampleFilterTest](<docs/imagenes/Captura de pantalla 2026-12-03 162348.png>)

**Trello**

![Tablero Trello AquaSample](<docs/imagenes/Captura de pantalla 2026-12-03 161041.png>)

**Paleta**: principal `#00509E`, secundario `#4DA6FF`, fondo `#F5F5F5`, texto `#212121`, validado `#2E7D32`, alerta `#FF6D2D` (tonos marinos y alto contraste para leer en terreno).
