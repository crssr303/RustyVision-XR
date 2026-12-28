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
import androidx.compose.ui.graphics.vector.ImageVector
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
    var hindi by remember { mutableStateOf(false) }
    var camOn by remember { mutableStateOf(true) }
    var wide by remember { mutableStateOf(true) }
    var orient by remember { mutableIntStateOf(1) }
    var ipd by remember { mutableFloatStateOf(62f) }
    var dock by remember { mutableStateOf(true) }

    LaunchedEffect(inVr) {
        act?.requestedOrientation = if (inVr) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    if (!inVr) {
        PortraitHome(hindi, { hindi = !hindi }, camOn, { camOn = it; cam.toggleCameraPower(it) },
            wide, { wide = it; cam.switchLens(it) }, orient, { orient = it; RustBridge.setOrientation(it) },
            ipd, { ipd = it }, shizuku.isShizukuReady(), { shizuku.requestShizukuPermission() }, { inVr = true })
    } else {
        StereoXrStage(cam, camOn, { camOn = !camOn; cam.toggleCameraPower(camOn) },
            wide, { wide = !wide; cam.switchLens(wide) }, orient,
            { orient = (orient + 1) % 3; RustBridge.setOrientation(orient) }, ipd, dock, { dock = !dock }, { inVr = false })
    }
}
@Composable
fun PortraitHome(
    hindi: Boolean, onLang: () -> Unit, camOn: Boolean, onCam: (Boolean) -> Unit,
    wide: Boolean, onWide: (Boolean) -> Unit, orient: Int, onOrient: (Int) -> Unit,
    ipd: Float, onIpd: (Float) -> Unit, shizukuOk: Boolean, onShizuku: () -> Unit, onStart: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Color(0xFF090B10)).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("RustyVision XR", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            FilledTonalButton(onClick = onLang, shape = CircleShape) { Text(if (hindi) "EN" else "हिंदी") }
        }
        Button(onClick = onStart, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().height(54.dp)) {
            Text(if (hindi) "VR Mode Shuru Karein" else "Start RustyVision XR", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(if (hindi) "Camera Passthrough" else "Camera Passthrough", color = Color.White)
                    Switch(checked = camOn, onCheckedChange = onCam)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(if (hindi) "0.5x Ultra-Wide Lens" else "0.5x Ultra-Wide Lens", color = Color.White)
                    Switch(checked = wide, onCheckedChange = onWide)
                }
                Text("IPD: ${ipd.toInt()} mm", color = Color.White)
                Slider(value = ipd, onValueChange = onIpd, valueRange = 55f..75f)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("9:16", "16:9", "21:9").forEachIndexed { i, t ->
                        FilterChip(selected = orient == i, onClick = { onOrient(i) }, label = { Text(t) })
                    }
                }
                OutlinedButton(onClick = onShizuku, modifier = Modifier.fillMaxWidth()) {
                    Text(if (shizukuOk) "Shizuku Ready ✓" else "Connect Shizuku", color = Color.White)
                }
            }
        }
    }
}
