# Add project specific ProGuard rules here.

# Keep jcifs-ng classes
-keep class jcifs.** { *; }
-dontwarn jcifs.**
-keep class eu.agno3.jcifs.** { *; }
-dontwarn eu.agno3.jcifs.**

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
