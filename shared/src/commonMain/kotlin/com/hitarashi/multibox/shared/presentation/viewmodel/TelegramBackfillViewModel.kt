package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import com.hitarashi.multibox.data.telegram.TelegramBackfillProgress
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillCoordinator
import kotlinx.coroutines.flow.StateFlow

open class TelegramBackfillViewModel(
    private val backfillCoordinator: TelegramCatalogBackfillCoordinator
) : ViewModel() {

    val progress: StateFlow<TelegramBackfillProgress> = backfillCoordinator.progress

    fun togglePauseResume() {
        val current = progress.value
        if (current.isPaused) {
            backfillCoordinator.resume()
        } else {
            backfillCoordinator.pause()
        }
    }

    fun resume() {
        backfillCoordinator.resume()
    }
}
