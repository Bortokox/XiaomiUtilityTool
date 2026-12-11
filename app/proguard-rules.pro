# Shizuku instantiates the user service by class name via reflection.
-keep class io.github.bortokox.xiaomiutilitytool.shell.ShellService { <init>(...); }

# Shizuku.newProcess is private in API 13 and called by reflection.
-keepclassmembers class rikka.shizuku.Shizuku {
    private static rikka.shizuku.ShizukuRemoteProcess newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }
