package com.jnovatech.usbprint.printservice

import android.app.Activity
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.widget.Toast
import com.jnovatech.usbprint.UsbPrintApp
import com.jnovatech.usbprint.R

/**
 * Lightweight activity that requests USB device permission when a system print
 * job needs access the user has not granted yet.
 */
class UsbPermissionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as UsbPrintApp
        val key = intent.getStringExtra(EXTRA_PRINTER_KEY)
        val deviceName = intent.getStringExtra(EXTRA_DEVICE_NAME)

        app.usb.refresh()
        val printer = when {
            key != null -> app.usb.printers.value.firstOrNull { it.key == key }
            deviceName != null -> {
                val usb = getSystemService(USB_SERVICE) as UsbManager
                val device = usb.deviceList.values.firstOrNull { it.deviceName == deviceName }
                app.usb.printers.value.firstOrNull { it.device.deviceId == device?.deviceId }
            }
            else -> app.usb.printers.value.firstOrNull()
        }

        if (printer == null) {
            Toast.makeText(this, R.string.print_service_no_printer, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (printer.hasPermission) {
            Toast.makeText(this, R.string.print_service_usb_ready, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        Toast.makeText(this, R.string.print_service_usb_prompt, Toast.LENGTH_LONG).show()
        app.usb.requestPermission(printer) { granted ->
            val msg = if (granted) R.string.print_service_usb_ready else R.string.print_service_usb_denied
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    companion object {
        const val EXTRA_PRINTER_KEY = "printer_key"
        const val EXTRA_DEVICE_NAME = "device_name"
    }
}
