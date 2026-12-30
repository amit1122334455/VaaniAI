# Keep OkHttp / Android org.json safe for release builds
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn ai.onnxruntime.**
-keep class ai.onnxruntime.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.mlkit.** { *; }
-dontwarn org.tensorflow.lite.**
-keep class org.tensorflow.lite.** { *; }
-keepclassmembers class * {
    @com.google.android.gms.common.annotation.KeepForSdk <fields>;
    @com.google.android.gms.common.annotation.KeepForSdk <methods>;
    @com.google.android.gms.common.annotation.KeepForSdk <constructors>;
}
-keepclasseswithmembernames class * {
    native <methods>;
}
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
