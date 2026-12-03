# ![Logo AquaSample](docs/diseno/logo.png)

# AquaSample — Registro y Trazabilidad de Muestras de Choritos (ALDEMAR SpA)

## Índice

- [El Problema](#el-problema)
- [Equipo: Los Royales (N° 4)](#equipo-los-royales-n-4)
- [Historia de Usuario y Flujo](#historia-de-usuario-y-flujo)
  - [Los 3 Roles](#los-3-roles)
- [Paleta de Colores](#paleta-de-colores)
- [Estructura del Proyecto](#estructura-del-proyecto)
  - [Stack Técnico](#stack-técnico)
- [Cómo Ejecutar desde Cero](#cómo-ejecutar-desde-cero)
  - [Paso 1 — Backend Spring Boot](#paso-1--backend-spring-boot)
  - [Paso 2 — App Android](#paso-2--app-android)
  - [Paso 3 — Pruebas y Cobertura JaCoCo](#paso-3--pruebas-y-cobertura-jacoco)
  - [Paso 4 — APK Release Firmada](#paso-4--apk-release-firmada)
- [Detalles Arquitectónicos](#detalles-arquitectónicos)
- [Evidencia](#evidencia)

---

## El Problema

Las operaciones de muestreo en cultivos de mitilicultura usan planillas dispersas, fotos en teléfonos y conteos manuales que requieren retraso y coordinación de viajes. **AquaSample** reemplaza eso: una app móvil donde el operador registra fecha, ubicación, foto y conteo asistido sobre la imagen, todo sin internet. El supervisor revisa y valida en la oficina. Los reportes PDF se exportan con trazabilidad completa. El sistema sincroniza cambios cuando hay red y maneja offline como modo nativo.

## Equipo: Los Royales (N° 4)

| Rol | Integrante |
|---|---|
| Líder | Franco Ruz |
| Frontend | Antoine Rivas |
| Backend | Matías Mena |
| Tester | Leandro Ruiz |

---

## Historia de Usuario y Flujo

**Como operador de muestreo, quiero registrar una muestra en terreno (centro, tren, línea y tramo) con fotografía y conteo asistido incluso sin conexión a internet, para que al recuperar señal se sincronice automáticamente y el supervisor pueda validarla para su exportación en reportes.**

### Los 3 Roles

1. **Operador**: crea muestras en terreno (foto + conteo).
2. **Supervisor**: revisa en la oficina y emite "Validar" o "Observar".
3. **Analista**: consulta historial, dashboard y exporta reportes.

![Flujo UML](docs/diseno/flujo-usuario-uml.png)

---

## Paleta de Colores

| Nombre | Código | Uso |
|---|---|---|
| Principal | `#00509E` | Barras superiores y acciones principales |
| Secundario | `#4DA6FF` | Botones secundarios y selección |
| Fondo | `#F5F5F5` | Fondo general y tarjetas |
| Texto | `#212121` | Lectura general y etiquetas |
| Validado | `#2E7D32` | Muestras aprobadas / éxito |
| Alerta | `#FF6D2D` | Observaciones y errores |

---

## Estructura del Proyecto

```
aldemar/              App Android (Kotlin, Compose, MVVM, offline-first)
backend/              API REST Spring Boot 3 (JPA, OpenAPI/Swagger)
AquaSample_DB/        Scripts SQL para inicialización
docs/diseno/          Logo, flujo UML y colores del proyecto
```

### Stack Técnico

- **Android**: Kotlin, Jetpack Compose + Material 3, MVVM, Room (BD local), WorkManager (sync en background), CameraX + Coil + Telephoto (conteo sobre foto), Retrofit (APIs), Firebase Auth.
- **Backend**: Spring Boot 3.3+, OpenAPI/Swagger, JPA, H2 (default) o MySQL.
- **Testing**: JUnit + MockK + JaCoCo >90% cobertura.
- **APIs Externas**: Open-Meteo Marine (condiciones marinas en terreno, cacheable offline).

---

## Cómo Ejecutar desde Cero

### Paso 1 — Backend Spring Boot

Requisitos: JDK 17+ y Maven.

```bash
cd backend
mvn spring-boot:run
```

**Resultado**: API en `http://localhost:8080`  
**Swagger UI**: <http://localhost:8080/swagger-ui.html>

### Paso 2 — App Android

Requisitos: Android Studio, JDK 17, SDK 35, `google-services.json` en `aldemar/app/`.

```bash
cd aldemar
./gradlew installDebug
```

**Configuración**: la URL del backend es `http://10.0.2.2:8080/api/` en emulador (o IP local en dispositivo real); se modifica en Ajustes de la app.

### Paso 3 — Pruebas y Cobertura JaCoCo

```bash
# Android: tests unitarios + reporte (cubre viewmodel/, repository/, model/, remote/, worker/)
cd aldemar
./gradlew testDebugUnitTest jacocoTestReport
# → app/build/reports/jacoco/jacocoTestReport/html/index.html

# Backend
cd backend
mvn test
# → target/site/jacoco/index.html
```

### Paso 4 — APK Release Firmada

**Una sola vez** (no subir `.jks` a git):

```bash
keytool -genkeypair -v -keystore aquasample-release.jks -alias aquasample \
        -keyalg RSA -keysize 2048 -validity 10000
```

Luego:

```bash
# Copia aldmar/keystore.properties.example → aldemar/keystore.properties
# Completa storeFile, storePassword, keyAlias, keyPassword

cd aldemar
./gradlew assembleRelease
# → app/build/outputs/apk/release/
```

**Nota**: `*.jks`, `*.keystore` y `keystore.properties` están en `.gitignore`. Sin `keystore.properties`, el build genera un APK sin firmar.

---

## Detalles Arquitectónicos

- **MVVM**: Pantallas Compose → ViewModel (StateFlow) → Repository → Room / red.
- **Offline-First**: Room es la fuente de verdad. Cambios locales quedan PENDIENTE_SINCRONIZACION. SyncSamplesWorker envía POST /api/samples y maneja 409 (conflicto) con PUT por code.
- **Sincronización**: fallos marcados como ERROR_SINCRONIZACION se reintentan; rol y claims vienen de Firebase.
- **Marinas**: Open-Meteo Marine API cacheada en DataStore para uso sin red.

---

## Evidencia

### Integración de Microservicios

App Android sincronizando muestras con la API REST Spring Boot (`POST /api/samples`, `PUT` por `code` ante conflicto 409).

**Cliente Android** — `AquaSampleBackendApi.kt` y `SyncSamplesWorker.kt`:

![Integración de microservicios — Android](docs/imagenes/microservicio_android.png)

**Backend Spring Boot** — `SampleController.java`:

![Integración de microservicios — Backend](docs/imagenes/microservicio_backend.png)

### Documentación Swagger

Documentación OpenAPI de la API disponible en `http://localhost:8080/swagger-ui.html`.

![Documentación Swagger](docs/imagenes/documentacion-swagger.png)


### Pruebas unitarias Android — Matías

Ejecución local en Android Studio. Las capturas muestran 10 pruebas aprobadas en `SampleValidationTest` y 4 en `SampleFilterTest`.

![SampleValidationTest: 10 pruebas aprobadas](<docs/imagenes/Captura de pantalla 2026-12-03 162318.png>)

![SampleFilterTest: 4 pruebas aprobadas](<docs/imagenes/Captura de pantalla 2026-12-03 162348.png>)

### Seguimiento en Trello

El tablero registra el estado de las tareas del equipo y el seguimiento de las pruebas funcionales.

![Tablero Trello AquaSample](<docs/imagenes/Captura de pantalla 2026-12-03 161041.png>)
