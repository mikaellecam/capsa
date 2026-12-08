# Keep Kotlinx Serialization models for portable backup & local metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.capsa.core.model.**$$serializer { *; }
-keepclassmembers class app.capsa.core.model.** {
    *** Companion;
}
