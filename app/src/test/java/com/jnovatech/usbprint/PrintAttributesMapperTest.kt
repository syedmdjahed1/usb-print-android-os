package com.jnovatech.usbprint

import com.jnovatech.usbprint.data.PaperSize
import com.jnovatech.usbprint.data.PrintQuality
import org.junit.Assert.assertEquals
import org.junit.Test

/** System-print paper / quality expectations used by PrintAttributesMapper. */
class PrintAttributesMapperLogicTest {

    @Test fun systemPrintExposesA4AndA5() {
        assertEquals(210f, PaperSize.A4.widthMm)
        assertEquals(297f, PaperSize.A4.heightMm)
        assertEquals(148f, PaperSize.A5.widthMm)
        assertEquals(210f, PaperSize.A5.heightMm)
    }

    @Test fun qualityBandsMatchResolutions() {
        fun band(dpi: Int) = when {
            dpi <= 200 -> PrintQuality.DRAFT
            dpi >= 500 -> PrintQuality.HIGH
            else -> PrintQuality.NORMAL
        }
        assertEquals(PrintQuality.DRAFT, band(150))
        assertEquals(PrintQuality.NORMAL, band(300))
        assertEquals(PrintQuality.HIGH, band(600))
    }
}
