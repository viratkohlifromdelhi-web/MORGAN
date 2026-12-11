# Keep full stack trace readability & avoid reflection renames while letting R8 strip
# unused library bloat (e.g., 5,000+ unused icons in material-icons-extended).
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

# Keep all app classes, BuildConfig secrets, Compose screens, BroadcastReceivers, and data models
-keep class com.example.** { *; }

# Keep Firebase Firestore / Realtime Database annotated members
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.database.PropertyName <fields>;
    @com.google.firebase.database.PropertyName <methods>;
}

# Keep Agora Voice SDK native/JNI bindings
-keep class io.agora.** { *; }
-dontwarn io.agora.**

# Keep DataStore Preferences Protobuf, WorkManager, Room, and Chesslib reflective classes
-keep class androidx.datastore.preferences.** { *; }
-keep class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keep class androidx.work.** { *; }
-keep class com.github.bhlangonijr.chesslib.** { *; }

# Common safe dontwarns for OkHttp / Coil / Kotlin / AndroidX reflection checks
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn java.lang.invoke.**
