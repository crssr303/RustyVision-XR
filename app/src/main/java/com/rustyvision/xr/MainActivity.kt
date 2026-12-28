package com.rustyvision.xr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var cameraController: XrCameraController
    private lateinit var shizukuManager: ShizukuDisplayManager

    private val requestCamPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        RustBridge.initEngine()
        cameraController = XrCameraController(this)
        shizukuManager = ShizukuDisplayManager(this)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestCamPerm.launch(Manifest.permission.CAMERA)
        }

        setContent {
            RustyVisionDashboard(cameraController, shizukuManager)
        }
    }
}

@Composable
fun RustyVisionDashboard(
    camController: XrCameraController,
    shizukuManager: ShizukuDisplayManager
) {
    var isHindi by remember { mutableStateOf(false) }
    var camOn by remember { mutableStateOf(true) }
    var wideLens by remember { mutableStateOf(true) }
    var orientationMode by remember { mutableIntStateOf(1) } // 0=Portrait, 1=Landscape, 2=Ultrawide
    var vrSplitMode by remember { mutableStateOf(false) }
    var ipdValue by remember { mutableFloatStateOf(62f) }

    val glassBg = Color(0xCC16181D)
    val glassBorder = Color(0x4DFFFFFF)
    val accentCyan = Color(0xFF38BDF8)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1E293B), Color(0xFF090D16))
                )
            )
            .padding(16.dp)
    ) {
        // Live Passthrough Preview Layer (Disabled when Camera OFF in 360 Panorama)
        if (camOn) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : android.view.SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                camController.startCamera(holder.surface)
                            }
                            override fun surfaceChanged(h: android.view.SurfaceHolder, f: Int, w: Int, h2: Int) {}
                            override fun surfaceDestroyed(h: android.view.SurfaceHolder) {}
                        })
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(28.dp))
            )
        }

        // Apple visionOS Frosted Glass Control Panel
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 680.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(glassBg)
                .border(1.dp, glassBorder, RoundedCornerShape(32.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "RustyVision XR",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) "Rust Spatial Engine • Shizuku Ready" else "Rust Spatial Engine • visionOS + Meta UI",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                }

                // Language Switcher Pill
                FilledTonalButton(
                    onClick = { isHindi = !isHindi },
                    shape = CircleShape
                ) {
                    Text(if (isHindi) "English" else "हिंदी / Hinglish")
                }
            }

            // Camera Passthrough & Lens Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Manual Camera ON/OFF (Saves battery & heat in 360 Panorama)
                Button(
                    onClick = {
                        camOn = !camOn
                        camController.toggleCameraPower(camOn)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (camOn) accentCyan else Color(0xFF334155)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isHindi) {
                            if (camOn) "Camera: ON (Passthrough)" else "Camera: OFF (360 Battery Save)"
                        } else {
                            if (camOn) "Camera: ON" else "Camera: OFF (360° Save)"
                        },
                        color = if (camOn) Color.Black else Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // 1x Main vs 0.5x Ultra-Wide Lens Switch
                Button(
                    onClick = {
                        wideLens = !wideLens
                        camController.switchLens(wideLens)
                    },
                    enabled = camOn,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (wideLens) "Lens: 0.5x Ultra-Wide" else "Lens: 1x Main",
                        color = Color.White
                    )
                }
            }

            // App Window Rotation (Fixes Batash VR Portrait-Only Bug)
            Text(
                text = if (isHindi) "Phone Apps Window Rotation (Shizuku):" else "App Window Orientation (Shizuku VirtualDisplay):",
                color = Color(0xFFCBD5E1),
                fontSize = 14.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Portrait (9:16)", "Landscape (16:9)", "Ultrawide (21:9)").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = orientationMode == idx,
                        onClick = {
                            orientationMode = idx
                            RustBridge.setOrientation(idx)
                        },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Optical IPD Slider
            Column {
                Text(
                    text = "Lens IPD Distance: ${ipdValue.toInt()} mm",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
                Slider(
                    value = ipdValue,
                    onValueChange = { ipdValue = it },
                    valueRange = 55f..75f
                )
            }

            // Bottom Action Row: Shizuku + Launch VR
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { shizukuManager.requestShizukuPermission() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (shizukuManager.isShizukuReady()) "Shizuku Connected ✓" else "Connect Shizuku",
                        color = Color.White
                    )
                }

                Button(
                    onClick = { vrSplitMode = !vrSplitMode },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Text(
                        text = if (vrSplitMode) "Exit VR Split" else "Start RustyVision XR",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
