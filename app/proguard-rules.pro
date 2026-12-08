# Keep Kotlinx Serialization models & generated serializers across all Capsa modules
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.capsa.**$$serializer { *; }
-keepclassmembers class app.capsa.** {
    *** Companion;
}
-keepclasseswithmembers class app.capsa.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Android WebView @JavascriptInterface methods (EPUB pagination & selection bridge)
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class app.capsa.feature.reader.book.components.CapsaWebViewBridge { *; }

# Keep Room database & generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
