# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.gitstore.app.domain.model.**$$serializer { *; }
-keepclassmembers class com.gitstore.app.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.gitstore.app.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.gitstore.app.data.remote.**$$serializer { *; }
-keepclassmembers class com.gitstore.app.data.remote.** {
    *** Companion;
}
-keepclasseswithmembers class com.gitstore.app.data.remote.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature, Exceptions
