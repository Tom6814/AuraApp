# React Native and Hermes keep their own rules in the AARs; these cover app code.
-keep class app.aura.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
# kotlinx.serialization generated serializers are referenced reflectively.
-keepclassmembers class **$serializer { *; }
-keepnames class app.aura.core.domain.** { *; }

# Room-generated database implementations are constructed reflectively (WorkManager).
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class **_Impl { <init>(); }
