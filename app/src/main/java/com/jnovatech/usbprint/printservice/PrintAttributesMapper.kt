package com.jnovatech.usbprint.printservice

import android.print.PrintAttributes
import android.print.PrintJobInfo
import com.jnovatech.usbprint.data.ColorMode
import com.jnovatech.usbprint.data.DuplexMode
import com.jnovatech.usbprint.data.OrientationMode
import com.jnovatech.usbprint.data.PaperSize
import com.jnovatech.usbprint.data.PrintQuality
import com.jnovatech.usbprint.data.PrintSettings
import com.jnovatech.usbprint.data.ScalingMode

/**
 * Maps Android Print Framework attributes onto the existing engine settings.
 * System print dialog exposes A4 and A5 only (see [UsbPrinterCapabilities]).
 */
object PrintAttributesMapper {

    fun toSettings(info: PrintJobInfo): PrintSettings {
        val attrs = info.attributes
        val media = attrs?.mediaSize
        val paper = when {
            media != null && mediaEquals(media, PrintAttributes.MediaSize.ISO_A5) -> PaperSize.A5
            else -> PaperSize.A4
        }
        val orientation = when {
            media?.isPortrait == false -> OrientationMode.LANDSCAPE
            media?.isPortrait == true -> OrientationMode.PORTRAIT
            else -> OrientationMode.AUTO
        }
        // Prefer mono for system jobs — color PCL over OTG is slow and fragile.
        val colorMode = when (attrs?.colorMode) {
            PrintAttributes.COLOR_MODE_COLOR -> ColorMode.COLOR
            else -> ColorMode.MONO
        }
        val duplex = when (attrs?.duplexMode) {
            PrintAttributes.DUPLEX_MODE_LONG_EDGE -> DuplexMode.LONG
            PrintAttributes.DUPLEX_MODE_SHORT_EDGE -> DuplexMode.SHORT
            else -> DuplexMode.OFF
        }
        // Bias toward DRAFT/NORMAL for reliable USB OTG page times.
        val quality = resolutionToQuality(attrs?.resolution) ?: PrintQuality.NORMAL

        return PrintSettings(
            paper = paper,
            pageRange = "",
            copies = info.copies.coerceIn(1, 99),
            orientation = orientation,
            colorMode = colorMode,
            quality = quality,
            scaling = ScalingMode.FIT,
            duplex = duplex,
            collate = true,
            reverseOrder = false,
            mirror = false,
        )
    }

    private fun resolutionToQuality(res: PrintAttributes.Resolution?): PrintQuality? {
        if (res == null) return null
        val dpi = maxOf(res.horizontalDpi, res.verticalDpi)
        return when {
            dpi <= 180 -> PrintQuality.DRAFT
            dpi >= 400 -> PrintQuality.HIGH
            else -> PrintQuality.NORMAL
        }
    }

    private fun mediaEquals(a: PrintAttributes.MediaSize, b: PrintAttributes.MediaSize): Boolean =
        a.id == b.id ||
            (a.widthMils == b.widthMils && a.heightMils == b.heightMils)
}
