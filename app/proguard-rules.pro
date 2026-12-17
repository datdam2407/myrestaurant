# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keep,includedescriptorclasses class com.skytower.tycoon.**$$serializer { *; }
-keepclassmembers class com.skytower.tycoon.** {
    *** Companion;
}
-keepclasseswithmembers class com.skytower.tycoon.** {
    kotlinx.serialization.KSerializer serializer(...);
}
