package com.hitarashi.multibox.utils

import android.os.SystemClock

actual fun platformElapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
