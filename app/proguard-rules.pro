# Keep line numbers and source file attributes for readable release stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Jetpack DataStore (Preferences + embedded Protobuf Lite)
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn androidx.datastore.**

# Jetpack Glance AppWidget & action callbacks
-keep class androidx.glance.** { *; }
-keep class com.compass.app.widget.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.action.ActionCallback { *; }

# WorkManager workers instantiated via reflection
-keep class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.compass.app.widget.CompassWidgetWorker { *; }

# ViewModel & Compose / Navigation runtime safety
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-dontwarn androidx.compose.**

# CameraX (Camera2 interop, Lifecycle binding, and MetadataHolderService)
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keep class * implements androidx.camera.core.CameraXConfig$Provider {
    public <init>(...);
    public androidx.camera.core.CameraXConfig getCameraXConfig();
}
-keep class androidx.camera.core.impl.MetadataHolderService { *; }
-keep class androidx.camera.camera2.interop.** { *; }
-keep class androidx.camera.view.** { *; }
-dontwarn androidx.camera.**

# AndroidX BiometricPrompt & FragmentActivity authentication callbacks
-keep class androidx.biometric.** { *; }
-keepclassmembers class * extends androidx.biometric.BiometricPrompt$AuthenticationCallback { *; }
-dontwarn androidx.biometric.**

# OpenStreetMap (osmdroid) and Google Maps Compose
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
-dontwarn com.google.maps.android.**

# Strip all debug/info/verbose logging calls from release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}
