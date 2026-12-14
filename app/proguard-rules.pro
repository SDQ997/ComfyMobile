# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.comfyui.mobile.data.models.** { *; }

# Kotlin Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.comfyui.mobile.**$$serializer { *; }
-keepclassmembers class com.comfyui.mobile.** { *** Companion; }
-keepclasseswithmembers class com.comfyui.mobile.** { kotlinx.serialization.KSerializer serializer(...); }

# Coroutines
-dontwarn kotlinx.coroutines.**
