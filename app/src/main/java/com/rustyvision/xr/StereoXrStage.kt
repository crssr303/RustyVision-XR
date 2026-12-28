package com.rustyvision.xr

import android.content.Context
import android.hardware.*
import android.view.SurfaceView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
@Composable
fun StereoXrStage(
    cam: XrCameraController, camOn: Boolean, onCam: () -> Unit,
    wide: Boolean, onWide: () -> Unit, orient: Int, onOrient: () -> Unit,
    ipdMm: Float, showDock: Boolean, onToggleDock: () -> Unit, onExit: () -> Unit
) {
    val ctx = LocalContext.current
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        var last = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (last != 0L) {
                    val dt = (e.timestamp - last) * 1e-9f
                    yaw = (yaw + e.values[0] * dt * 260f).coerceIn(-600f, 600f)
                    pitch = (pitch - e.values[1] * dt * 260f).coerceIn(-350f, 350f)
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
                EyeView(eyeShift, yaw, pitch, cam, camOn, wide, orient, showDock, onCam, onWide, onOrient, { yaw = 0f; pitch = 0f }, onToggleDock, onExit, isLeft)
            }
        }
    }
}

@Composable
fun EyeView(
    eyeShift: Float, yaw: Float, pitch: Float, cam: XrCameraController, camOn: Boolean,
    wide: Boolean, orient: Int, dock: Boolean, onCam: () -> Unit, onWide: () -> Unit,
    onOrient: () -> Unit, onReset: () -> Unit, onDock: () -> Unit, onExit: () -> Unit, left: Boolean
) {
    val w = when (orient) { 0 -> 140.dp; 2 -> 285.dp; else -> 235.dp }
    val h = when (orient) { 0 -> 225.dp; 2 -> 125.dp; else -> 135.dp }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF020617))))) {
        if (camOn && left) {
            AndroidView(factory = { c ->
                SurfaceView(c).apply {
                    holder.addCallback(object : android.view.SurfaceHolder.Callback {
                        override fun surfaceCreated(h: android.view.SurfaceHolder) { cam.startCamera(h.surface) }
                        override fun surfaceChanged(h: android.view.SurfaceHolder, f: Int, w2: Int, h2: Int) {}
                        override fun surfaceDestroyed(h: android.view.SurfaceHolder) {}
                    })
                }
            }, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier.align(Alignment.Center)
                .offset { IntOffset((yaw + eyeShift).roundToInt(), pitch.roundToInt()) }
                .graphicsLayer { rotationY = (yaw * 0.04f).coerceIn(-25f, 25f); rotationX = (-pitch * 0.04f).coerceIn(-20f, 20f) }
                .size(w, h).clip(RoundedCornerShape(22.dp)).background(Color(0xD9111827)).border(1.5.dp, Color(0x66FFFFFF), RoundedCornerShape(22.dp)).padding(10.dp)
        ) {
            Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                Text(when (orient) { 0 -> "9:16 Portrait"; 2 -> "21:9 IMAX"; else -> "16:9 Cinema" }, color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Shizuku 3D Window", color = Color.White, fontSize = 11.sp)
                Box(Modifier.width(56.dp).height(4.dp).clip(CircleShape).background(Color(0x99FFFFFF)))
            }
        }
        Box(Modifier.align(Alignment.Center).size(6.dp).clip(CircleShape).background(Color(0xCC38BDF8)))
        if (dock) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).clip(CircleShape).background(Color(0xCC1E293B)).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DockBtn(if (camOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff, camOn, onCam)
                DockBtn(Icons.Rounded.ZoomOutMap, wide, onWide)
                DockBtn(Icons.Rounded.ScreenRotation, true, onOrient)
                DockBtn(Icons.Rounded.CenterFocusStrong, false, onReset)
                DockBtn(Icons.Rounded.VisibilityOff, false, onDock)
                DockBtn(Icons.Rounded.Close, false, onExit)
            }
        } else {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(42.dp, 10.dp).clip(CircleShape).background(Color(0x66FFFFFF)).clickable { onDock() })
        }
    }
}

@Composable
fun DockBtn(icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(24.dp).clip(CircleShape).background(if (active) Color(0xFF0A84FF) else Color(0x33FFFFFF)).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(13.dp))
    }
}
