# Keep BuildConfig fields used for versioning and update checks
-keep class com.teletube.app.BuildConfig { *; }

# youtubedl-android, FFmpeg, Aria2c native wrappers and runtime reflection
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class com.yausername.aria2c.** { *; }
-keepclassmembers class com.yausername.** { *; }

# Media3 ExoPlayer & MediaSession
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# TDLib (JNI native bindings require org.drinkless.tdlib names preserved)
-keep class org.drinkless.tdlib.** { *; }
-keepclassmembers class org.drinkless.tdlib.** { *; }
-dontwarn org.drinkless.tdlib.**

# AndroidX Security Crypto / Tink
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

# Jackson & Apache Commons dependencies used internally by youtubedl-android
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.compress.**
-dontwarn java.lang.management.**

# Kotlin coroutines & Coil image loader
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn coil.**

# AndroidX FileProvider and TeleTube application & services
-keep class androidx.core.content.FileProvider { *; }
-keep class com.teletube.app.TeleTubeApp { *; }
-keep class com.teletube.app.engine.DownloadForegroundService { *; }
-keep class com.teletube.app.player.TeleTubePlaybackService { *; }

# Preserve readable stack traces for production troubleshooting
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
