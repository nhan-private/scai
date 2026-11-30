# SCAI release rules.
# org.json, Android framework classes and Kotlin coroutines are handled by
# default rules. Keep enum names used for persisted settings.
-keepclassmembers enum app.scai.** { *; }
-dontwarn org.slf4j.**
