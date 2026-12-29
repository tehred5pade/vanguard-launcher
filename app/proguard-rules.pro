# Keep Kotlinx Serialization generated serializers & models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.vanguard.launcher.data.model.**$$serializer { *; }
-keepclassmembers class com.vanguard.launcher.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.vanguard.launcher.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Android service/receiver entry points referenced in AndroidManifest
-keep public class com.vanguard.launcher.service.** extends android.app.Service
-keep public class com.vanguard.launcher.service.** extends android.content.BroadcastReceiver
-keep public class com.vanguard.launcher.domain.updater.UpdateCheckWorker
