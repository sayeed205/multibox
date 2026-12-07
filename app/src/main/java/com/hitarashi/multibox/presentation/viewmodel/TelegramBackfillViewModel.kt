package com.hitarashi.multibox.presentation.viewmodel

import androidx.lifecycle.ViewModel
import com.hitarashi.multibox.data.telegram.TelegramBackfillProgress
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class TelegramBackfillViewModel @Inject constructor(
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
