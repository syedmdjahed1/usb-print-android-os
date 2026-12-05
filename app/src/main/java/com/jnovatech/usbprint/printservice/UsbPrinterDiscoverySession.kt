package com.jnovatech.usbprint.printservice

import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrinterDiscoverySession
import com.jnovatech.usbprint.UsbPrintApp
import com.jnovatech.usbprint.core.AppLog
import com.jnovatech.usbprint.core.Tags
import com.jnovatech.usbprint.usb.UsbPrinterInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Reports USB OTG printers that the existing engine can open (bulk OUT present).
 */
class UsbPrinterDiscoverySession(
    private val service: UsbPrintService,
) : PrinterDiscoverySession() {

    private val app = service.application as UsbPrintApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private val tracked = linkedMapOf<String, PrinterId>()

    override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
        AppLog.d(Tags.PRINT, "printer discovery started")
        app.usb.refresh()
        publish(app.usb.printers.value)
        observeJob?.cancel()
        observeJob = scope.launch {
            app.usb.printers.collectLatest { list -> publish(list) }
        }
    }

    override fun onStopPrinterDiscovery() {
        AppLog.d(Tags.PRINT, "printer discovery stopped")
        observeJob?.cancel()
        observeJob = null
    }

    override fun onValidatePrinters(printerIds: MutableList<PrinterId>) {
        // Re-check attachment; drop printers that disappeared.
        app.usb.refresh()
        val live = app.usb.printers.value.associateBy { it.key }
        val stale = printerIds.filter { id ->
            val key = id.localId
            live[key]?.printInterfaceIndex == null
        }
        if (stale.isNotEmpty()) {
            removePrinters(stale)
            stale.forEach { tracked.remove(it.localId) }
        }
    }

    override fun onStartPrinterStateTracking(printerId: PrinterId) {
        val printer = app.usb.printers.value.firstOrNull { it.key == printerId.localId } ?: return
        addPrinters(listOf(toInfo(printerId, printer)))
    }

    override fun onStopPrinterStateTracking(printerId: PrinterId) {
        // No continuous status channel over bulk USB — nothing to tear down.
    }

    override fun onDestroy() {
        observeJob?.cancel()
        scope.cancel()
        tracked.clear()
    }

    private fun publish(list: List<UsbPrinterInfo>) {
        val printable = list.filter { it.printInterfaceIndex != null }
        val nextKeys = printable.map { it.key }.toSet()

        val toRemove = tracked.filterKeys { it !in nextKeys }.values.toList()
        if (toRemove.isNotEmpty()) {
            removePrinters(toRemove)
            toRemove.forEach { tracked.remove(it.localId) }
        }

        val toAdd = mutableListOf<PrinterInfo>()
        for (printer in printable) {
            val id = tracked.getOrPut(printer.key) { service.printerIdFor(printer.key) }
            toAdd += toInfo(id, printer)
        }
        if (toAdd.isNotEmpty()) addPrinters(toAdd)
    }

    private fun toInfo(id: PrinterId, printer: UsbPrinterInfo): PrinterInfo {
        val status = if (printer.hasPermission) PrinterInfo.STATUS_IDLE else PrinterInfo.STATUS_IDLE
        return UsbPrinterCapabilities.buildPrinterInfo(id, printer, status)
    }
}
