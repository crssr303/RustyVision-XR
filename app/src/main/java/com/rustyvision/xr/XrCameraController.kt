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
    private var previewSurface: Surface? = null

    val backCameras: List<BackCameraInfo> = detectAllBackCameras()
    var selectedIndex: Int = 0
        private set
    var isCameraOn: Boolean = true
        private set

    fun getCurrentCameraLabel(): String = backCameras.getOrNull(selectedIndex)?.label ?: "1x Main"
    private fun detectAllBackCameras(): List<BackCameraInfo> {
        val foundIds = linkedSetOf<String>()
        for (id in cameraManager.cameraIdList) {
            val chars = cameraManager.getCameraCharacteristics(id)
            if (chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                foundIds.add(id)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    foundIds.addAll(chars.physicalCameraIds)
                }
            }
        }
        val list = foundIds.mapNotNull { id ->
            try {
                val c = cameraManager.getCameraCharacteristics(id)
                if (c.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK) return@mapNotNull null
                val fl = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 4.0f
                val tag = when {
                    fl < 2.6f -> "0.5x Wide"
                    fl < 5.2f -> "1x Main"
                    else -> "2x+ Tele"
                }
                BackCameraInfo(id, "$tag (#$id)", fl)
            } catch (_: Exception) { null }
        }.sortedBy { it.focalLength }
        return list.ifEmpty { listOf(BackCameraInfo("0", "1x Main", 4.0f)) }
    }

    @SuppressLint("MissingPermission")
    fun startCamera(surface: Surface) {
        previewSurface = surface
        if (!isCameraOn) return
        stopCameraInternal()
        val camId = backCameras.getOrNull(selectedIndex)?.id ?: return
        cameraManager.openCamera(camId, object : CameraDevice.StateCallback() {
            override fun onOpened(dev: CameraDevice) {
                cameraDevice = dev
                val req = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }
                dev.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) { captureSession = s; s.setRepeatingRequest(req.build(), null, null) }
                    override fun onConfigureFailed(s: CameraCaptureSession) {}
                }, null)
            }
            override fun onDisconnected(dev: CameraDevice) { dev.close() }
            override fun onError(dev: CameraDevice, err: Int) { dev.close() }
        }, null)
    }

    fun toggleCameraPower(enabled: Boolean) {
        isCameraOn = enabled
        RustBridge.setCameraEnabled(enabled)
        if (enabled) previewSurface?.let { startCamera(it) } else stopCameraInternal()
    }

    fun selectCamera(index: Int) {
        if (backCameras.isEmpty()) return
        selectedIndex = index % backCameras.size
        val isWide = (backCameras[selectedIndex].focalLength < 2.6f)
        RustBridge.setWideLens(isWide)
        if (isCameraOn) previewSurface?.let { startCamera(it) }
    }

    fun cycleNextCamera() = selectCamera(selectedIndex + 1)

    private fun stopCameraInternal() {
        try { captureSession?.close(); cameraDevice?.close() } catch (_: Exception) {}
        captureSession = null; cameraDevice = null
    }
}
