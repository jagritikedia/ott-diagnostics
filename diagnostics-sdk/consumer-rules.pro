# Consumer ProGuard/R8 rules - merged into the HOST APP's shrinker config.
# Only rules the host app genuinely needs belong here.

# Public SDK API surface (entry point, config, adapter contract, public models).
# Internal packages are intentionally NOT kept so R8 can shrink and obfuscate them.
-keep class com.ott.diagnostics.api.** { *; }

# Preserve generic signatures/annotations used by the public API and Kotlin metadata.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# Room and WorkManager ship their own consumer rules; Firestore documents are written
# from Map<String, Any?> (no reflection-based POJO mapping), so no extra keep rules are needed.
