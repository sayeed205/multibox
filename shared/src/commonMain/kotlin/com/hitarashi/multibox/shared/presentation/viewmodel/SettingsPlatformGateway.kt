package com.hitarashi.multibox.shared.presentation.viewmodel

import com.hitarashi.multibox.data.preferences.AlbumArtPaletteStyle
import com.hitarashi.multibox.data.preferences.AppLanguage
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair

interface SettingsPlatformGateway {
    val pcmFloatOutputSupported: Boolean
    val bitPerfectUsbOutputSupported: Boolean
    fun currentLanguageTag(): String
    fun applyLanguage(normalizedTag: String)
    suspend fun getPreviewColorScheme(
        albumArtUri: String,
        paletteStyle: AlbumArtPaletteStyle,
        colorAccuracyLevel: Int
    ): ColorSchemePair?
    suspend fun setFolderArtworkEnabled(enabled: Boolean)
    fun updateAlbumArtCacheLimitMb(limitMb: Int)
    fun testCrashMessage(): String
}

object DefaultSettingsPlatformGateway : SettingsPlatformGateway {
    private var currentTag: String = AppLanguage.SYSTEM.tag
    override val pcmFloatOutputSupported: Boolean = false
    override val bitPerfectUsbOutputSupported: Boolean = false
    override fun currentLanguageTag(): String = currentTag
    override fun applyLanguage(normalizedTag: String) {
        currentTag = normalizedTag
    }

    override suspend fun getPreviewColorScheme(
        albumArtUri: String,
        paletteStyle: AlbumArtPaletteStyle,
        colorAccuracyLevel: Int
    ): ColorSchemePair? = null

    override suspend fun setFolderArtworkEnabled(enabled: Boolean) = Unit
    override fun updateAlbumArtCacheLimitMb(limitMb: Int) = Unit
    override fun testCrashMessage(): String = "Test crash triggered from Developer Options"
}
