# Keep WorkManager worker instantiated via reflection
-keep class ru.subtrack.app.notifications.SubscriptionReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep kotlinx.serialization Navigation Compose routes and companion serializers
-keepattributes *Annotation*, InnerClasses, EnclosingMethod
-keep @kotlinx.serialization.Serializable class ru.subtrack.app.ui.navigation.** { *; }
-keepclassmembers class ru.subtrack.app.ui.navigation.**$Companion {
    public kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class ru.subtrack.app.ui.navigation.**$*serializer {
    *;
}
