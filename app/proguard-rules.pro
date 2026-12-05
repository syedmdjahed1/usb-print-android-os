# Keep Compose runtime
-keep class androidx.compose.** { *; }

# Kotlin metadata
-dontwarn kotlin.**

# Parcelable
-keepclassmembers class com.jnovatech.usbprint.** implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Android Print Service entry points
-keep class com.jnovatech.usbprint.printservice.UsbPrintService { *; }
-keep class com.jnovatech.usbprint.printservice.UsbPrinterDiscoverySession { *; }
-keep class com.jnovatech.usbprint.printservice.PrintServiceSettingsActivity { *; }
-keep class com.jnovatech.usbprint.printservice.UsbPermissionActivity { *; }
