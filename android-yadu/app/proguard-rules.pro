-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.ankityadav.yadu.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class com.spotify.android.** { *; }
-keep class com.spotify.sdk.android.auth.** { *; }
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn androidx.room.**
-dontwarn org.vosk.**
-dontwarn com.sun.jna.**
-dontwarn ai.onnxruntime.**
-dontwarn com.spotify.android.**
-dontwarn com.spotify.sdk.android.auth.**
-dontwarn java.beans.**
-dontwarn java.lang.ClassValue
-dontwarn java.awt.**
-dontwarn java.nio.file.**
-dontwarn org.slf4j.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

