# Keep shared serialization models & IPC DTOs intact under R8
-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class dev.vibecoder.reminders.shared.**$$serializer { *; }
-keepclassmembers class dev.vibecoder.reminders.shared.** {
    *** Companion;
}
-keepclassmembers enum dev.vibecoder.reminders.shared.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
