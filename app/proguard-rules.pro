# Add project specific ProGuard rules here.

# smbj (research.md R1): reflective packet/event handling, mbassador event bus, Bouncy Castle crypto
-keep class com.hierynomus.** { *; }
-dontwarn com.hierynomus.**
-keep class net.engio.mbassy.** { *; }
-dontwarn net.engio.mbassy.**
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn org.slf4j.**
-dontwarn javax.el.**

# Keep Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *

# Keep data models (Java records)
-keep class com.modernsmbsync.data.model.** { *; }

# Keep CompletableFuture methods
-keep class java.util.concurrent.CompletableFuture { *; }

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
