# Keep Kotlinx Serialization classes and Supabase DTOs
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.smartlpg.monitor.data.model.**$$serializer { *; }
-keepclassmembers class com.smartlpg.monitor.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.smartlpg.monitor.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
