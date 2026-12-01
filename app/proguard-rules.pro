# Conservative release rules for ON Tunnel.
# Avoid aggressive repackaging/overloading because the app uses JNI,
# reflection, Android services and protocol libraries.

# Keep application classes and members stable for runtime/reflection safety.
-keep class com.ontunnel.app.** { *; }

# Start.io SDK (required by the official integration guide when using R8/ProGuard).
-keep class com.startapp.** { *; }
-keep class com.truenet.** { *; }
-keepattributes Exceptions,InnerClasses,Signature,Deprecated,SourceFile,LineNumberTable,*Annotation*,EnclosingMethod
-dontwarn android.webkit.JavascriptInterface
-dontwarn com.startapp.**
-dontwarn org.jetbrains.annotations.**

# Native / JNI bridge.
-keep class libv2ray.** { *; }
-keep class go.** { *; }
-dontwarn libv2ray.**
-dontwarn go.**
-keep class com.ontunnel.app.NativeIntegrity { *; }

# OpenVPN Android remote API.
-keep class de.blinkt.openvpn.api.** { *; }
-dontwarn de.blinkt.openvpn.api.**

# SSH client and optional security/provider classes.
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.**
-dontwarn org.bouncycastle.**
-dontwarn com.sun.jna.**
-dontwarn javax.security.auth.kerberos.**

# Android framework entry points.
-keep public class com.ontunnel.app.MainActivity
-keep public class com.ontunnel.app.ONTunnelVpnService
-keepclassmembers class * extends android.app.Service { public <init>(...); }
-keepclassmembers class * extends android.content.BroadcastReceiver { public <init>(...); }

# Parcelable and enum members used by libraries/reflection.
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve runtime metadata used by Kotlin/Java reflection.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# WebView callbacks.
-keep class * extends android.webkit.WebViewClient { *; }
-keep class * extends android.webkit.WebChromeClient { *; }
