package com.hitarashi.multibox.presentation.components

import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.TelegramBotBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BotHandshakeStep(val title: String, val subtitle: String) {
    CONTACTING("Contacting your bot", "Sending /connect to fetch assigned channels"),
    JOINING("Joining private channels", "Sending request links & awaiting auto-approval"),
    ORGANIZING("Organizing in Telegram", "Creating \"Multibox\" folder and muting channel alerts"),
    CLEANING("Finishing setup", "Cleaning up invite trace & starting catalog sync")
}

data class TelegramBotSetupUiState(
    val binding: TelegramBotBinding? = null,
    val knownBots: List<TelegramBotSummary> = emptyList(),
    val searchQuery: String = "",
    val isLoadingBots: Boolean = false,
    val isConnecting: Boolean = false,
    val isSwitchingBot: Boolean = false,
    val activeBot: TelegramBotSummary? = null,
    val currentStep: BotHandshakeStep? = null,
    val lastConnectedOutcome: BotHandshakeOutcome.Connected? = null,
    val unauthorizedFeedback: BotHandshakeOutcome.Unauthorized? = null,
    val inlineMessage: String? = null
) {
    val isConfigured: Boolean
        get() = binding != null && binding.channels.isNotEmpty()
}

/**
 * Shared coordinator for discovering bots, searching by `@username`, running the automated
 * `/connect -> join -> mute -> "Multibox" folder -> scrub` handshake, and switching/disconnecting bots.
 */
class TelegramBotSetupStateHolder(
    private val appleCatalogRepository: AppleCatalogRepository,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(TelegramBotSetupUiState())
    val state: StateFlow<TelegramBotSetupUiState> = _state.asStateFlow()

    private var connectJob: Job? = null

    init {
        scope.launch {
            appleCatalogRepository.observeBotBinding().collect { binding ->
                _state.update {
                    it.copy(
                        binding = binding,
                        isSwitchingBot = if (binding == null) false else it.isSwitchingBot
                    )
                }
            }
        }
    }

    fun loadKnownBots() {
        if (_state.value.isLoadingBots) return
        scope.launch {
            _state.update { it.copy(isLoadingBots = true) }
            appleCatalogRepository.listKnownBots(limit = 60).fold(
                onSuccess = { bots ->
                    _state.update { it.copy(isLoadingBots = false, knownBots = bots) }
                },
                onFailure = {
                    _state.update { it.copy(isLoadingBots = false) }
                }
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _state.update {
            it.copy(
                searchQuery = query,
                inlineMessage = null,
                unauthorizedFeedback = null
            )
        }
    }

    fun startSwitchBot() {
        _state.update {
            it.copy(
                isSwitchingBot = true,
                inlineMessage = null,
                unauthorizedFeedback = null
            )
        }
        loadKnownBots()
    }

    fun cancelSwitchBot() {
        _state.update {
            it.copy(
                isSwitchingBot = false,
                inlineMessage = null,
                unauthorizedFeedback = null
            )
        }
    }

    fun disconnectBot() {
        connectJob?.cancel()
        scope.launch {
            appleCatalogRepository.clearBotBinding()
            _state.update {
                it.copy(
                    binding = null,
                    isConnecting = false,
                    isSwitchingBot = false,
                    activeBot = null,
                    currentStep = null,
                    lastConnectedOutcome = null,
                    unauthorizedFeedback = null,
                    inlineMessage = null
                )
            }
            loadKnownBots()
        }
    }

    fun clearFeedback() {
        _state.update {
            it.copy(inlineMessage = null, unauthorizedFeedback = null)
        }
    }

    fun searchAndConnectBot() {
        val raw = _state.value.searchQuery.trim()
        if (raw.isEmpty()) {
            _state.update { it.copy(inlineMessage = "Enter a bot @username first.") }
            return
        }
        if (_state.value.isConnecting) return

        connectJob?.cancel()
        connectJob = scope.launch {
            _state.update {
                it.copy(
                    isConnecting = true,
                    currentStep = BotHandshakeStep.CONTACTING,
                    inlineMessage = null,
                    unauthorizedFeedback = null
                )
            }
            val found = appleCatalogRepository.searchBotByUsername(raw)
            found.fold(
                onSuccess = { bot -> executeConnect(bot) },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isConnecting = false,
                            currentStep = null,
                            inlineMessage = err.localizedMessage ?: "Bot @$raw not found."
                        )
                    }
                }
            )
        }
    }

    fun connectBot(bot: TelegramBotSummary) {
        if (_state.value.isConnecting) return
        connectJob?.cancel()
        connectJob = scope.launch {
            executeConnect(bot)
        }
    }

    fun retryLastBot() {
        val target = _state.value.unauthorizedFeedback?.bot
            ?: _state.value.activeBot
            ?: _state.value.binding?.bot
            ?: return
        connectBot(target)
    }

    private suspend fun executeConnect(bot: TelegramBotSummary) {
        _state.update {
            it.copy(
                isConnecting = true,
                activeBot = bot,
                currentStep = BotHandshakeStep.CONTACTING,
                inlineMessage = null,
                unauthorizedFeedback = null
            )
        }

        val stepTicker = scope.launch {
            val steps = listOf(
                BotHandshakeStep.JOINING,
                BotHandshakeStep.ORGANIZING,
                BotHandshakeStep.CLEANING
            )
            for (step in steps) {
                delay(750L)
                _state.update { s -> if (s.isConnecting) s.copy(currentStep = step) else s }
            }
        }

        val outcomeResult = appleCatalogRepository.connectAndConfigureBot(bot)
        stepTicker.cancel()

        outcomeResult.fold(
            onSuccess = { outcome ->
                when (outcome) {
                    is BotHandshakeOutcome.Connected -> {
                        _state.update {
                            it.copy(
                                isConnecting = false,
                                isSwitchingBot = false,
                                currentStep = null,
                                lastConnectedOutcome = outcome,
                                unauthorizedFeedback = null,
                                inlineMessage = outcome.folderWarning?.let { w ->
                                    "Connected channels (Telegram folder notice: $w)"
                                }
                            )
                        }
                    }
                    is BotHandshakeOutcome.Unauthorized -> {
                        _state.update {
                            it.copy(
                                isConnecting = false,
                                currentStep = null,
                                unauthorizedFeedback = outcome
                            )
                        }
                    }
                    is BotHandshakeOutcome.EmptyChannels -> {
                        _state.update {
                            it.copy(
                                isConnecting = false,
                                currentStep = null,
                                inlineMessage = "No channels are configured in this bot yet. Ask the admin to /addchannel."
                            )
                        }
                    }
                    is BotHandshakeOutcome.TimedOut -> {
                        _state.update {
                            it.copy(
                                isConnecting = false,
                                currentStep = null,
                                inlineMessage = outcome.message
                            )
                        }
                    }
                }
            },
            onFailure = { err ->
                _state.update {
                    it.copy(
                        isConnecting = false,
                        currentStep = null,
                        inlineMessage = err.localizedMessage ?: "Unable to connect bot."
                    )
                }
            }
        )
    }
}
