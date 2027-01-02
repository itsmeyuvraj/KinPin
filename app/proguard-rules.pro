# KinPin ProGuard / R8 Rules
-keep class com.yuvraj.messaging.kinpin.domain.model.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Credential Manager & Google Sign-In
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# ZXing QR generator & scanner
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
-dontwarn java.awt.**

# WebRTC (JNI callbacks & native wrappers)
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
