# Shizuku instantiates the user service by class name via reflection.
-keep class io.github.bortokox.xiaomiutilitytool.shell.ShellService { <init>(...); }

# Shizuku.newProcess is private in API 13 and called by reflection.
-keepclassmembers class rikka.shizuku.Shizuku {
    private static rikka.shizuku.ShizukuRemoteProcess newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }

# apksig encodes/decodes ASN.1 (certificates, v1 signatures) by reflecting over annotated
# fields, so its classes, fields and annotations must survive shrinking.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keep class com.android.apksig.** { *; }
-dontwarn com.android.apksig.**

# Started with app_process through Shizuku to change the system language.
-keep class io.github.bortokox.xiaomiutilitytool.shell.SystemLocaleTool { public static void main(java.lang.String[]); }
-keep class io.github.bortokox.xiaomiutilitytool.shell.NotificationChannelTool { public static void main(java.lang.String[]); }
