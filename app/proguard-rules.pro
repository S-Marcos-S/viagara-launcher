# Viagara Launcher R8 rules.
#
# Compose, AndroidX and kotlinx ship their own consumer rules, so this file only
# covers the two places where the framework reaches into our code by name.

# AppWidgetHost.createView() instantiates the host view reflectively, and the
# system inflates our container around it.
-keep class dev.viagaralauncher.widget.ViagaraAppWidgetHost { *; }
-keep class dev.viagaralauncher.widget.LongPressFrameLayout {
    public <init>(android.content.Context);
}

# Services named in AndroidManifest.xml are instantiated by name by the system.
-keep class dev.viagaralauncher.service.ViagaraAccessibilityService { *; }
-keep class dev.viagaralauncher.media.NowPlayingListenerService { *; }
-keep class dev.viagaralauncher.ViagaraApp { *; }

# Shizuku UserService and AIDL binder interfaces instantiated by the Shizuku daemon.
-keep class dev.viagaralauncher.root.ShizukuShellUserService { *; }
-keep class dev.viagaralauncher.root.IShizukuShellService { *; }
-keep class dev.viagaralauncher.root.IShizukuShellService$** { *; }
-keep class rikka.shizuku.** { *; }

# Privileged audio visualizer daemon launched via app_process64 directly from the installed APK.
-keep class dev.viagaralauncher.visualizer.AudioVisualizerDaemon {
    public static void main(java.lang.String[]);
    *;
}

# SystemUi falls back to reflection into StatusBarManager on pre-Android-12
# builds; keep the call site legible in crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
