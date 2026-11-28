# R8 rules for Homa.
#
# The app itself is ordinary Kotlin/Compose/Room code and needs no keeps; these
# rules only protect the UniFFI-generated JNA bridge, which resolves classes by
# name at runtime and would silently fail to find the Rust symbols if renamed.

# JNA looks up its own classes reflectively and loads structures by name.
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-keepclassmembers class * implements com.sun.jna.** { *; }

# UniFFI bindings (android/app/src/main/java/uniffi/homa_core). The generated
# code declares JNA Structures, Callbacks and an interface loaded by name, so
# every member must survive shrinking and renaming.
-keep class uniffi.** { *; }
-keep interface uniffi.** { *; }

# JNA references optional desktop-only classes that do not exist on Android.
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn sun.misc.**
-dontwarn com.sun.jna.platform.**

# Keep annotations used by Room and Kotlin reflection at runtime.
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations
