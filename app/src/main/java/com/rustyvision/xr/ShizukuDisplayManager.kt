package com.rustyvision.xr

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.view.Surface
import rikka.shizuku.Shizuku

data class InstalledAppInfo(val name: String, val packageName: String)

class ShizukuDisplayManager(private val context: Context) {
    private var virtualDisplay: VirtualDisplay? = null
    var displayId: Int = -1
        private set

    fun isShizukuReady(): Boolean = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) { false }

    fun requestShizukuPermission(code: Int = 101) {
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(code)
        }
    }
    fun getLaunchableApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        return pm.queryIntentActivities(intent, 0)
            .map { InstalledAppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != context.packageName }
            .sortedBy { it.name.lowercase() }
    }

    fun setupDisplay(surface: Surface, mode: Int) {
        RustBridge.setOrientation(mode)
        val (w, h, dpi) = when (mode) {
            0 -> Triple(1080, 2400, 420)
            2 -> Triple(2560, 1080, 360)
            else -> Triple(1920, 1080, 360)
        }
        if (virtualDisplay == null) {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            virtualDisplay = dm.createVirtualDisplay(
                "RustyVision_XR", w, h, dpi, surface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
            )
            displayId = virtualDisplay?.display?.displayId ?: -1
        } else {
            virtualDisplay?.resize(w, h, dpi)
            virtualDisplay?.surface = surface
        }
    }

    fun launchAppOnVirtualDisplay(pkg: String) {
        if (displayId <= 0 || !isShizukuReady()) return
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return
        val comp = launchIntent.component?.flattenToShortString() ?: return
        try {
            val proc = Shizuku.newProcess(arrayOf("sh", "-c", "am start --display $displayId -n $comp"), null, null)
            proc.waitFor()
        } catch (_: Exception) {}
    }

    fun release() { virtualDisplay?.release(); virtualDisplay = null; displayId = -1 }
}
