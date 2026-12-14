package com.hitarashi.multibox.data.model

import android.os.Build

fun AudioOutputMode.Companion.isBitPerfectUsbAvailable(
    pcmFloatSupported: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT
): Boolean = isBitPerfectUsbAvailable(sdkInt = sdkInt, pcmFloatSupported = pcmFloatSupported)
