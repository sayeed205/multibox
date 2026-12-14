@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.shared.ui.screens.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import com.hitarashi.multibox.shared.ui.platform.rememberPasteTextAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.presentation.viewmodel.SetupUiState
import com.hitarashi.multibox.shared.ui.components.LottieColorOverride
import com.hitarashi.multibox.shared.ui.components.MultiboxLottieAnimation
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.RoundedStarShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_close
import multibox.shared.generated.resources.setup_telegram_api_hash_label
import multibox.shared.generated.resources.setup_telegram_api_id_label
import multibox.shared.generated.resources.setup_telegram_api_portal_hint
import multibox.shared.generated.resources.setup_telegram_change_phone
import multibox.shared.generated.resources.setup_telegram_choose_country
import multibox.shared.generated.resources.setup_telegram_connected_subtitle
import multibox.shared.generated.resources.setup_telegram_connected_title
import multibox.shared.generated.resources.setup_telegram_country_code_label
import multibox.shared.generated.resources.setup_telegram_country_label
import multibox.shared.generated.resources.setup_telegram_hide_password
import multibox.shared.generated.resources.setup_telegram_initializing
import multibox.shared.generated.resources.setup_telegram_open_portal
import multibox.shared.generated.resources.setup_telegram_password_label
import multibox.shared.generated.resources.setup_telegram_paste_cd
import multibox.shared.generated.resources.setup_telegram_phone_number_label
import multibox.shared.generated.resources.setup_telegram_resend_code
import multibox.shared.generated.resources.setup_telegram_resend_countdown
import multibox.shared.generated.resources.setup_telegram_retry
import multibox.shared.generated.resources.setup_telegram_save_credentials
import multibox.shared.generated.resources.setup_telegram_search_country
import multibox.shared.generated.resources.setup_telegram_send_code
import multibox.shared.generated.resources.setup_telegram_show_password
import multibox.shared.generated.resources.setup_telegram_sign_out
import multibox.shared.generated.resources.setup_telegram_step_api
import multibox.shared.generated.resources.setup_telegram_step_phone
import multibox.shared.generated.resources.setup_telegram_step_verify
import multibox.shared.generated.resources.setup_telegram_subtitle
import multibox.shared.generated.resources.setup_telegram_title
import multibox.shared.generated.resources.setup_telegram_verify_code
import multibox.shared.generated.resources.setup_telegram_verify_password
import org.jetbrains.compose.resources.stringResource

