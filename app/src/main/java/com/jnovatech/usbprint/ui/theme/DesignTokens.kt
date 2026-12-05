package com.jnovatech.usbprint.ui.theme

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * USB-Print design tokens — spacing, shape, elevation, motion, icons.
 * Screens reference these (or [OpenColors]) instead of inventing raw values.
 */
object Tokens {
    // ------------------------------------------------------------ spacing
    val SpaceXS = 4.dp
    val SpaceSM = 8.dp
    val SpaceMD = 12.dp
    val SpaceLG = 16.dp
    val SpaceXL = 20.dp
    val SpaceXXL = 28.dp
    val SpaceXXXL = 40.dp

    // -------------------------------------------------------------- shape
    val RadiusSM = 8.dp   // fields, chips, banners
    val RadiusMD = 14.dp  // cards, list rows
    val RadiusLG = 20.dp  // dialogs, sheets

    // ---------------------------------------------------------- elevation
    // Prefer tonal contrast + hairline borders; shadow only where the
    // surface genuinely floats above content (dialogs, bottom bars).
    val ElevSheet = 6.dp

    // --------------------------------------------------------------- icons
    val IconSM = 16.dp    // inline icons inside chips / banners
    val IconMD = 20.dp    // standard inline icon
    val IconLG = 24.dp    // navigation & toolbar icons

    // -------------------------------------------------------- touch target
    val TouchMin = 48.dp  // minimum interactive extent, both axes

    // --------------------------------------------------------------- motion
    // Milliseconds. All animation goes through [rememberMotionDuration] so
    // reduced-motion preferences collapse these to zero.
    val MotionFast = 150
    val MotionBase = 220
    val MotionSlow = 320

    // ------------------------------------------------------------- layout
    // Maximum readable column for centered tablet layouts.
    val ContentMaxWidth = 640.dp
    // Width of the detail pane in two-pane (expanded) layouts.
    val DetailPaneWidth = 420.dp
    // Breakpoints follow the Material window size classes.
    const val WIDTH_MEDIUM = 600   // dp — compact -> medium
    const val WIDTH_EXPANDED = 840 // dp — medium -> expanded
}

/** Letter-spacing token used by section headers (em-style tracking). */
val SectionTracking = 1.4.sp
