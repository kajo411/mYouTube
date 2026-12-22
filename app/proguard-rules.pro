# Preserve methods exposed to JavaScript through WebView's JavascriptInterface.
# R8 must not rename or remove these methods because YouTube page scripts call them by name.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
