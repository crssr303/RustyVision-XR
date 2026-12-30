package com.rustyvision.xr

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.*
import android.os.Build
import android.view.Surface

data class BackCameraInfo(val id: String, val label: String, val focalLength: Float)

class XrCameraController(private val context: Context) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var activeSurface: Surface? = null

    val backCameras: List<BackCameraInfo> = detectAllBackCameras()
    var selectedIndex: Int = 0
        private set
    var isCameraOn: Boolean = true
        private set

    fun getCurrentCameraLabel(): String = backCameras.getOrNull(selectedIndex)?.label ?: "0.5x Wide"
    private fun detectAllBackCameras(): List<BackCameraInfo> {
        val foundIds = linkedSetOf<String>()
        cameraManager.cameraIdList.forEach { id ->
            foundIds.add(id)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try { foundIds.addAll(cameraManager.getCameraCharacteristics(id).physicalCameraIds) } catch (_: Exception) {}
            }
        }
        // Probe hidden Samsung Telephoto/Macro IDs (3, 4, 5, 50, 52)
        listOf("2", "3", "4", "5", "50", "52").forEach { foundIds.add(it) }

        val list = foundIds.mapNotNull { id ->
            try {
                val c = cameraManager.getCameraCharacteristics(id)
                if (c.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK) return@mapNotNull null
                val fl = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return@mapNotNull null
                val tag = when {
                    fl < 2.6f -> "0.5x Wide"
                    fl < 5.0f -> "1x Main"
                    else -> "2x+ Tele"
                }
                BackCameraInfo(id, "$tag (#$id)", fl)
            } catch (_: Exception) { null }
        }.distinctBy { "${it.label.substringBefore(" ")}_${it.focalLength}" }.sortedBy { it.focalLength }

        return list.ifEmpty { listOf(BackCameraInfo("2", "0.5x Wide (#2)", 1.8f)) }
    }

    @SuppressLint("MissingPermission")
    fun startCamera(surface: Surface) {
        if (!surface.isValid) return
        activeSurface = surface
        if (!isCameraOn) return
        stopCameraInternal()
        val camId = backCameras.getOrNull(selectedIndex)?.id ?: return
        try {
            cameraManager.openCamera(camId, object : CameraDevice.StateCallback() {
                override fun onOpened(dev: CameraDevice) {
                    if (!surface.isValid) { dev.close(); return }
                    cameraDevice = dev
                    try {
                        val req = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }
                        dev.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(s: CameraCaptureSession) {
                                captureSession = s
                                try { s.setRepeatingRequest(req.build(), null, null) } catch (_: Exception) {}
                            }
                            override fun onConfigureFailed(s: CameraCaptureSession) {}
                        }, null)
                    } catch (_: Exception) { dev.close() }
                }
                override fun onDisconnected(dev: CameraDevice) { dev.close() }
                override fun onError(dev: CameraDevice, err: Int) { dev.close() }
            }, null)
        } catch (_: Exception) {}
    }

    fun toggleCameraPower(enabled: Boolean) {
        isCameraOn = enabled
        RustBridge.setCameraEnabled(enabled)
        if (enabled) activeSurface?.let { if (it.isValid) startCamera(it) } else stopCameraInternal()
    }

    fun selectCamera(index: Int) {
        if (backCameras.isEmpty()) return
        selectedIndex = index % backCameras.size
        RustBridge.setWideLens(backCameras[selectedIndex].focalLength < 2.6f)
        if (isCameraOn) activeSurface?.let { if (it.isValid) startCamera(it) }
    }

    fun cycleNextCamera() = selectCamera(selectedIndex + 1)

    fun stopCameraInternal() {
        try { captureSession?.close() } catch (_: Exception) {}
        try { cameraDevice?.close() } catch (_: Exception) {}
        captureSession = null; cameraDevice = null
    }
}
