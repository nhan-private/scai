# SCAI release rules.
# org.json, Android framework classes and Kotlin coroutines are handled by
# default rules. Keep enum names used for persisted settings.
-keepclassmembers enum app.scai.** { *; }
-dontwarn org.slf4j.**

# R8 merges classes that look alike and then checks the type of their fields when it reads them. Some fields of Media3 have a type that only a
# newer Android knows (LogSessionId, Spatializer, LoudnessCodecController); they are empty there, but Android 10 and 11 cannot even look up the
# type: NoClassDefFoundError, and no framed video could be saved. tools/release/newer-classes.py looks for such places in the finished file.
-keep,allowshrinking,allowobfuscation class androidx.media3.** { *; }

# Keep line numbers so crash reports (CrashReportScreen) can be mapped back with mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
