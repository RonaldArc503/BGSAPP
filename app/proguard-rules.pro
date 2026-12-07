# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Suppress compile-time optional references
-dontwarn com.google.mediapipe.proto.**
-dontwarn javax.lang.model.**

# Google MediaPipe Tasks Vision, Core & JNI
-keep class com.google.mediapipe.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclasseswithmembernames class * {
    native <methods>;
}

# Android CameraX
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**

# Firebase Firestore & Auth data models
-keep class com.ronaldcolocho.guerrerobarbershop.data.model.** { *; }
-keep class com.ronaldcolocho.guerrerobarbershop.domain.model.** { *; }

# ZXing QR Code
-keep class com.google.zxing.** { *; }