# Keep shared serialization models & IPC DTOs intact under R8
-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class me.dmitritrofimov.reminder.shared.**$$serializer { *; }
-keepclassmembers class me.dmitritrofimov.reminder.shared.** {
    *** Companion;
}
-keepclassmembers enum me.dmitritrofimov.reminder.shared.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
