package com.jnovatech.usbprint.printservice

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jnovatech.usbprint.UsbPrintApp
import com.jnovatech.usbprint.R
import com.jnovatech.usbprint.data.PrinterDatabase
import com.jnovatech.usbprint.ui.components.BannerTone
import com.jnovatech.usbprint.ui.components.InfoBanner
import com.jnovatech.usbprint.ui.components.ListRow
import com.jnovatech.usbprint.ui.components.SectionHeader
import com.jnovatech.usbprint.ui.theme.OpenPageTheme
import com.jnovatech.usbprint.ui.theme.OpenTheme
import com.jnovatech.usbprint.ui.theme.Tokens
import com.jnovatech.usbprint.usb.UsbPrinterInfo

/**
 * Minimal settings / troubleshooting UI exposed from
 * Settings → Printing → USB-Print.
 */
class PrintServiceSettingsActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as UsbPrintApp
        app.usb.start()
        app.usb.refresh()

        setContent {
            val themeMode by app.settings.themeMode.collectAsState()
            val dark = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            OpenPageTheme(darkTheme = dark) {
                val printers by app.usb.printers.collectAsState()
                var serviceEnabled by remember { mutableStateOf(PrintServiceStatus.isEnabled(this)) }
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            serviceEnabled = PrintServiceStatus.isEnabled(this@PrintServiceSettingsActivity)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(R.string.print_service_settings_title)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_arrow_back),
                                        contentDescription = stringResource(R.string.action_back),
                                    )
                                }
                            },
                        )
                    },
                    containerColor = OpenTheme.colors.background,
                ) { padding ->
                    PrintServiceSettingsContent(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(horizontal = Tokens.SpaceMD),
                        serviceEnabled = serviceEnabled,
                        printers = printers.filter { it.printInterfaceIndex != null },
                        onOpenApp = {
                            startActivity(
                                packageManager.getLaunchIntentForPackage(packageName)
                                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                        onOpenSystemPrint = {
                            PrintServiceStatus.openPrintSettings(this)
                        },
                        onRequestPermission = { printer ->
                            app.usb.requestPermission(printer) { app.usb.refresh() }
                        },
                        onRefresh = { app.usb.refresh() },
                    )
                }
            }
        }
    }
}

@Composable
private fun PrintServiceSettingsContent(
    modifier: Modifier = Modifier,
    serviceEnabled: Boolean,
    printers: List<UsbPrinterInfo>,
    onOpenApp: () -> Unit,
    onOpenSystemPrint: () -> Unit,
    onRequestPermission: (UsbPrinterInfo) -> Unit,
    onRefresh: () -> Unit,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Tokens.SpaceSM),
    ) {
        SectionHeader(stringResource(R.string.print_service_section_status))
        if (!serviceEnabled) {
            InfoBanner(
                text = stringResource(R.string.print_service_disabled_body),
                icon = R.drawable.ic_alert,
                tone = BannerTone.WARNING,
                action = {
                    TextButton(onClick = onOpenSystemPrint) {
                        Text(stringResource(R.string.print_service_disabled_action))
                    }
                },
            )
            InfoBanner(
                text = stringResource(R.string.print_service_how_to_enable),
                icon = R.drawable.ic_info,
            )
        } else {
            InfoBanner(
                text = stringResource(R.string.print_service_enabled_label),
                icon = R.drawable.ic_check,
                tone = BannerTone.SUCCESS,
            )
        }
        InfoBanner(
            text = stringResource(R.string.print_service_enable_hint),
            icon = R.drawable.ic_printer,
        )
        ListRow(
            icon = R.drawable.ic_settings,
            title = stringResource(R.string.print_service_open_system),
            subtitle = stringResource(R.string.print_service_open_system_hint),
            onClick = onOpenSystemPrint,
        )
        ListRow(
            icon = R.drawable.ic_document,
            title = stringResource(R.string.print_service_open_app),
            subtitle = stringResource(R.string.print_service_open_app_hint),
            onClick = onOpenApp,
        )
        ListRow(
            icon = R.drawable.ic_refresh,
            title = stringResource(R.string.print_service_refresh),
            subtitle = stringResource(R.string.print_service_refresh_hint),
            onClick = onRefresh,
        )

        SectionHeader(stringResource(R.string.print_service_section_usb))
        if (printers.isEmpty()) {
            InfoBanner(
                text = stringResource(R.string.print_service_no_printer),
                icon = R.drawable.ic_usb,
            )
        } else {
            printers.forEach { printer ->
                val status = if (printer.hasPermission)
                    stringResource(R.string.printers_status_connected)
                else stringResource(R.string.printers_status_permission)
                ListRow(
                    icon = R.drawable.ic_usb,
                    title = printer.name,
                    subtitle = stringResource(
                        R.string.print_service_printer_row,
                        status,
                        PrinterDatabase.driverLabel(printer.driverFamily),
                    ),
                    onClick = if (!printer.hasPermission) {
                        { onRequestPermission(printer) }
                    } else null,
                )
            }
        }

        SectionHeader(stringResource(R.string.print_service_section_help))
        InfoBanner(
            text = stringResource(R.string.print_service_troubleshoot),
            icon = R.drawable.ic_info,
        )
        // Spacer at end for scroll comfort
        androidx.compose.foundation.layout.Spacer(
            Modifier.padding(bottom = 24.dp),
        )
    }
}
