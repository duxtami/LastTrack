# Room, Hilt and Compose ship their own consumer rules.
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
-keepattributes SourceFile,LineNumberTable
-keep class LasTrack.duxtami.app.ui.logs.** { *; }
-keepclassmembers class androidx.core.app.NotificationCompat$Builder {
    public ** setShortCriticalText(java.lang.String);
}
