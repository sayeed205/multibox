package com.hitarashi.multibox.data.service

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver
import timber.log.Timber

class MultiboxMediaButtonReceiver : MediaButtonReceiver() {

    @OptIn(UnstableApi::class)
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MEDIA_BUTTON) {
            super.onReceive(context, intent)
            return
        }

        MusicService.markPendingTemporaryForegroundStart()
        try {
            super.onReceive(context, intent)
        } catch (e: IllegalStateException) {
            MusicService.unmarkPendingTemporaryForegroundStart()
            Timber.tag(TAG).w(e, "Media button start denied while app cached")
        } catch (throwable: Throwable) {
            MusicService.unmarkPendingTemporaryForegroundStart()
            Timber.tag(TAG).w(throwable, "Media button dispatch failed before MusicService start")
            throw throwable
        }
    }

    companion object {
        private const val TAG = "MediaButtonReceiver"
    }
}
