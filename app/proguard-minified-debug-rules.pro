# Extra rules for the minifiedDebug app APK only (never release). The instrumentation APK shares
# these libraries with the app, so they must not be renamed or removed there. smbj and Bouncy Castle
# are still shrunk exactly as in release, which is what the minified smoke test verifies.
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
# Device tests call app code and the DataStore/Room APIs directly (factories, close(), CopyService.current).
-keep class com.modernsmbsync.** { *; }
-keep class androidx.datastore.** { *; }
-keep class androidx.room.** { *; }
