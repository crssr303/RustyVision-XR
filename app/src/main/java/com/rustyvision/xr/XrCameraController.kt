package com.rustyvision.xr

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.*
import android.view.Surface

class XrCameraController(private val context: Context) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewSurface: Surface? = null

    var isCameraOn: Boolean = true
        private set
    var isWideLens: Boolean = true
        private set

    fun findBackCameraId(preferWide: Boolean): String? {
        var mainId: String? = null
        var wideId: String? = null
        var minFocalLength = Float.MAX_VALUE

        for (id in cameraManager.cameraIdList) {
            val chars = cameraManager.getCameraCharacteristics(id)
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing != CameraCharacteristics.LENS_FACING_BACK) continue

            val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val fl = focalLengths?.firstOrNull() ?: 4.0f

            if (mainId == null) mainId = id
            if (fl < minFocalLength) {
                minFocalLength = fl
                wideId = id
            }
        }
        return if (preferWide && wideId != null) wideId else mainId
    }

    @SuppressLint("MissingPermission")
    fun startCamera(surface: Surface) {
        previewSurface = surface
        if (!isCameraOn) return
        stopCameraInternal()

        val camId = findBackCameraId(isWideLens) ?: return
        cameraManager.openCamera(camId, object : CameraDevice.StateCallback() {
            override fun onOpened(device: CameraDevice) {
                cameraDevice = device
                val req = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(surface)
                    set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                }
                device.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        session.setRepeatingRequest(req.build(), null, null)
                    }
                    override fun onConfigureFailed(session: CameraCaptureSession) {}
                }, null)
            }
            override fun onDisconnected(device: CameraDevice) { device.close() }
            override fun onError(device: CameraDevice, error: Int) { device.close() }
        }, null)
    }

    fun toggleCameraPower(enabled: Boolean) {
        isCameraOn = enabled
        RustBridge.setCameraEnabled(enabled)
        if (enabled) {
            previewSurface?.let { startCamera(it) }
        } else {
            stopCameraInternal()
        }
    }

    fun switchLens(wide: Boolean) {
        isWideLens = wide
        RustBridge.setWideLens(wide)
        if (isCameraOn) {
            previewSurface?.let { startCamera(it) }
        }
    }

    private fun stopCameraInternal() {
        try {
            captureSession?.close()
            cameraDevice?.close()
        } catch (_: Exception) {}
        captureSession = null
        cameraDevice = null
    }
}
