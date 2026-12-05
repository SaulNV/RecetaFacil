# RecetaFácil

App Android que convierte una foto de una receta médica en un plan de recordatorios.
Proyecto final de **Programación de Dispositivos Móviles**, IPN UPIICSA, secuencia 5CM50.

Equipo: Diego Sánchez Romero, Samanta Rios Solorio, Saúl Núñez Velasco. Profesor: Ángel Aguilar García.

## Stack

| Capa | Tecnología |
|---|---|
| UI | Jetpack Compose + Material 3, Navigation Compose |
| Arquitectura | MVVM + Repository, inyección manual (`di/AppContainer.kt`) |
| Local (SSOT) | Room (recetas, medicamentos, tomas) + DataStore (preferencias) |
| Nube | Firebase Auth, Cloud Firestore, Cloud Storage |
| Sincronización | WorkManager (Queue & Sync, restricción de red, reintentos exponenciales) |
| Hardware | CameraX + ML Kit Text Recognition (OCR en el dispositivo) |
| Avisos | AlarmManager + notificaciones con acciones (Tomado / Posponer / Omitir) |

`minSdk 26` · `targetSdk 35` · Kotlin 2.1 · AGP 8.7

## Estructura

```
app/src/main/java/mx/ipn/upiicsa/recetafacil/
├── domain/          Kotlin puro: parser de recetas, cálculo de horarios, validación (con pruebas JUnit)
├── data/
│   ├── local/       Room: entidades, DAOs, base de datos
│   ├── prefs/       DataStore
│   ├── remote/      FirebaseDataSource (Auth, Firestore, Storage)
│   ├── repository/  Repositorios (la UI solo habla con estos)
│   └── sync/        SyncWorker, SyncScheduler, ConnectivityObserver
├── notifications/   Alarmas, receptores, notificaciones, workers de toma no confirmada y cuidador
├── ocr/             ML Kit
├── ui/              Pantallas Compose + ViewModels, tema, navegación
└── di/              AppContainer
firebase/            Reglas de seguridad de Firestore y Storage
```

## Puesta en marcha (una sola vez)

1. **Firebase**: en <https://console.firebase.google.com> crea un proyecto, agrega una app Android con el paquete
   `mx.ipn.upiicsa.recetafacil` y descarga `google-services.json` a la carpeta `app/`.
   *(Está en `.gitignore`; cada integrante lo descarga de la consola.)*
2. En la consola activa **Authentication → Correo/contraseña**, **Firestore Database** y **Storage**.
3. Copia el contenido de `firebase/firestore.rules` y `firebase/storage.rules` en la pestaña **Reglas** de cada servicio y publícalas.
4. Abre la carpeta del proyecto en Android Studio y deja que sincronice Gradle.
5. Corre las pruebas: clic derecho en `app/src/test` → *Run tests* (o `./gradlew test`).

## Firma y APK de producción

1. *Build → Generate Signed App Bundle / APK → APK → Create new…* Guarda el `.jks` **fuera del repositorio**.
2. Crea `keystore.properties` en la raíz del proyecto (también ignorado por Git):

   ```properties
   storeFile=C:/ruta/segura/recetafacil-upload.jks
   storePassword=********
   keyAlias=upload
   keyPassword=********
   ```

3. `./gradlew assembleRelease` genera `app/build/outputs/apk/release/app-release.apk` firmado.
4. Desinstala cualquier versión debug del teléfono antes de instalar el release (condición 3 de la rúbrica).

## Modo demostración

En **Ajustes → Modo demostración** los tiempos se acortan: "Posponer" vuelve a avisar en 1 minuto y una toma sin
confirmar se marca como no tomada (y avisa al cuidador) a los 2 minutos, en lugar de 10 y 30.
