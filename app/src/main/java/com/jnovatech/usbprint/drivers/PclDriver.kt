package com.jnovatech.usbprint.drivers

import android.graphics.Bitmap
import com.jnovatech.usbprint.data.ColorMode
import com.jnovatech.usbprint.data.DuplexMode
import com.jnovatech.usbprint.data.PrintSettings
import com.jnovatech.usbprint.data.PrinterDatabase.DriverFamily
import com.jnovatech.usbprint.usb.UsbPrinterConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * HP PCL raster driver — the workhorse for lasers and PCL-speaking inkjets.
 *
 * Uses a buffered USB writer so thousands of raster rows become a handful of
 * bulk transfers (critical for reliability on HP LaserJet Pro 4003 etc.).
 * Jobs are wrapped in PJL ENTER LANGUAGE=PCL for modern HP USB lasers.
 */
open class PclDriver : PrinterDriver {

    override val family: DriverFamily = DriverFamily.PCL
    override val supportsColor: Boolean = true

    override fun renderDpi(settings: PrintSettings): Int {
        // Cap hard: 600 dpi mono A4 is ~9 MB uncompressed and often times out
        // over OTG. Prefer 200–300 for reliable single-page jobs.
        val requested = when (settings.quality) {
            com.jnovatech.usbprint.data.PrintQuality.DRAFT -> 150
            com.jnovatech.usbprint.data.PrintQuality.NORMAL -> 200
            com.jnovatech.usbprint.data.PrintQuality.HIGH -> 300
        }
        val color = settings.colorMode == ColorMode.COLOR
        val cap = if (color) minOf(requested, 200) else requested
        return capOf(cap, settings)
    }

    private fun capOf(dpi: Int, settings: PrintSettings): Int {
        val maxPixels = 18_000_000L // tighter than before for OTG phones
        val wPx = (settings.paper.widthMm / 25.4f * dpi).toLong()
        val hPx = (settings.paper.heightMm / 25.4f * dpi).toLong()
        return if (wPx * hPx > maxPixels) {
            val scale = kotlin.math.sqrt(maxPixels.toDouble() / (wPx * hPx))
            (dpi * scale).toInt().coerceAtLeast(150)
        } else dpi
    }

    override suspend fun print(
        connection: UsbPrinterConnection,
        pageCount: Int,
        settings: PrintSettings,
        renderPage: suspend (index: Int) -> Bitmap,
        onPageStarted: (index: Int, total: Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val buffered = connection.newBufferedWriter(65_536)

        fun write(data: ByteArray) {
            buffered.write(data)
        }

        fun flushOrThrow() {
            try {
                buffered.flush()
            } catch (e: PrintTransferException) {
                throw e
            } catch (e: Exception) {
                throw PrintTransferException(e.message ?: "USB flush failed")
            }
        }

        // PJL + UEL helps many HP USB lasers select PCL language cleanly.
        write(Cmd.pjlEnterPcl())
        write(Cmd.pclReset())
        write(Cmd.pclDuplex(when (settings.duplex) {
            DuplexMode.LONG -> 1
            DuplexMode.SHORT -> 2
            DuplexMode.OFF -> 0
        }))
        flushOrThrow()

        for (index in 0 until pageCount) {
            coroutineContext.ensureActive()
            onPageStarted(index, pageCount)
            val page = renderPage(index)

            try {
                val landscape = page.width > page.height
                val paperWmm = if (landscape) settings.paper.heightMm else settings.paper.widthMm
                val dpi = (page.width / (paperWmm / 25.4f)).toInt().coerceAtLeast(150)

                write(Cmd.pclPageSize(settings.paper.pclCode))
                write(Cmd.pclOrientation(landscape))
                write(Cmd.pclMediaPlain())
                write(Cmd.pclJobCopies(1))
                write(Cmd.pclXRes(dpi))
                write(Cmd.pclRasterRes(dpi))
                write(Cmd.pclRasterPresentationPortrait())
                // Uncompressed rows — simplest path; buffering keeps USB fast.
                write(Cmd.pclCompression(0))

                val color = settings.colorMode == ColorMode.COLOR && supportsColor
                if (color) write(Cmd.pclColorMode(4))

                write(Cmd.pclRasterStart())

                if (color) {
                    Raster.streamKcmyRows(page) { k, c, m, y, rowBytes ->
                        coroutineContext.ensureActive()
                        write(Cmd.pclRowHeader(rowBytes)); write(k)
                        write(Cmd.pclRowHeader(rowBytes)); write(c)
                        write(Cmd.pclRowHeader(rowBytes)); write(m)
                        write(Cmd.pclRowHeader(rowBytes)); write(y)
                    }
                } else {
                    Raster.streamMonoRows(page) { row, rowBytes ->
                        coroutineContext.ensureActive()
                        write(Cmd.pclRowHeader(rowBytes))
                        // Copy the row — Raster reuses the same ByteArray.
                        write(row.copyOf(rowBytes))
                    }
                }

                write(Cmd.pclRasterEnd())
                write(Cmd.pclEject())
                flushOrThrow()
            } finally {
                page.recycle()
            }
        }

        write(Cmd.pclReset())
        write(Cmd.pjlUel())
        flushOrThrow()
    }
}
