# Keep defaults; Compose and DataStore ship their own consumer rules.
# kotlinx.serialization: keep generated serializers for config classes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.crimson.launcher.domain.** { *** Companion; *** serializer(...); }
-keep,includedescriptorclasses class com.crimson.launcher.domain.**$$serializer { *; }
# Nothing Glyph SDK (only present when downloaded at build time).
-keep class com.nothing.ketchum.** { *; }
-dontwarn com.nothing.ketchum.**
