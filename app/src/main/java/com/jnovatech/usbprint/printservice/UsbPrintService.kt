package com.jnovatech.usbprint.printservice

import android.content.Intent
import android.print.PrinterId
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import com.jnovatech.usbprint.UsbPrintApp
import com.jnovatech.usbprint.core.AppLog
import com.jnovatech.usbprint.core.PrintProblem
import com.jnovatech.usbprint.core.Tags
import com.jnovatech.usbprint.print.PrintOutcome
import com.jnovatech.usbprint.usb.UsbPrinterInfo

/**
 * Android system Print Service backed by USB-Print's existing USB + driver engine.
 */
class UsbPrintService : PrintService() {

    private lateinit var runner: SystemPrintJobRunner

    override fun onCreate() {
        super.onCreate()
        val app = application as UsbPrintApp
        if (!::runner.isInitialized) {
            // Ensure USB discovery is running even if the Activity never opened.
            app.usb.start()
            runner = SystemPrintJobRunner(app)
        }
        AppLog.d(Tags.PRINT, "UsbPrintService created")
    }

    override fun onDestroy() {
        runner.cancelAll()
        super.onDestroy()
    }

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession =
        UsbPrinterDiscoverySession(this)

    override fun onRequestCancelPrintJob(printJob: PrintJob) {
        val id = printJob.id.toString()
        AppLog.d(Tags.PRINT, "cancel requested for $id")
        runner.cancel(id)
        if (printJob.isQueued || printJob.isStarted) {
            printJob.cancel()
        }
    }

    override fun onPrintJobQueued(printJob: PrintJob) {
        val info = printJob.info
        val printerId = info.printerId
        if (printerId == null) {
            printJob.fail("No printer selected.")
            return
        }
        val localId = printerId.localId
        val printer = runner.resolvePrinter(localId)
        if (printer == null) {
            printJob.fail(SystemPrintJobRunner.failMessage(PrintProblem.NO_PRINTER, 0))
            return
        }
        if (printer.printInterfaceIndex == null) {
            printJob.fail("This USB device has no printable interface.")
            return
        }
        if (!printer.hasPermission) {
            // Ask the user for USB access, then they can reprint.
            requestUsbPermission(printer)
            printJob.fail(SystemPrintJobRunner.failMessage(PrintProblem.NO_PERMISSION, 0))
            return
        }

        if (!printJob.isQueued) return

        // Framework requires start() before document data is readable.
        printJob.start()
        val document = printJob.document
        val data = document?.data
        if (data == null) {
            printJob.fail(SystemPrintJobRunner.failMessage(PrintProblem.OPEN_FAILED, 0))
            return
        }

        val jobKey = printJob.id.toString()
        val label = info.label?.toString().orEmpty().ifBlank {
            document.info?.name?.toString().orEmpty()
        }.ifBlank { "Print job" }

        runner.enqueue(
            jobId = jobKey,
            printer = printer,
            info = info,
            documentFd = data,
            fileName = label,
            onProgress = { progress ->
                if (printJob.isStarted) {
                    printJob.setProgress(progress.coerceIn(0f, 1f))
                }
            },
            onFinished = { outcome ->
                when (outcome) {
                    is PrintOutcome.Success -> {
                        if (printJob.isStarted) printJob.complete()
                    }
                    is PrintOutcome.Failure -> {
                        if (outcome.problem == PrintProblem.CANCELLED) {
                            if (printJob.isStarted || printJob.isQueued) printJob.cancel()
                        } else if (printJob.isStarted || printJob.isQueued) {
                            printJob.fail(
                                SystemPrintJobRunner.failMessage(outcome.problem, outcome.pagesSent),
                            )
                        }
                    }
                }
            },
        )
    }

    fun printerIdFor(localId: String): PrinterId = generatePrinterId(localId)

    private fun requestUsbPermission(printer: UsbPrinterInfo) {
        val intent = Intent(this, UsbPermissionActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(UsbPermissionActivity.EXTRA_DEVICE_NAME, printer.device.deviceName)
            putExtra(UsbPermissionActivity.EXTRA_PRINTER_KEY, printer.key)
        }
        runCatching { startActivity(intent) }
            .onFailure { AppLog.w(Tags.USB, "could not start USB permission activity", it) }
    }
}
