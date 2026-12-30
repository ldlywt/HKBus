# Retrofit + Kotlinx Serialization: keep DTO serializers and service
# interfaces (Retrofit/OkHttp/MapLibre also ship consumer rules).
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.ldlywt.hkbuseta.**$$serializer { *; }
-keepclassmembers class com.ldlywt.hkbuseta.** {
    *** Companion;
}
-keepclasseswithmembers class com.ldlywt.hkbuseta.** {
    kotlinx.serialization.KSerializer serializer(...);
}
