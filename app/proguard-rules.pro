# kotlinx.serialization: keep generated serializers for @Serializable DTOs and nav keys.
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keepclassmembers class dev.streamforge.** {
    *** Companion;
}
-keepclasseswithmembers class dev.streamforge.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.streamforge.**$$serializer { *; }
# Retrofit interfaces use reflection on method signatures.
-keep,allowobfuscation interface dev.streamforge.core.network.StreamForgeApi
-keep,allowobfuscation interface dev.streamforge.core.network.AuthApi
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Tink references error-prone annotations that are not on the runtime classpath.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
