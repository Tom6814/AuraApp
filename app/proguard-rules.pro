# React Native and Hermes keep their own rules in the AARs; these cover app code.
-keep class app.aura.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
# kotlinx.serialization generated serializers are referenced reflectively.
-keepclassmembers class **$serializer { *; }
-keepnames class app.aura.core.domain.** { *; }
