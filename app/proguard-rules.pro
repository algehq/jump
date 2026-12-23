# Jump Browser - R8 rules

# JS bridge: methods annotated with @JavascriptInterface are called from web pages.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keepattributes *Annotation*

# ZXing decodes formats via reflection-free factories, but its enum lookups and
# optional dependencies are easier to keep intact than to debug in release.
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
-dontwarn javax.xml.**
-dontwarn org.w3c.dom.**
-dontwarn org.xmlpull.v1.**

# AndroidX WebKit / Fragments rely on these interfaces through reflection.
-keep class androidx.webkit.** { *; }
-keep class * extends androidx.fragment.app.Fragment { *; }

# Keep the app's Application/Activity/Provider entry points referenced from the manifest.
-keep class dev.alge.jump.JumpApp { *; }
-keep class dev.alge.jump.MainActivity { *; }
-keep class dev.alge.jump.SettingsActivity { *; }
-keep class dev.alge.jump.CustomizeActivity { *; }
-keep class dev.alge.jump.AddonsActivity { *; }
-keep class dev.alge.jump.QrScanActivity { *; }

# Add-on AIDL interfaces and browser-control service entry point.
-keep class dev.alge.jump.addon.** { *; }
-keep class dev.alge.jump.BrowserControlService { *; }
