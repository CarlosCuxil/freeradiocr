# Modelos que se guardan/leen como JSON (kotlinx.serialization)
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.calin.antenamundo.**$$serializer { *; }
-keepclassmembers class com.calin.antenamundo.** {
    *** Companion;
}
-keepclasseswithmembers class com.calin.antenamundo.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn org.slf4j.**
