package com.rustyvision.xr

import android.content.Context
import android.hardware.*
import android.view.SurfaceView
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
@Composable
fun StereoXrStage(
    cam: XrCameraController, shizuku: ShizukuDisplayManager, initialPkg: String?,
    camOn: Boolean, onCam: () -> Unit, wide: Boolean, onWide: () -> Unit,
    orient: Int, onOrient: () -> Unit, ipdMm: Float,
    showDock: Boolean, onToggleDock: () -> Unit, onExit: () -> Unit
) {
    val ctx = LocalContext.current
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var activeOverlay by remember { mutableIntStateOf(0) } // 0=None, 1=PhoneApps, 2=MoreMenu
    var activeAppPkg by remember { mutableStateOf(initialPkg) }
    val apps = remember { shizuku.getLaunchableApps() }

    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        var last = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (last != 0L) {
                    val dt = (e.timestamp - last) * 1e-9f
                    yaw = (yaw + e.values[0] * dt * 280f).coerceIn(-750f, 750f)
                    pitch = (pitch - e.values[1] * dt * 280f).coerceIn(-400f, 400f)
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
                    eyeShift, yaw, pitch, zoomScale, { zoomScale = (zoomScale + 0.15f).coerceAtMost(1.6f) },
                    { zoomScale = (zoomScale - 0.15f).coerceAtLeast(0.7f) }, cam, shizuku, activeAppPkg,
                    { pkg -> activeAppPkg = pkg; activeOverlay = 0; shizuku.launchAppOnVirtualDisplay(pkg) },
                    apps, activeOverlay, { activeOverlay = it }, camOn, onCam, wide, onWide,
                    orient, onOrient, { yaw = 0f; pitch = 0f }, showDock, onToggleDock, onExit, isLeft
                )
            }
        }
    }
}
@Composable
fun VisionEyeViewport(
    eyeShift: Float, yaw: Float, pitch: Float, zoom: Float, onZoomIn: () -> Unit, onZoomOut: () -> Unit,
    cam: XrCameraController, shizuku: ShizukuDisplayManager, activePkg: String?,
    onSelectApp: (String) -> Unit, apps: List<InstalledAppInfo>,
    overlay: Int, setOverlay: (Int) -> Unit, camOn: Boolean, onCam: () -> Unit,
    wide: Boolean, onWide: () -> Unit, orient: Int, onOrient: () -> Unit,
    onReset: () -> Unit, dock: Boolean, onDock: () -> Unit, onExit: () -> Unit, left: Boolean
) {
    val w = (when (orient) { 0 -> 130.dp; 2 -> 255.dp; else -> 210.dp }) * zoom
    val h = (when (orient) { 0 -> 205.dp; 2 -> 115.dp; else -> 125.dp }) * zoom

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0E131F), Color(0xFF03050A))))) {
        if (camOn && left) {
            AndroidView(factory = { c ->
                SurfaceView(c).apply {
                    holder.addCallback(object : android.view.SurfaceHolder.Callback {
                        override fun surfaceCreated(h2: android.view.SurfaceHolder) { cam.startCamera(h2.surface) }
                        override fun surfaceChanged(h2: android.view.SurfaceHolder, f: Int, w2: Int, h3: Int) {}
                        override fun surfaceDestroyed(h2: android.view.SurfaceHolder) {}
                    })
                }
            }, modifier = Modifier.fillMaxSize())
        }

        // Main 3D Curved App Window + Side Floating Controls (Like Screenshot 1 & 2)
        Row(
            Modifier.align(Alignment.Center)
                .offset { IntOffset((yaw + eyeShift).roundToInt(), pitch.roundToInt()) }
                .graphicsLayer { rotationY = (yaw * 0.045f).coerceIn(-28f, 28f); rotationX = (-pitch * 0.045f).coerceIn(-22f, 22f) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Left +, - Zoom Controls
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniGlassBtn(Icons.Rounded.Add, onZoomIn)
                MiniGlassBtn(Icons.Rounded.Remove, onZoomOut)
            }

            // Center VirtualDisplay Window
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(w, h).clip(RoundedCornerShape(20.dp)).background(Color(0xE6111827)).border(1.5.dp, Color(0x66FFFFFF), RoundedCornerShape(20.dp))) {
                    if (left) {
                        AndroidView(factory = { c ->
                            SurfaceView(c).apply {
                                holder.addCallback(object : android.view.SurfaceHolder.Callback {
                                    override fun surfaceCreated(s: android.view.SurfaceHolder) {
                                        shizuku.setupDisplay(s.surface, orient)
                                        activePkg?.let { shizuku.launchAppOnVirtualDisplay(it) }
                                    }
                                    override fun surfaceChanged(s: android.view.SurfaceHolder, f: Int, w2: Int, h2: Int) {
                                        shizuku.setupDisplay(s.surface, orient)
                                    }
                                    override fun surfaceDestroyed(s: android.view.SurfaceHolder) {}
                                })
                            }
                        }, modifier = Modifier.fillMaxSize())
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(activePkg ?: "Select App from Dock", color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                // Bottom Window Bar (Close, Rotate Portrait/Landscape, Drag Handle)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniGlassBtn(Icons.Rounded.Close) { onSelectApp("") }
                    Box(Modifier.width(54.dp).height(4.dp).clip(CircleShape).background(Color(0xB3FFFFFF)))
                    MiniGlassBtn(Icons.Rounded.ScreenRotation, onOrient)
                }
            }

            // Right Scroll Up/Down Arrows
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniGlassBtn(Icons.Rounded.KeyboardArrowUp) {}
                MiniGlassBtn(Icons.Rounded.KeyboardArrowDown) {}
            }
        }

        // Overlay 1: "Phone Apps" Floating Glass Grid (Like Screenshot 3)
        if (overlay == 1) {
            Column(
                Modifier.align(Alignment.Center).size(240.dp, 165.dp).clip(RoundedCornerShape(24.dp))
                    .background(Color(0xEB181C26)).border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(24.dp)).padding(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Phone apps", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    MiniGlassBtn(Icons.Rounded.Close) { setOverlay(0) }
                }
                Spacer(Modifier.height(6.dp))
                LazyVerticalGrid(columns = GridCells.Fixed(3), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(apps.take(12)) { app ->
                        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF)).clickable { onSelectApp(app.packageName) }.padding(6.dp), contentAlignment = Alignment.Center) {
                            Text(app.name.take(9), color = Color.White, fontSize = 9.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Overlay 2: "More" Floating Control Grid (Like Screenshot 4)
        if (overlay == 2) {
            Column(
                Modifier.align(Alignment.Center).size(240.dp, 155.dp).clip(RoundedCornerShape(24.dp))
                    .background(Color(0xEB181C26)).border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(24.dp)).padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("More Controls", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    MiniGlassBtn(Icons.Rounded.Close) { setOverlay(0) }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    MoreTile(if (camOn) "Cam ON" else "Cam OFF", Icons.Rounded.Videocam, camOn, onCam)
                    MoreTile(if (wide) "0.5x Wide" else "1x Main", Icons.Rounded.ZoomOutMap, wide, onWide)
                    MoreTile("Rotate", Icons.Rounded.ScreenRotation, true, onOrient)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    MoreTile("Recenter", Icons.Rounded.CenterFocusStrong, false) { onReset(); setOverlay(0) }
                    MoreTile("Apps", Icons.Rounded.Apps, false) { setOverlay(1) }
                    MoreTile("Leave VR", Icons.Rounded.ExitToApp, false, onExit)
                }
            }
        }

        // Center Gaze Dot
        Box(Modifier.align(Alignment.Center).size(5.dp).clip(CircleShape).background(Color(0xCC38BDF8)))

        // Bottom Curved Dock (Like Screenshot 3 & 4)
        if (dock) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(RoundedCornerShape(20.dp))
                    .background(Color(0xD91A1F2B)).border(1.dp, Color(0x4DFFFFFF), RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Text("XR OS", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                DockTile(Icons.Rounded.PlayArrow, Color(0xFFEF4444)) { onSelectApp("com.google.android.youtube") }
                DockTile(Icons.Rounded.Public, Color(0xFF3B82F6)) { onSelectApp("com.android.chrome") }
                DockTile(Icons.Rounded.Apps, Color(0xFF22C55E)) { setOverlay(if (overlay == 1) 0 else 1) }
                DockTile(Icons.Rounded.MoreHoriz, Color(0xFF64748B)) { setOverlay(if (overlay == 2) 0 else 2) }
                MiniGlassBtn(Icons.Rounded.VisibilityOff, onDock)
            }
        } else {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(42.dp, 8.dp).clip(CircleShape).background(Color(0x66FFFFFF)).clickable { onDock() })
        }
    }
}

@Composable
fun MiniGlassBtn(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xCC1E293B)).border(1.dp, Color(0x4DFFFFFF), CircleShape).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(12.dp))
    }
}

@Composable
fun DockTile(icon: ImageVector, bg: Color, onClick: () -> Unit) {
    Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(bg).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
    }
}

@Composable
fun MoreTile(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(if (active) Color(0xFF0A84FF) else Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Text(label, color = Color.White, fontSize = 8.sp)
    }
}
