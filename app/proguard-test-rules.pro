# R8 rules for the instrumentation APK of the minifiedDebug build type (-PtestMinified).
# MockK and ByteBuddy reference JVM-only optional classes that do not exist on Android.
-dontwarn com.sun.jna.**
-dontwarn edu.umd.cs.findbugs.annotations.**
-dontwarn java.lang.instrument.**
-dontwarn javax.lang.model.**
-dontwarn org.junit.jupiter.**
