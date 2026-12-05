# RecetaFácil - reglas R8
# Firestore se usa con Map<String, Any> (sin toObject), por lo que no requiere
# reglas de keep para modelos. Room, WorkManager, ML Kit y Firebase traen sus
# propias reglas de consumidor.

# Conserva números de línea para leer stack traces del APK release.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Los Workers se instancian por reflexión desde WorkManager.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
