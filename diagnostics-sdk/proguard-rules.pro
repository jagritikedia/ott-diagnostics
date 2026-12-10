# ProGuard/R8 rules applied when building the SDK itself with minification enabled
# (e.g. in a verification build). These do NOT ship to the host app - see consumer-rules.pro.

# Keep line numbers so crash/ANR stack traces stay readable.
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Media3 is compileOnly: the host app may not bundle it (Media3PlayerAdapter is optional).
-dontwarn androidx.media3.**
