# AuraOS Proguard rules (keep AndroidBridge JS interface & annotations)
-keepattributes *Annotation*
-keep class com.auraos.customizer.MainActivity$AndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.auraos.customizer.MainActivity$AndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
