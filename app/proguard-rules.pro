# Keep OkHttp / Android org.json safe for release builds
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn ai.onnxruntime.**
-keep class ai.onnxruntime.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
