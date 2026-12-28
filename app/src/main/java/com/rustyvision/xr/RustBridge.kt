package com.rustyvision.xr

object RustBridge {
    init {
        System.loadLibrary("rustyvision_xr_core")
    }

    external fun initEngine()

    external fun updateHandTracking(
        rawX: Float,
        rawY: Float,
        handSize: Float,
        pinchDist: Float,
        dt: Float
    ): Boolean

    external fun setCameraEnabled(enabled: Boolean)
    external fun setWideLens(wide: Boolean)
    external fun setOrientation(mode: Int) // 0 = Portrait, 1 = Landscape, 2 = Ultrawide
}
