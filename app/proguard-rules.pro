-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Preserve Media3 Transformer, UI PlayerView, Effect shaders, OverlayEffect, BitmapOverlay, and SpeedProvider
-keep class androidx.media3.ui.** { *; }
-keep class androidx.media3.effect.** { *; }
-keep class androidx.media3.transformer.** { *; }
-keep class androidx.media3.common.** { *; }
-keep class com.locstudio.autoreup.media.** { *; }

-dontwarn androidx.media3.**
-dontwarn okhttp3.**
-dontwarn okio.**
