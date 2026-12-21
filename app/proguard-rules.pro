# Keep line numbers for crash triage while hiding original source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Android components referenced by the manifest.
-keep public class bd.dev.pht.mylock.MyLockApp
-keep public class bd.dev.pht.mylock.MainActivity
-keep public class bd.dev.pht.mylock.ui.LockScreenActivity
-keep public class bd.dev.pht.mylock.service.AppLockAccessibilityService {
    public <methods>;
}
-keep public class bd.dev.pht.mylock.receiver.BootCompletedReceiver {
    public <methods>;
}

# Preserve Android Keystore and cryptographic classes used for PIN protection.
-keep class javax.crypto.** { *; }
-keep class java.security.KeyStore** { *; }
-keep class android.security.keystore.** { *; }

# Keep rules for optional AndroidX Security Crypto / Tink integration.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}
-keep class androidx.security.crypto.** { *; }

# Compose runtime and state preservation.
-keepattributes *Annotation*,InnerClasses,Signature,EnclosingMethod
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}

# Strip verbose debug logging from release artifacts.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
