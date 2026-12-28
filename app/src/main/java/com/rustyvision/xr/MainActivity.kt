package com.rustyvision.xr

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var camCtrl: XrCameraController
    private lateinit var shizuku: ShizukuDisplayManager
    private val perm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        RustBridge.initEngine()
        camCtrl = XrCameraController(this)
        shizuku = ShizukuDisplayManager(this)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            perm.launch(Manifest.permission.CAMERA)
        }
        setContent { RustyVisionApp(camCtrl, shizuku) }
    }
}
@Composable
fun RustyVisionApp(cam: XrCameraController, shizuku: ShizukuDisplayManager) {
    val act = LocalContext.current as? Activity
    var inVr by remember { mutableStateOf(false) }
    var camOn by remember { mutableStateOf(true) }
    var camIdx by remember { mutableIntStateOf(0) }
    var orient by remember { mutableIntStateOf(1) }
    var ipd by remember { mutableFloatStateOf(62f) }
    var dock by remember { mutableStateOf(true) }
    var selectedPkg by remember { mutableStateOf<String?>(null) }
    val apps = remember { shizuku.getLaunchableApps() }

    LaunchedEffect(inVr) {
        act?.requestedOrientation = if (inVr) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    if (!inVr) {
        PortraitHome(camOn, { camOn = it; cam.toggleCameraPower(it) },
            cam.backCameras, camIdx, { camIdx = it; cam.selectCamera(it) },
            orient, { orient = it; RustBridge.setOrientation(it) },
            ipd, { ipd = it }, shizuku.isShizukuReady(), { shizuku.requestShizukuPermission() },
            apps, { pkg -> selectedPkg = pkg; inVr = true }, { inVr = true })
    } else {
        StereoXrStage(cam, shizuku, selectedPkg, camOn, { camOn = !camOn; cam.toggleCameraPower(camOn) },
            camIdx, { cam.cycleNextCamera(); camIdx = cam.selectedIndex }, orient,
            { orient = (orient + 1) % 3; RustBridge.setOrientation(orient) }, ipd, dock, { dock = !dock }, { inVr = false })
    }
}
@Composable
fun PortraitHome(
    camOn: Boolean, onCam: (Boolean) -> Unit, cameras: List<BackCameraInfo>,
    camIdx: Int, onCamSelect: (Int) -> Unit, orient: Int, onOrient: (Int) -> Unit,
    ipd: Float, onIpd: (Float) -> Unit, shizukuOk: Boolean, onShizuku: () -> Unit,
    apps: List<InstalledAppInfo>, onLaunchApp: (String) -> Unit, onStart: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Color(0xFF090B10)).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("RustyVision XR", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Spatial Computing OS • Rust Engine", color = Color(0xFF38BDF8), fontSize = 13.sp)

        Button(onClick = onStart, shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF)), modifier = Modifier.fillMaxWidth().height(54.dp)) {
            Icon(Icons.Rounded.ViewInAr, null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Enter Spatial XR", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Camera Passthrough", color = Color.White)
                    Switch(checked = camOn, onCheckedChange = onCam)
                }
                Text("Select Rear Camera Lens:", color = Color(0xFF94A3B8), fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cameras.forEachIndexed { i, info ->
                        FilterChip(selected = camIdx == i, onClick = { onCamSelect(i) }, label = { Text(info.label, fontSize = 11.sp) })
                    }
                }
                Text("Lens IPD: ${ipd.toInt()} mm", color = Color.White)
                Slider(value = ipd, onValueChange = onIpd, valueRange = 55f..75f)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("9:16 Portrait", "16:9 Cinema", "21:9 IMAX").forEachIndexed { i, t ->
                        FilterChip(selected = orient == i, onClick = { onOrient(i) }, label = { Text(t, fontSize = 11.sp) })
                    }
                }
                OutlinedButton(onClick = onShizuku, modifier = Modifier.fillMaxWidth()) {
                    Text(if (shizukuOk) "Shizuku Connected ✓" else "Connect Shizuku", color = Color.White)
                }
            }
        }

        Text("LAUNCH APP IN 3D SPACE", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                apps.take(15).forEach { app ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onLaunchApp(app.packageName) }.padding(10.dp),
                        Arrangement.SpaceBetween, Alignment.CenterVertically
                    ) {
                        Text(app.name, color = Color.White, fontSize = 15.sp)
                        Icon(Icons.Rounded.OpenInNew, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
