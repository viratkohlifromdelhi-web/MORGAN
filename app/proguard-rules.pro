# Safe dead-code/icon stripping: never obfuscate or aggressively optimize runtime/reflection code.
-dontobfuscate
-dontoptimize
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault,Exceptions

# Keep all app classes, BuildConfig secrets, Compose screens, Services, Receivers, and models
-keep class com.example.** { *; }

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
    @com.google.firebase.database.PropertyName <fields>;
    @com.google.firebase.database.PropertyName <methods>;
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
-keep class androidx.startup.** { *; }
-keep class kotlinx.coroutines.android.** { *; }
-keep class io.agora.** { *; }

# Safe dontwarns
-dontwarn io.agora.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.grpc.**
-dontwarn com.google.firebase.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn java.lang.invoke.**
-dontwarn sun.misc.**
