# Strip all Debug/Verbose/Info logging in release builds for security and performance
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int w(...);
    public static int d(...);
}

# Preserve PDFBox and BouncyCastle reflection classes when minified
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.gemalto.jp2.JP2Decoder
-dontwarn com.gemalto.jp2.JP2Encoder
-dontwarn org.bouncycastle.**
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }
-dontwarn com.caverock.androidsvg.**
-keep class com.caverock.androidsvg.** { *; }
