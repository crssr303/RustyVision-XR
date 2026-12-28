package com.rustyvision.xr

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.view.Surface
import rikka.shizuku.Shizuku

class ShizukuDisplayManager(private val context: Context) {
    private var virtualDisplay: VirtualDisplay? = null
    private var currentSurface: Surface? = null
    private var currentMode: Int = 1 // 0=Portrait, 1=Landscape, 2=Ultrawide

    fun isShizukuReady(): Boolean {
        return try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    fun requestShizukuPermission(requestCode: Int = 101) {
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(requestCode)
        }
    }

    fun createOrResizeDisplay(surface: Surface, mode: Int) {
        currentSurface = surface
        currentMode = mode
        RustBridge.setOrientation(mode)

        val (width, height, dpi) = when (mode) {
            0 -> Triple(1080, 2400, 420) // Portrait (Reels, WhatsApp)
            2 -> Triple(2560, 1080, 360) // Ultrawide 21:9 (IMAX Movies)
            else -> Triple(1920, 1080, 360) // Landscape 16:9 (YouTube, Games)
        }

        if (virtualDisplay == null) {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            virtualDisplay = dm.createVirtualDisplay(
                "RustyVision_XR_Window",
                width,
                height,
                dpi,
                surface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
            )
        } else {
            virtualDisplay?.resize(width, height, dpi)
            virtualDisplay?.surface = surface
        }
    }

    fun release() {
        virtualDisplay?.release()
        virtualDisplay = null
    }
}
