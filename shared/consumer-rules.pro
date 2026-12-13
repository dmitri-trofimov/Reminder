# Keep shared serialization models intact
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class me.dmitritrofimov.reminder.shared.**$$serializer { *; }
-keepclassmembers class me.dmitritrofimov.reminder.shared.** {
    *** Companion;
}
