package com.rustyvision.xr

import android.content.Context
import android.graphics.*
import android.hardware.*
import android.view.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
@Composable
fun StereoXrStage(
    cam: XrCameraController, shizuku: ShizukuDisplayManager, initialPkg: String?,
    camOn: Boolean, onCam: () -> Unit, camIdx: Int, onCycleCam: () -> Unit,
    orient: Int, onOrient: () -> Unit, ipdMm: Float,
    showDock: Boolean, onToggleDock: () -> Unit, onExit: () -> Unit
) {
    val ctx = LocalContext.current
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var activeOverlay by remember { mutableIntStateOf(0) }
    var activeAppPkg by remember { mutableStateOf(initialPkg) }
    val apps = remember { shizuku.getLaunchableApps() }

    // Full 360-degree Spatial Head Tracking (windows stay in room when you turn your head!)
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        var last = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (last != 0L) {
                    val dt = (e.timestamp - last) * 1e-9f
                    // In landscape, values[0] is head turn left/right, values[1] is look up/down
                    yaw = (yaw + e.values[0] * dt * 420f).coerceIn(-3500f, 3500f)
                    pitch = (pitch + e.values[1] * dt * 420f).coerceIn(-1800f, 1800f)
                }
                last = e.timestamp
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        gyro?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sm.unregisterListener(listener) }
    }

    val shift = (ipdMm - 62f) * 1.5f
    Row(Modifier.fillMaxSize().background(Color.Black)) {
        listOf(true, false).forEach { isLeft ->
            val eyeShift = if (isLeft) -shift else shift
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(34.dp)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(34.dp))) {
                VisionEyeViewport(
                    eyeShift, yaw, pitch, zoomScale, { zoomScale = (zoomScale + 0.15f).coerceAtMost(1.8f) },
                    { zoomScale = (zoomScale - 0.15f).coerceAtLeast(0.6f) }, cam, shizuku, activeAppPkg,
                    { pkg -> activeAppPkg = pkg; activeOverlay = 0; if (pkg.isNotEmpty()) shizuku.launchAppOnVirtualDisplay(pkg) },
                    apps, activeOverlay, { activeOverlay = it }, camOn, onCam, camIdx, onCycleCam,
                    orient, onOrient, { yaw = 0f; pitch = 0f }, showDock, onToggleDock, onExit, isLeft
                )
            }
        }
    }
}
