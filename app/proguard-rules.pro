# Add project specific ProGuard rules here.

# smbj (research.md R1): reflective packet/event handling and the mbassador event bus (@Handler methods)
-keep class com.hierynomus.** { *; }
-dontwarn com.hierynomus.**
-keep class net.engio.mbassy.** { *; }
-dontwarn net.engio.mbassy.**
# smbj calls Bouncy Castle's lightweight crypto API directly (no reflection), so R8 traces what it needs.
-dontwarn org.bouncycastle.**
# slf4j has no binding in the app; the optional org.slf4j.impl classes are absent.
-dontwarn org.slf4j.**
-dontwarn javax.el.**

# Keep Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *

# Keep Compose runtime
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# Keep ViewModels
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Keep Service classes
-keep class * extends android.app.Service {
    <init>(...);
}

# General Android optimizations
-optimizationpasses 5
-dontusemixedcaseclassnames
-verbose
