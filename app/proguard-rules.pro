# ProGuard / R8 rules for BM Keyboard

# Input method service, activities, receivers and job services are kept through the
# manifest. Keep the data models that are (de)serialised or compared by field.
-keepclassmembers class com.bmcodz.keyboard.emoji.** { *; }
-keepclassmembers class com.bmcodz.keyboard.layout.** { *; }
-keepclassmembers class com.bmcodz.keyboard.clipboard.** { *; }
-keepclassmembers enum com.bmcodz.keyboard.** { *; }

# Coroutines debug metadata is not needed at runtime.
-dontwarn kotlinx.coroutines.debug.**

# Vosk / JNA use reflection and native callbacks.
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn java.awt.**