@Composable
fun SetupTelegramAuthPage(
    uiState: SetupUiState,
    defaultCountryIso: String,
    bottomBarPadding: Dp = 128.dp,
    onApiIdChanged: (String) -> Unit,
    onApiHashChanged: (String) -> Unit,
    onSubmitApiCredentials: () -> Unit,
    onPhoneChanged: (String) -> Unit,
    onSubmitPhone: () -> Unit,
    onCodeChanged: (String) -> Unit,
    onSubmitCode: () -> Unit,
    onResendCode: () -> Unit,
    onPasswordChanged: (String) -> Unit,
    onSubmitPassword: () -> Unit,
    onEditPhone: () -> Unit,
    onLogout: () -> Unit,
    onRetryInit: () -> Unit,
    onDismissError: () -> Unit
) {
    val pasteFromClipboard = rememberPasteTextAction()
    val uriHandler = LocalUriHandler.current
    val density = LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val isImeVisible = imeBottom > 0.dp
    val contentBottomPadding = maxOf(bottomBarPadding, imeBottom)

    val visualState = when {
        uiState.telegramEditingPhone &&
            (uiState.telegramAuthState is TelegramAuthState.WaitingForCode ||
                uiState.telegramAuthState is TelegramAuthState.WaitingForPassword) ->
            TelegramAuthState.WaitingForPhoneNumber
        else -> uiState.telegramAuthState
    }

    val showApiKeyStep = !uiState.telegramHasBuildCredentials ||
        visualState is TelegramAuthState.WaitingForApiCredentials

    val activeStepIndex = if (showApiKeyStep) {
        when (visualState) {
            is TelegramAuthState.WaitingForApiCredentials,
            TelegramAuthState.Initializing,
            TelegramAuthState.LoggingOut,
            TelegramAuthState.Closed -> 0
            TelegramAuthState.WaitingForPhoneNumber -> 1
            is TelegramAuthState.WaitingForCode,
            is TelegramAuthState.WaitingForPassword -> 2
            TelegramAuthState.Ready -> 3
        }
    } else {
        when (visualState) {
            is TelegramAuthState.WaitingForApiCredentials,
            TelegramAuthState.Initializing,
            TelegramAuthState.LoggingOut,
            TelegramAuthState.Closed,
            TelegramAuthState.WaitingForPhoneNumber -> 0
            is TelegramAuthState.WaitingForCode,
            is TelegramAuthState.WaitingForPassword -> 1
            TelegramAuthState.Ready -> 2
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(bottom = contentBottomPadding)
    ) {
        val isCompactHeight = maxHeight < 620.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = if (isCompactHeight) 12.dp else 18.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.Start
        ) {
            AnimatedVisibility(
                visible = !isImeVisible && !isCompactHeight,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 148.dp, max = 188.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TelegramStateLottieHero(
                        state = visualState,
                        isBusy = uiState.telegramIsBusy
                    )
                }
            }

            Text(
                text = stringResource(Res.string.setup_telegram_title),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = RoundedSans,
                    fontSize = if (isCompactHeight) 28.sp else 32.sp,
                    lineHeight = 1.12.em
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when (visualState) {
                    is TelegramAuthState.WaitingForCode -> visualState.codeHint
                        ?: stringResource(Res.string.setup_telegram_subtitle)
                    else -> stringResource(Res.string.setup_telegram_subtitle)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            TelegramStepPillRow(
                showApiKeyStep = showApiKeyStep,
                activeStepIndex = activeStepIndex,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (uiState.telegramIsBusy) {
                LinearWavyProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                )
            }

            uiState.telegramInlineError?.let { errorMessage ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Close,
                                contentDescription = stringResource(Res.string.cd_close),
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = visualState,
                transitionSpec = {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
                },
                label = "SetupTelegramAuthStep"
            ) { state ->
                when (state) {
                    TelegramAuthState.Initializing,
                    TelegramAuthState.LoggingOut -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LoadingIndicator()
                                Text(
                                    text = stringResource(Res.string.setup_telegram_initializing),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is TelegramAuthState.WaitingForApiCredentials -> {
                        val canSubmit = !uiState.telegramIsBusy &&
                            uiState.telegramApiIdInput.isNotBlank() &&
                            uiState.telegramApiHashInput.isNotBlank()

                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { uriHandler.openUri("https://my.telegram.org/apps") }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = state.message
                                                    ?: stringResource(Res.string.setup_telegram_api_portal_hint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(Res.string.setup_telegram_open_portal),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    SymbolIcon(
                                                        symbol = MaterialSymbols.Explore,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        size = 14.dp
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = uiState.telegramApiIdInput,
                                        onValueChange = onApiIdChanged,
                                        label = { Text(stringResource(Res.string.setup_telegram_api_id_label)) },
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        trailingIcon = {
                                            IconButton(
                                                onClick = {
                                                    pasteFromClipboard(onApiIdChanged)
                                                },
                                                enabled = !uiState.telegramIsBusy
                                            ) {
                                                SymbolIcon(
                                                    symbol = MaterialSymbols.ContentPaste,
                                                    contentDescription = stringResource(Res.string.setup_telegram_paste_cd)
                                                )
                                            }
                                        },
                                        singleLine = true,
                                        enabled = !uiState.telegramIsBusy,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Next
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = uiState.telegramApiHashInput,
                                        onValueChange = onApiHashChanged,
                                        label = { Text(stringResource(Res.string.setup_telegram_api_hash_label)) },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = {
                                                    pasteFromClipboard(onApiHashChanged)
                                                },
                                                enabled = !uiState.telegramIsBusy
                                            ) {
                                                SymbolIcon(
                                                    symbol = MaterialSymbols.ContentPaste,
                                                    contentDescription = stringResource(Res.string.setup_telegram_paste_cd)
                                                )
                                            }
                                        },
                                        singleLine = true,
                                        enabled = !uiState.telegramIsBusy,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = {
                                            if (canSubmit) onSubmitApiCredentials()
                                        }),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            TelegramPrimaryActionButton(
                                text = stringResource(Res.string.setup_telegram_save_credentials),
                                enabled = canSubmit,
                                onClick = onSubmitApiCredentials
                            )
                        }
                    }

                    TelegramAuthState.WaitingForPhoneNumber -> {
                        TelegramPhoneEntryContent(
                            phoneInput = uiState.telegramPhoneInput,
                            defaultCountryIso = defaultCountryIso,
                            isBusy = uiState.telegramIsBusy,
                            onPhoneChanged = onPhoneChanged,
                            onSubmitPhone = onSubmitPhone
                        )
                    }

                    is TelegramAuthState.WaitingForCode -> {
                        TelegramOtpVerificationContent(
                            codeState = state,
                            codeInput = uiState.telegramCodeInput,
                            inlineError = uiState.telegramInlineError,
                            isBusy = uiState.telegramIsBusy,
                            onCodeChanged = onCodeChanged,
                            onSubmitCode = onSubmitCode,
                            onResendCode = onResendCode,
                            onEditPhone = onEditPhone
                        )
                    }

                    is TelegramAuthState.WaitingForPassword -> {
                        val canSubmit = !uiState.telegramIsBusy && uiState.telegramPasswordInput.isNotBlank()
                        val passwordFieldState = rememberTextFieldState(initialText = uiState.telegramPasswordInput)
                        var passwordVisible by remember { mutableStateOf(false) }

                        LaunchedEffect(passwordFieldState) {
                            snapshotFlow { passwordFieldState.text.toString() }.collectLatest { value ->
                                if (value != uiState.telegramPasswordInput) {
                                    onPasswordChanged(value)
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (state.passwordHint.isNotBlank()) {
                                        Text(
                                            text = "Hint: ${state.passwordHint}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        )
                                    }
                                    OutlinedSecureTextField(
                                        state = passwordFieldState,
                                        label = { Text(stringResource(Res.string.setup_telegram_password_label)) },
                                        leadingIcon = {
                                            SymbolIcon(symbol = MaterialSymbols.Lock, contentDescription = null)
                                        },
                                        trailingIcon = {
                                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                                SymbolIcon(
                                                    symbol = if (passwordVisible) {
                                                        MaterialSymbols.VisibilityOff
                                                    } else {
                                                        MaterialSymbols.Visibility
                                                    },
                                                    contentDescription = stringResource(
                                                        if (passwordVisible) {
                                                            Res.string.setup_telegram_hide_password
                                                        } else {
                                                            Res.string.setup_telegram_show_password
                                                        }
                                                    )
                                                )
                                            }
                                        },
                                        textObfuscationMode = if (passwordVisible) {
                                            TextObfuscationMode.Visible
                                        } else {
                                            TextObfuscationMode.RevealLastTyped
                                        },
                                        enabled = !uiState.telegramIsBusy,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done
                                        ),
                                        onKeyboardAction = {
                                            if (canSubmit) onSubmitPassword()
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    TextButton(
                                        onClick = onEditPhone,
                                        enabled = !uiState.telegramIsBusy,
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text(stringResource(Res.string.setup_telegram_change_phone))
                                    }
                                }
                            }

                            TelegramPrimaryActionButton(
                                text = stringResource(Res.string.setup_telegram_verify_password),
                                enabled = canSubmit,
                                onClick = onSubmitPassword
                            )
                        }
                    }

                    TelegramAuthState.Ready -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        SymbolIcon(
                                            symbol = MaterialSymbols.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            size = 24.dp,
                                            filled = true
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = uiState.telegramUser?.displayName
                                                ?: stringResource(Res.string.setup_telegram_connected_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val subtitle = uiState.telegramUser?.username?.takeIf { it.isNotBlank() }
                                            ?.let { "@$it" }
                                            ?: uiState.telegramUser?.phoneNumber?.takeIf { it.isNotBlank() }
                                            ?: stringResource(Res.string.setup_telegram_connected_subtitle)
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = onLogout,
                                    enabled = !uiState.telegramIsBusy,
                                    shape = CircleShape,
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(stringResource(Res.string.setup_telegram_sign_out))
                                }
                            }
                        }
                    }

                    TelegramAuthState.Closed -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(Res.string.setup_telegram_initializing),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp)
                                )
                            }
                            TelegramPrimaryActionButton(
                                text = stringResource(Res.string.setup_telegram_retry),
                                enabled = !uiState.telegramIsBusy,
                                onClick = onRetryInit
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelegramPhoneEntryContent(
    phoneInput: String,
    defaultCountryIso: String,
    isBusy: Boolean,
    onPhoneChanged: (String) -> Unit,
    onSubmitPhone: () -> Unit
) {
    val detectedCountry = remember(defaultCountryIso) { detectDefaultTelegramCountry(defaultCountryIso) }
    val initialSplit = remember(detectedCountry) {
        splitE164Phone(phoneInput, detectedCountry)
    }
    var selectedCountry by remember { mutableStateOf<TelegramCountry?>(initialSplit.first) }
    var dialCodeDigits by remember { mutableStateOf(initialSplit.first.dialCode) }
    var nationalNumber by remember { mutableStateOf(initialSplit.second) }
    var showCountrySheet by remember { mutableStateOf(false) }

    fun publishCombined(dial: String, national: String) {
        val cleanDial = dial.filter(Char::isDigit)
        val cleanNational = national.filter(Char::isDigit)
        val combined = when {
            cleanDial.isBlank() && cleanNational.isBlank() -> ""
            else -> "+$cleanDial$cleanNational"
        }
        onPhoneChanged(combined)
    }

    LaunchedEffect(detectedCountry) {
        if (phoneInput.isBlank()) {
            selectedCountry = detectedCountry
            dialCodeDigits = detectedCountry.dialCode
            publishCombined(detectedCountry.dialCode, "")
        }
    }

    val canSubmit = !isBusy && dialCodeDigits.isNotBlank() && nationalNumber.length >= 6

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 24.dp,
                    topEnd = 24.dp,
                    bottomStart = 6.dp,
                    bottomEnd = 6.dp
                ),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            topStart = 24.dp,
                            topEnd = 24.dp,
                            bottomStart = 6.dp,
                            bottomEnd = 6.dp
                        )
                    )
                    .clickable(enabled = !isBusy) { showCountrySheet = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = selectedCountry?.flagEmoji ?: "🌐",
                        fontSize = 24.sp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(Res.string.setup_telegram_country_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = selectedCountry?.name ?: stringResource(Res.string.setup_telegram_choose_country),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    SymbolIcon(
                        symbol = MaterialSymbols.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 6.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp
                ),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = dialCodeDigits,
                        onValueChange = { typed ->
                            val clean = typed.filter(Char::isDigit).take(4)
                            dialCodeDigits = clean
                            selectedCountry = findCountryByDialCode(clean)
                            publishCombined(clean, nationalNumber)
                        },
                        label = { Text(stringResource(Res.string.setup_telegram_country_code_label)) },
                        prefix = {
                            Text(
                                text = "+",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        singleLine = true,
                        enabled = !isBusy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.width(96.dp)
                    )

                    OutlinedTextField(
                        value = nationalNumber,
                        onValueChange = { raw ->
                            val trimmed = raw.trim()
                            if (trimmed.startsWith("+")) {
                                val (matched, rest) = splitE164Phone(trimmed, selectedCountry ?: detectedCountry)
                                selectedCountry = matched
                                dialCodeDigits = matched.dialCode
                                nationalNumber = rest.take(15)
                                publishCombined(matched.dialCode, nationalNumber)
                            } else {
                                val clean = trimmed.filter(Char::isDigit).take(15)
                                nationalNumber = clean
                                publishCombined(dialCodeDigits, clean)
                            }
                        },
                        label = { Text(stringResource(Res.string.setup_telegram_phone_number_label)) },
                        placeholder = {
                            Text(selectedCountry?.exampleHint ?: "98765 43210")
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        singleLine = true,
                        enabled = !isBusy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            if (canSubmit) onSubmitPhone()
                        }),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        TelegramPrimaryActionButton(
            text = stringResource(Res.string.setup_telegram_send_code),
            enabled = canSubmit,
            onClick = onSubmitPhone
        )
    }

    if (showCountrySheet) {
        val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
        var searchQuery by remember { mutableStateOf("") }
        val filtered = remember(searchQuery) {
            val q = searchQuery.trim()
            if (q.isEmpty()) TELEGRAM_COUNTRIES
            else TELEGRAM_COUNTRIES.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.dialCode.contains(q.removePrefix("+")) ||
                    it.iso.contains(q, ignoreCase = true)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showCountrySheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(Res.string.setup_telegram_choose_country),
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(Res.string.setup_telegram_search_country)) },
                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Search, contentDescription = null) },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { "${it.iso}-${it.dialCode}" }) { country ->
                        val isSelected = selectedCountry?.iso == country.iso
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    selectedCountry = country
                                    dialCodeDigits = country.dialCode
                                    publishCombined(country.dialCode, nationalNumber)
                                    showCountrySheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(text = country.flagEmoji, fontSize = 22.sp)
                                Text(
                                    text = country.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "+${country.dialCode}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelegramOtpVerificationContent(
    codeState: TelegramAuthState.WaitingForCode,
    codeInput: String,
    inlineError: String?,
    isBusy: Boolean,
    onCodeChanged: (String) -> Unit,
    onSubmitCode: () -> Unit,
    onResendCode: () -> Unit,
    onEditPhone: () -> Unit
) {
    val targetLength = codeState.codeLength.coerceIn(4, 8)
    val digits = codeInput.filter(Char::isDigit).take(targetLength)
    val focusRequester = remember { FocusRequester() }
    var lastAutoSubmittedCode by remember { mutableStateOf<String?>(null) }

    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(inlineError) {
        if (inlineError != null) {
            listOf(-14f, 14f, -10f, 10f, -5f, 5f, 0f).forEach { target ->
                shakeOffset.animateTo(target, tween(durationMillis = 48))
            }
        }
    }

    LaunchedEffect(digits, targetLength, isBusy) {
        if (digits.length == targetLength && !isBusy && digits != lastAutoSubmittedCode) {
            lastAutoSubmittedCode = digits
            onSubmitCode()
        } else if (digits.length < targetLength) {
            lastAutoSubmittedCode = null
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    var secondsLeft by remember(codeState.timeoutSeconds, codeState.deliveryLabel) {
        mutableIntStateOf(codeState.timeoutSeconds.coerceAtLeast(0))
    }
    LaunchedEffect(secondsLeft) {
        if (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "OtpCursor")
    val cursorAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "CursorBlink"
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!codeState.deliveryLabel.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = buildString {
                                append(codeState.deliveryLabel)
                                codeState.phoneNumber?.takeIf { it.isNotBlank() }?.let {
                                    append("  •  ")
                                    append(it)
                                }
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { focusRequester.requestFocus() },
                    contentAlignment = Alignment.Center
                ) {
                    val codeState = rememberTextFieldState(initialText = digits)
                    LaunchedEffect(codeState, targetLength) {
                        snapshotFlow { codeState.text.toString() }.collect { raw ->
                            val clean = raw.filter(Char::isDigit).take(targetLength)
                            if (clean != raw) {
                                codeState.setTextAndPlaceCursorAtEnd(clean)
                            }
                            if (clean != digits) {
                                onCodeChanged(clean)
                            }
                        }
                    }
                    LaunchedEffect(digits) {
                        if (codeState.text.toString() != digits) {
                            codeState.setTextAndPlaceCursorAtEnd(digits)
                        }
                    }
                    BasicTextField(
                        state = codeState,
                        enabled = !isBusy,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        cursorBrush = SolidColor(Color.Transparent),
                        textStyle = MaterialTheme.typography.titleLarge.copy(color = Color.Transparent),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        onKeyboardAction = {
                            if (digits.length >= 4 && !isBusy) onSubmitCode()
                        },
                        modifier = Modifier
                            .size(1.dp)
                            .alpha(0f)
                            .focusRequester(focusRequester)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        for (index in 0 until targetLength) {
                            val char = digits.getOrNull(index)
                            val isCurrentSlot = index == digits.length && !isBusy
                            val isErrorState = inlineError != null

                            val borderColor by animateColorAsState(
                                targetValue = when {
                                    isErrorState -> MaterialTheme.colorScheme.error
                                    char != null || isCurrentSlot -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                },
                                animationSpec = tween(160),
                                label = "OtpBoxBorder"
                            )
                            val boxBg by animateColorAsState(
                                targetValue = when {
                                    isErrorState -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                    char != null -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    isCurrentSlot -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    else -> MaterialTheme.colorScheme.surfaceContainer
                                },
                                animationSpec = tween(160),
                                label = "OtpBoxBg"
                            )
                            val digitScale by animateFloatAsState(
                                targetValue = if (char != null) 1f else 0.72f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                label = "OtpDigitScale"
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = boxBg,
                                border = BorderStroke(
                                    width = if (isCurrentSlot || isErrorState) 2.dp else 1.dp,
                                    color = borderColor
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (char != null) {
                                        Text(
                                            text = char.toString(),
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontFamily = RoundedSans,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.graphicsLayer {
                                                scaleX = digitScale
                                                scaleY = digitScale
                                            }
                                        )
                                    } else if (isCurrentSlot) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.5.dp)
                                                .height(22.dp)
                                                .alpha(cursorAlpha)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (secondsLeft > 0) {
                        val mm = (secondsLeft / 60).toString().padStart(2, '0')
                        val ss = (secondsLeft % 60).toString().padStart(2, '0')
                        Text(
                            text = stringResource(
                                Res.string.setup_telegram_resend_countdown,
                                "$mm:$ss"
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        TextButton(
                            onClick = onResendCode,
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Refresh,
                                contentDescription = null,
                                size = 16.dp,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                            Text(stringResource(Res.string.setup_telegram_resend_code))
                        }
                    }

                    TextButton(
                        onClick = onEditPhone,
                        enabled = !isBusy,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(stringResource(Res.string.setup_telegram_change_phone))
                    }
                }
            }
        }

        TelegramPrimaryActionButton(
            text = stringResource(Res.string.setup_telegram_verify_code),
            enabled = !isBusy && digits.length >= targetLength,
            onClick = onSubmitCode
        )
    }
}

@Composable
private fun TelegramStateLottieHero(
    state: TelegramAuthState,
    isBusy: Boolean
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onPrimaryContainerColor = MaterialTheme.colorScheme.onPrimaryContainer

    AnimatedContent(
        targetState = when (state) {
            is TelegramAuthState.WaitingForApiCredentials,
            TelegramAuthState.Initializing,
            TelegramAuthState.LoggingOut,
            TelegramAuthState.Closed -> 0
            TelegramAuthState.WaitingForPhoneNumber -> 1
            is TelegramAuthState.WaitingForCode -> 2
            is TelegramAuthState.WaitingForPassword -> 3
            TelegramAuthState.Ready -> 4
        },
        transitionSpec = {
            (fadeIn(tween(240)) + scaleIn(initialScale = 0.88f, animationSpec = tween(240))) togetherWith
                (fadeOut(tween(180)) + scaleOut(targetScale = 0.88f, animationSpec = tween(180)))
        },
        label = "TelegramHeroState"
    ) { bucket ->
        when (bucket) {
            0 -> {
                Box(
                    modifier = Modifier.size(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedStarShape(sides = 8, curve = 0.12))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                    )
                    MultiboxLottieAnimation(
                        assetFileName = "setup_tg_plane.json",
                        colorOverrides = listOf(LottieColorOverride("**", onPrimaryContainerColor)),
                        modifier = Modifier.size(if (isBusy) 88.dp else 84.dp)
                    )
                }
            }
            1 -> {
                MultiboxLottieAnimation(
                    assetFileName = "setup_tg_phone.json",
                    contentScale = ContentScale.Fit,
                    colorOverrides = listOf(
                        LottieColorOverride("Bubble", primaryColor),
                        LottieColorOverride("Phone", onSurfaceColor)
                    ),
                    modifier = Modifier.size(144.dp)
                )
            }
            2 -> {
                MultiboxLottieAnimation(
                    assetFileName = "setup_tg_code.json",
                    contentScale = ContentScale.Fit,
                    colorOverrides = listOf(
                        LottieColorOverride("Bubble", primaryColor),
                        LottieColorOverride("Note", primaryColor),
                        LottieColorOverride("Phone", onSurfaceColor)
                    ),
                    modifier = Modifier.size(148.dp)
                )
            }
            3 -> {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    MultiboxLottieAnimation(
                        assetFileName = "setup_tg_password.json",
                        colorOverrides = listOf(LottieColorOverride("**", primaryColor)),
                        modifier = Modifier.size(84.dp)
                    )
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(RoundedStarShape(sides = 8, curve = 0.12))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        size = 48.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun TelegramStepPillRow(
    showApiKeyStep: Boolean,
    activeStepIndex: Int,
    modifier: Modifier = Modifier
) {
    val steps = if (showApiKeyStep) {
        listOf(
            stringResource(Res.string.setup_telegram_step_api),
            stringResource(Res.string.setup_telegram_step_phone),
            stringResource(Res.string.setup_telegram_step_verify)
        )
    } else {
        listOf(
            stringResource(Res.string.setup_telegram_step_phone),
            stringResource(Res.string.setup_telegram_step_verify)
        )
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        steps.forEachIndexed { index, label ->
            val isCompleted = index < activeStepIndex
            val isActive = index == activeStepIndex
            val containerColor by animateColorAsState(
                targetValue = when {
                    isCompleted -> MaterialTheme.colorScheme.primary
                    isActive -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = tween(220),
                label = "StepPillBg"
            )
            val textColor by animateColorAsState(
                targetValue = when {
                    isCompleted -> MaterialTheme.colorScheme.onPrimary
                    isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(220),
                label = "StepPillFg"
            )

            Surface(
                shape = CircleShape,
                color = containerColor,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isCompleted) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Check,
                            contentDescription = null,
                            tint = textColor,
                            size = 14.dp,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    } else {
                        Text(
                            text = "${index + 1}.",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isActive || isCompleted) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TelegramPrimaryActionButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
