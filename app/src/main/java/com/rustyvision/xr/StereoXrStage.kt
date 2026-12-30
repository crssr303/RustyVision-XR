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
@Composable
fun VisionEyeViewport(
    eyeShift: Float, yaw: Float, pitch: Float, zoom: Float, onZoomIn: () -> Unit, onZoomOut: () -> Unit,
    cam: XrCameraController, shizuku: ShizukuDisplayManager, activePkg: String?,
    onSelectApp: (String) -> Unit, apps: List<InstalledAppInfo>,
    overlay: Int, setOverlay: (Int) -> Unit, camOn: Boolean, onCam: () -> Unit,
    camIdx: Int, onCycleCam: () -> Unit, orient: Int, onOrient: () -> Unit,
    onReset: () -> Unit, dock: Boolean, onDock: () -> Unit, onExit: () -> Unit, left: Boolean
) {
    val w = (when (orient) { 0 -> 130.dp; 2 -> 255.dp; else -> 210.dp }) * zoom
    val h = (when (orient) { 0 -> 205.dp; 2 -> 115.dp; else -> 125.dp }) * zoom
    val lensLabel = remember(camIdx) { cam.getCurrentCameraLabel().substringBefore(" ") }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0E131F), Color(0xFF03050A))))) {
        // 1. Upright Camera Passthrough (Rotated -90 deg for landscape headset)
        if (camOn && left) {
            AndroidView(factory = { c ->
                TextureView(c).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            val m = android.graphics.Matrix()

                            m.postRotate(-90f, width / 2f, height / 2f)
                            m.postScale(height.toFloat() / width, width.toFloat() / height, width / 2f, height / 2f)
                            setTransform(m)
                            cam.startCamera(Surface(st))
                        }
                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w2: Int, h2: Int) {}
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                    }
                }
            }, modifier = Modifier.fillMaxSize())
        }

        // 2. 3D Anchored Floating App Window (Moves out of view when you turn your head!)
        Row(
            Modifier.align(Alignment.Center)
                .offset { IntOffset((yaw + eyeShift).roundToInt(), pitch.roundToInt()) }
                .graphicsLayer { rotationY = (yaw * 0.035f).coerceIn(-35f, 35f); rotationX = (-pitch * 0.035f).coerceIn(-25f, 25f) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniGlassBtn(Icons.Rounded.Add, onZoomIn)
                MiniGlassBtn(Icons.Rounded.Remove, onZoomOut)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(w, h).clip(RoundedCornerShape(20.dp)).background(Color(0xE6111827)).border(1.5.dp, Color(0x66FFFFFF), RoundedCornerShape(20.dp))) {
                    if (left) {
                        AndroidView(factory = { c ->
                            TextureView(c).apply {
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w2: Int, h2: Int) {
                                        shizuku.setupDisplay(Surface(st), orient)
                                        activePkg?.let { if (it.isNotEmpty()) shizuku.launchAppOnVirtualDisplay(it) }
                                    }
                                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w2: Int, h2: Int) {
                                        shizuku.setupDisplay(Surface(st), orient)
                                    }
                                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                                }
                            }
                        }, modifier = Modifier.fillMaxSize())
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (activePkg.isNullOrEmpty()) "Open App from Dock" else activePkg, color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniGlassBtn(Icons.Rounded.Close) { onSelectApp("") }
                    Box(Modifier.width(54.dp).height(4.dp).clip(CircleShape).background(Color(0xB3FFFFFF)))
                    MiniGlassBtn(Icons.Rounded.ScreenRotation, onOrient)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniGlassBtn(Icons.Rounded.KeyboardArrowUp) {}
                MiniGlassBtn(Icons.Rounded.KeyboardArrowDown) {}
            }
        }

        // 3. 3D Anchored Bottom Curved Dock (Stays down in space—look down to see it!)
        if (dock) {
            Row(
                Modifier.align(Alignment.BottomCenter)
                    .offset { IntOffset((yaw * 0.85f + eyeShift).roundToInt(), (pitch * 0.85f - 10f).roundToInt()) }
                    .clip(RoundedCornerShape(20.dp))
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

        // 4. Floating Overlays (Phone Apps & More Controls)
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
                    MoreTile(lensLabel, Icons.Rounded.Cameraswitch, true, onCycleCam)
                    MoreTile("Rotate", Icons.Rounded.ScreenRotation, true, onOrient)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    MoreTile("Recenter", Icons.Rounded.CenterFocusStrong, false) { onReset(); setOverlay(0) }
                    MoreTile("Apps", Icons.Rounded.Apps, false) { setOverlay(1) }
                    MoreTile("Leave VR", Icons.Rounded.ExitToApp, false, onExit)
                }
            }
        }

        Box(Modifier.align(Alignment.Center).size(5.dp).clip(CircleShape).background(Color(0xCC38BDF8)))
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
