# Local Vault Release ProGuard / R8 Rules

# Keep Room entities, projections, converters, DAOs, and generated implementations
-keep class com.localvault.app.data.local.db.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * {
    @androidx.room.TypeConverter *;
}
-keep class * implements androidx.room.migration.Migration { *; }
-dontwarn androidx.room.paging.**

# Keep AndroidX Media3 (ExoPlayer + UI)
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Keep AndroidX Security Crypto (EncryptedSharedPreferences + MasterKey) & Google Tink
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.joda.time.**

# Keep AndroidX Biometric
-keep class androidx.biometric.** { *; }

# Preserve source file & line numbers for debugging
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
