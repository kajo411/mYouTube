# Preserve methods exposed to JavaScript through WebView's JavascriptInterface.
# R8 must not rename or remove these methods because YouTube page scripts call them by name.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve the native ad-filter API and JNI entry points from R8.
-keep class io.github.edsuns.adfilter.** { *; }
-keep class io.github.edsuns.adblockclient.** { *; }
