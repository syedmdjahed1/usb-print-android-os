package com.jnovatech.usbprint.printservice

import android.content.Context
import android.os.ParcelFileDescriptor
import android.print.PrintJobInfo
import com.jnovatech.usbprint.UsbPrintApp
import com.jnovatech.usbprint.core.AppLog
import com.jnovatech.usbprint.core.PrintProblem
import com.jnovatech.usbprint.core.Tags
import com.jnovatech.usbprint.data.PrinterDatabase
import com.jnovatech.usbprint.print.PageRenderer
import com.jnovatech.usbprint.print.PrintJobRequest
import com.jnovatech.usbprint.print.PrintOutcome
import com.jnovatech.usbprint.print.PrintProgress
import com.jnovatech.usbprint.usb.UsbPrinterInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Bridges Android [android.printservice.PrintJob] documents into [com.jnovatech.usbprint.print.PrintJobEngine].
 */
class SystemPrintJobRunner(private val app: UsbPrintApp) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val active = ConcurrentHashMap<String, Job>()

    fun isActive(jobId: String): Boolean = active[jobId]?.isActive == true

    fun cancel(jobId: String) {
        active.remove(jobId)?.cancel()
    }

    fun cancelAll() {
        active.keys.toList().forEach { cancel(it) }
    }

    /**
     * Runs a system print job. [onProgress] reports page transfer for [android.printservice.PrintJob.setProgress].
     * Returns the engine outcome; caller updates the Android PrintJob lifecycle.
     */
    fun enqueue(
        jobId: String,
        printer: UsbPrinterInfo,
        info: PrintJobInfo,
        documentFd: ParcelFileDescriptor,
        fileName: String,
        onProgress: (Float) -> Unit,
        onFinished: (PrintOutcome) -> Unit,
    ) {
        cancel(jobId)
        val job = scope.launch {
            var pfd: ParcelFileDescriptor? = documentFd
            try {
                val settings = PrintAttributesMapper.toSettings(info)
                val driver = app.settings.driverOverride(printer.key) ?: printer.driverFamily
                // Dup the FD so PdfRenderer can seek independently of the service lifecycle.
                val localPfd = ParcelFileDescriptor.dup(documentFd.fileDescriptor)
                pfd?.close()
                pfd = localPfd

                val request = PrintJobRequest(
                    printer = printer,
                    driverFamily = driver,
                    source = PageRenderer.Source.Pdf(localPfd.fileDescriptor),
                    fileName = fileName.ifBlank { "Print job" },
                    settings = settings,
                    rawText = null,
                    sourceUri = null,
                )

                val outcome = app.engine.print(request) { progress ->
                    when (progress) {
                        is PrintProgress.Rendering -> {
                            val total = progress.total.coerceAtLeast(1)
                            onProgress((progress.pageIndex.toFloat() / total) * 0.5f)
                        }
                        is PrintProgress.Transferring -> {
                            val total = progress.total.coerceAtLeast(1)
                            onProgress(0.5f + (progress.pageIndex.toFloat() / total) * 0.5f)
                        }
                        PrintProgress.Finished -> onProgress(1f)
                    }
                }
                onFinished(outcome)
            } catch (e: CancellationException) {
                onFinished(PrintOutcome.Failure(PrintProblem.CANCELLED))
                throw e
            } catch (e: Exception) {
                AppLog.e(Tags.PRINT, "system print job failed", e)
                onFinished(PrintOutcome.Failure(PrintProblem.RENDER))
            } finally {
                active.remove(jobId)
                runCatching { pfd?.close() }
            }
        }
        active[jobId] = job
    }

    fun resolvePrinter(localId: String): UsbPrinterInfo? {
        app.usb.refresh()
        return app.usb.printers.value.firstOrNull { it.key == localId }
    }

    fun printablePrinters(): List<UsbPrinterInfo> {
        app.usb.refresh()
        return app.usb.printers.value.filter { it.printInterfaceIndex != null }
    }

    companion object {
        fun from(context: Context): SystemPrintJobRunner {
            val app = context.applicationContext as UsbPrintApp
            return SystemPrintJobRunner(app)
        }

        fun failMessage(problem: PrintProblem, pagesSent: Int): String = when (problem) {
            PrintProblem.NO_PRINTER -> "No USB printer is connected."
            PrintProblem.NO_PERMISSION -> "USB permission was denied for this printer. Open USB-Print and allow access."
            PrintProblem.TRANSPORT ->
                if (pagesSent > 0) "USB transfer stopped after $pagesSent page(s). Check the cable and retry."
                else "The printer stopped responding over USB. Re-plug the cable and try again."
            PrintProblem.OPEN_FAILED -> "The print document could not be opened."
            PrintProblem.RENDER -> "Preparing pages failed. Try a different quality setting."
            PrintProblem.BAD_RANGE -> "The selected page range is invalid."
            PrintProblem.CANCELLED -> "Print cancelled."
        }

        fun driverLabel(family: PrinterDatabase.DriverFamily): String =
            PrinterDatabase.driverLabel(family)
    }
}
