# MediaPipe uses reflection and JNI.
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**
-dontwarn com.google.auto.value.**

# Room creates generated database classes (e.g. WorkManager's WorkDatabase_Impl) by reflection.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
