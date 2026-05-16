# CortexKernel consumer ProGuard rules
# Applied automatically to any app that depends on :CortexKernel.

# ── Gluecodium-generated bindings ────────────────────────────────────────────
# Gluecodium creates JNI bridge classes. Their names must survive shrinking so
# the native layer can locate them via FindClass / GetMethodID.
-keep class com.cortexswarm.** { *; }
-keepclassmembers class com.cortexswarm.** {
    native <methods>;
    public *;
}

# ── JNI / native methods ──────────────────────────────────────────────────────
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# ── CortexKernel public API ───────────────────────────────────────────────────
-keep public class com.cortexswarm.cortexkernel.** { public *; }
-keep public interface com.cortexswarm.cortexkernel.** { *; }
-keep public enum com.cortexswarm.cortexkernel.** { *; }

# ── Kotlin coroutines / Flow ──────────────────────────────────────────────────
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }
-dontwarn kotlinx.coroutines.**

# ── Kotlin metadata (needed for reflection-based APIs) ───────────────────────
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# ── Suppress warnings from bundled native libraries ──────────────────────────
-dontwarn com.cortexswarm.cortexkernelcore.**
