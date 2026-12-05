package com.jnovatech.usbprint.printservice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.jnovatech.usbprint.core.AppLog
import com.jnovatech.usbprint.core.Tags

/**
 * Helpers for the system Print Service enablement state.
 *
 * Android does not allow apps to flip this toggle themselves — the user must
 * enable USB-Print under Settings → Printing. That produces the system error
 * "Print service not enabled" when a job targets our printers while disabled.
 */
object PrintServiceStatus {

    fun component(context: Context): ComponentName =
        ComponentName(context.packageName, UsbPrintService::class.java.name)

    /**
     * True when USB-Print is listed in the secure setting of enabled print services.
     * Falls back to true if the setting is unreadable so we don't nag falsely.
     */
    fun isEnabled(context: Context): Boolean {
        return try {
            val ours = component(context).flattenToString()
            // Settings.Secure.ENABLED_PRINT_SERVICES — colon-separated ComponentNames.
            val raw = Settings.Secure.getString(
                context.contentResolver,
                "enabled_print_services",
            )
            when {
                raw == null -> {
                    // Null usually means "defaults / none explicitly stored" on some OEMs.
                    // Treat as disabled so we surface the enable CTA (matches the error you hit).
                    false
                }
                raw.isEmpty() -> false
                else -> raw.split(':').any { it.equals(ours, ignoreCase = true) }
            }
        } catch (e: Exception) {
            AppLog.w(Tags.PRINT, "could not query print service state", e)
            false
        }
    }

    /** Opens Android's print-services list so the user can enable USB-Print. */
    fun openPrintSettings(context: Context) {
        val intents = listOf(
            Intent(Settings.ACTION_PRINT_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching { context.startActivity(intent) }.isSuccess
            if (ok) return
        }
    }
}
