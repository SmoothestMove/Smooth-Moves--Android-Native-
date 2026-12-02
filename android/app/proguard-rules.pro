# Smooth Moves R8 / ProGuard rules (G35, G36)
# Strip debug and verbose Android Log calls from release builds so sensitive data never leaks to logcat.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
