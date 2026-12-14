package com.hitarashi.multibox.data.preferences

enum class CollagePattern(
    val storageKey: String
) {
    COSMIC_SWIRL("cosmic_swirl"),
    HONEYCOMB_GROOVE("honeycomb_groove"),
    VINYL_STACK("vinyl_stack"),
    PIXEL_MOSAIC("pixel_mosaic"),
    STARDUST_SCATTER("stardust_scatter"),
    SOFT_ORBIT("soft_orbit"),
    ARROW_FANFARE("arrow_fanfare"),
    SUNNY_BLOOM("sunny_bloom"),
    PIXEL_COOKIE("pixel_cookie"),
    HEART_GARDEN("heart_garden");

    companion object {
        val default: CollagePattern = COSMIC_SWIRL

        fun fromStorageKey(value: String?): CollagePattern {
            return entries.firstOrNull { it.storageKey == value } ?: default
        }
    }
}
