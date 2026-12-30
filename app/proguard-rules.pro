# Safe dead-code/icon stripping: never obfuscate or aggressively optimize runtime/reflection code.
-dontobfuscate
-dontoptimize
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault,Exceptions

# Keep all app classes, BuildConfig secrets, Compose screens, Services, Receivers, Workers, and models
-keep class com.example.** { *; }

# Explicitly preserve @Keep classes/members and AndroidManifest entry points (including future refactors)
-keep @androidx.annotation.Keep class * { *; }
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}
-keep public class com.example.App
-keep public class com.example.MainActivity
-keep public class com.example.CrashActivity
-keep public class com.example.data.MorganSyncWatchdogJobService
-keep public class com.example.data.NotificationActionReceiver
-keep public class com.example.data.MorganBootReceiver
-keep public class com.example.data.MorganFirebaseMessagingService
-keep public class com.example.data.CallForegroundService
-keep public class com.example.data.BackgroundDeliveryWorker
-keep public class com.example.video.ScreenRecordingForegroundService
-keep public class com.example.audio.RecordingForegroundService
-keep public class com.example.audio.RecordingUploadWorker

# Keep Smart Notification models, engine, tracker, and shade renderer
-keep class com.example.notifications.** { *; }
-keep class com.example.notifications.NotificationSchedule { *; }
-keep class com.example.notifications.UserNotificationProfile { *; }
-keep class com.example.notifications.SmartBroadcastRequest { *; }
-keep class com.example.notifications.AiPreviewVariation { *; }
-keep class com.example.notifications.CronNotificationLog { *; }
-keep class com.example.notifications.SmartAutopilotConfig { *; }
-keep class com.example.notifications.SmartHighlightCache { *; }
-keep class com.example.notifications.RichNotificationRenderer { *; }

# Keep Active Devices / Remote Session models and enums
-keep class com.example.session.** { *; }
-keep class com.example.session.DeviceSession { *; }
-keep enum com.example.session.DeviceType { *; }
-keep enum com.example.session.DeviceSessionStatus { *; }

# Keep DataStore Preferences & Protobuf reflection members (official Android Protobuf Lite rules)
-keep class androidx.datastore.preferences.PreferencesProto** { *; }
-keep class androidx.datastore.preferences.core.** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { *; }

# Keep Firebase Firestore / Realtime Database annotated model members (Firebase AARs supply their own SDK rules)
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
    @com.google.firebase.database.PropertyName <fields>;
    @com.google.firebase.database.PropertyName <methods>;
    @com.google.firebase.database.Exclude <fields>;
    @com.google.firebase.database.Exclude <methods>;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Firebase Messaging, Installations, CloudMessaging, and ComponentRegistrars (prevents R8 from stripping FCM registration IPC)
-keep class com.google.firebase.messaging.** { *; }
-keep class com.google.firebase.installations.** { *; }
-keep class com.google.firebase.iid.** { *; }
-keep class com.google.android.gms.cloudmessaging.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }

# Keep WorkManager, Startup initializers, Coroutines SPI, Agora JNI, and Chesslib
-keep class androidx.work.WorkManagerInitializer { *; }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class androidx.startup.** { *; }
-keep class kotlinx.coroutines.android.** { *; }
-keep class io.agora.** { *; }
-keep class com.github.bhlangonijr.chesslib.** { *; }

# Keep CameraX, Media3/ExoPlayer, and Coil decoder factories used via runtime dispatch
-keep class * implements androidx.camera.core.CameraXConfig$Provider { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class coil.decode.ImageDecoderDecoder$Factory { *; }
-keep class coil.decode.GifDecoder$Factory { *; }
-keep class coil.decode.VideoFrameDecoder$Factory { *; }

# Safe dontwarns
-dontwarn io.agora.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.grpc.**
-dontwarn com.google.firebase.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.StringConcatFactory
-dontwarn java.lang.invoke.**
-dontwarn sun.misc.**
