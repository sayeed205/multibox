package com.hitarashi.multibox.data.applemusic

import android.content.Context
import android.telephony.TelephonyManager
import com.hitarashi.multibox.core.clients.AppleMusicStorefrontProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves the device's 2-letter Apple Music storefront ISO code using SIM/network telephony info
 * with fallback to the system locale.
 */
@Singleton
class AndroidAppleMusicStorefrontProvider @Inject constructor(
    @ApplicationContext private val context: Context
) : AppleMusicStorefrontProvider {
    override fun detectStorefront(): String? {
        val tm = runCatching {
            context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        }.getOrNull()
        val isoCandidates = listOfNotNull(
            tm?.simCountryIso,
            tm?.networkCountryIso,
            Locale.getDefault().country
        )
        return isoCandidates
            .map { it.trim().lowercase(Locale.ROOT) }
            .firstOrNull { storefrontRegex.matches(it) }
    }

    companion object {
        private val storefrontRegex = Regex("^[a-z]{2}$")
    }
}
