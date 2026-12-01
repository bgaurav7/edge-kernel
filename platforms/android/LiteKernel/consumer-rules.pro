# LiteKernel consumer ProGuard rules
# Applied automatically to any app that depends on :LiteKernel.

# ── Gluecodium-generated bindings ────────────────────────────────────────────
# Gluecodium creates JNI bridge classes. Their names must survive shrinking so
# the native layer can locate them via FindClass / GetMethodID.
-keep class io.github.bgaurav7.** { *; }
-keepclassmembers class io.github.bgaurav7.** {
    native <methods>;
    public *;
}

# ── JNI / native methods ──────────────────────────────────────────────────────
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# ── LiteKernel public API ───────────────────────────────────────────────────
-keep public class io.github.bgaurav7.litekernel.** { public *; }
-keep public interface io.github.bgaurav7.litekernel.** { *; }
-keep public enum io.github.bgaurav7.litekernel.** { *; }

# ── Kotlin coroutines / Flow ──────────────────────────────────────────────────
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }
-dontwarn kotlinx.coroutines.**

# ── Kotlin metadata (needed for reflection-based APIs) ───────────────────────
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# ── Suppress warnings from bundled native libraries ──────────────────────────
-dontwarn io.github.bgaurav7.litekernelcore.**
