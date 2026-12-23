# Preserve methods exposed to JavaScript through WebView's JavascriptInterface.
# R8 must not rename or remove these methods because YouTube page scripts call them by name.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep Brave adblock-rust JNI entry points and Binder interface names.
-keep class org.mlm.adblock.** { *; }
-keepclasseswithmembers class org.mlm.adblock.AdblockEngine {
    native <methods>;
}
-keep class com.kajo.myoutube.extensions.adblock.** { *; }
