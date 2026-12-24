# Jump Browser - R8 rules

# JS bridge: methods annotated with @JavascriptInterface are called from web pages.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

-dontwarn com.google.zxing.**
-dontwarn javax.xml.**
-dontwarn org.w3c.dom.**
-dontwarn org.xmlpull.v1.**

# Manifest entry points need their class names and no-arg constructors. AGP's generated
# aapt rules cover these too; keeping them here documents the boundary without pinning
# every activity field/method so R8 can strip unreachable code.
-keep class dev.alge.jump.JumpApp { <init>(); }
-keep class dev.alge.jump.MainActivity { <init>(); }
-keep class dev.alge.jump.SettingsActivity { <init>(); }
-keep class dev.alge.jump.CustomizeActivity { <init>(); }
-keep class dev.alge.jump.AddonsActivity { <init>(); }
-keep class dev.alge.jump.QrScanActivity { <init>(); }

# Add-on AIDL interfaces cross the app/add-on process boundary.
-keep class dev.alge.jump.addon.** { *; }
