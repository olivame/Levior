# Keep MapLibre native callbacks & Kotlinx Serialization models
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
