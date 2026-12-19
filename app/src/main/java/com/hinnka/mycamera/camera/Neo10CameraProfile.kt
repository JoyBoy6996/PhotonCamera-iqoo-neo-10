package com.hinnka.mycamera.camera

import android.os.Build

/** Hardware defaults verified on the Indian iQOO Neo 10 (I2405), not other Neo 10 variants. */
internal object Neo10CameraProfile {
    val matchesDevice: Boolean
        get() = Build.MANUFACTURER.trim().equals("vivo", ignoreCase = true) &&
            Build.MODEL.trim().equals("I2405", ignoreCase = true)

    // The lab verified these two tags as int[] on the direct main camera only.
    // This does not imply that either tag enables full resolution or sensor zoom.
    fun usesIntArray(lensId: String, key: VendorCaptureKey): Boolean =
        matchesDevice && lensId == "0" &&
            (key == VendorCaptureKey.INSENSOR_ZOOM || key == VendorCaptureKey.VIVO_FORCE_SENSOR_MODE)
}
