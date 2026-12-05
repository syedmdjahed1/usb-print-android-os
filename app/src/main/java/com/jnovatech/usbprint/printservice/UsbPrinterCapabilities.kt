package com.jnovatech.usbprint.printservice

import android.print.PrintAttributes
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import com.jnovatech.usbprint.data.PrinterDatabase
import com.jnovatech.usbprint.usb.UsbPrinterInfo

/**
 * Builds [PrinterInfo] for the Android print dialog from a discovered USB device.
 * Only A4 and A5 are advertised, matching the system-print product requirement.
 */
object UsbPrinterCapabilities {

    fun buildPrinterInfo(
        printerId: PrinterId,
        printer: UsbPrinterInfo,
        status: Int = PrinterInfo.STATUS_IDLE,
    ): PrinterInfo {
        val caps = PrinterCapabilitiesInfo.Builder(printerId)
            .addMediaSize(PrintAttributes.MediaSize.ISO_A4, /* isDefault */ true)
            .addMediaSize(PrintAttributes.MediaSize.ISO_A5, false)
            .addResolution(
                PrintAttributes.Resolution("normal", "Normal", 200, 200),
                /* isDefault */ true,
            )
            .addResolution(
                PrintAttributes.Resolution("draft", "Draft", 150, 150),
                false,
            )
            .addResolution(
                PrintAttributes.Resolution("high", "High", 300, 300),
                false,
            )
            .setColorModes(
                colorModesFor(printer),
                defaultColorModeFor(printer),
            )
            .setDuplexModes(
                duplexModesFor(printer),
                PrintAttributes.DUPLEX_MODE_NONE,
            )
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        val description = buildString {
            append(PrinterDatabase.driverLabel(printer.driverFamily))
            if (!printer.hasPermission) append(" · USB permission needed")
            else append(" · USB OTG")
        }

        return PrinterInfo.Builder(printerId, printer.name, status)
            .setCapabilities(caps)
            .setDescription(description)
            .build()
    }

    private fun colorModesFor(printer: UsbPrinterInfo): Int {
        return when (printer.brand?.deviceClass) {
            PrinterDatabase.DeviceClass.THERMAL,
            PrinterDatabase.DeviceClass.LABEL,
            PrinterDatabase.DeviceClass.DOTMATRIX ->
                PrintAttributes.COLOR_MODE_MONOCHROME
            else ->
                PrintAttributes.COLOR_MODE_COLOR or PrintAttributes.COLOR_MODE_MONOCHROME
        }
    }

    private fun defaultColorModeFor(printer: UsbPrinterInfo): Int =
        if (colorModesFor(printer) and PrintAttributes.COLOR_MODE_COLOR != 0)
            PrintAttributes.COLOR_MODE_MONOCHROME
        else PrintAttributes.COLOR_MODE_MONOCHROME

    private fun duplexModesFor(printer: UsbPrinterInfo): Int {
        val duplex = printer.brand?.duplexCapable == true
        return if (duplex) {
            PrintAttributes.DUPLEX_MODE_NONE or
                PrintAttributes.DUPLEX_MODE_LONG_EDGE or
                PrintAttributes.DUPLEX_MODE_SHORT_EDGE
        } else {
            PrintAttributes.DUPLEX_MODE_NONE
        }
    }
}
