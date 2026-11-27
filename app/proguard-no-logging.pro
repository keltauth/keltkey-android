# release-without-logging M2, T4: every android.util.Log call is removed from a release build without logging.
-assumenosideeffects class android.util.Log {
    public static int v(...) return 0;
    public static int d(...) return 0;
    public static int i(...) return 0;
    public static int w(...) return 0;
    public static int e(...) return 0;
    public static int wtf(...) return 0;
    public static int println(...) return 0;
    public static boolean isLoggable(java.lang.String, int) return false;
}
