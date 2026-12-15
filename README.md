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
