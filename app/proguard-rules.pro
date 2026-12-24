# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.linuxacme.voiletpan.data.model.**$$serializer { *; }
-keepclassmembers class com.linuxacme.voiletpan.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.linuxacme.voiletpan.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Tink / AndroidX Security Crypto annotations
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
