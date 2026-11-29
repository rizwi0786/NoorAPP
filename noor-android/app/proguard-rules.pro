# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class app.noor.**$$serializer { *; }
-keepclassmembers class app.noor.** { *** Companion; }
-keepclasseswithmembers class app.noor.** { kotlinx.serialization.KSerializer serializer(...); }
