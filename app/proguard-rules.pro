# Vosk talks to its native library through JNA, which looks classes up by name.
-keep class com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**

# Desktop-only and optional parts of the Claude SDK's dependencies.
-dontwarn java.lang.management.**
-dontwarn javax.**
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.**
-dontwarn com.google.auto.value.**
