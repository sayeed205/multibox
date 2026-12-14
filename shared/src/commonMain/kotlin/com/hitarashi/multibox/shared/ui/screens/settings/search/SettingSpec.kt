package com.hitarashi.multibox.shared.ui.screens.settings.search

import com.hitarashi.multibox.presentation.viewmodel.SettingsUiState
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsViewModel
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import com.hitarashi.multibox.shared.ui.screens.settings.SettingsCategory
import org.jetbrains.compose.resources.StringResource

enum class SettingType {
    SWITCH,
    NAVIGABLE_CARD,
    ACTION
}

data class SettingSpec(
    val id: String,
    val itemKey: String = "setting_$id",
    val titleRes: StringResource? = null,
    val titleStatic: String? = null,
    val subtitleRes: StringResource? = null,
    val subtitleStatic: String? = null,
    val category: SettingsCategory,
    val createNavigationKey: (highlightKey: String) -> MultiboxNavKey,
    val type: SettingType,
    val keywordsRes: List<StringResource> = emptyList(),
    val keywordsStatic: List<String> = emptyList(),
    val getValue: ((SettingsUiState) -> Boolean)? = null,
    val onToggle: ((SettingsViewModel, Boolean) -> Unit)? = null,
    val onAction: (((MultiboxNavKey) -> Unit) -> Unit)? = null
) {
    fun resolveNavKey(): MultiboxNavKey = createNavigationKey(itemKey)
}

data class ResolvedSettingSpec(
    val spec: SettingSpec,
    val title: String,
    val subtitle: String?,
    val categoryTitle: String,
    val keywords: List<String>
)

data class SearchResultItem(
    val spec: SettingSpec,
    val score: Float,
    val matchedTitle: String,
    val matchedSubtitle: String?
)

data class SearchResultSection(
    val titleRes: StringResource,
    val items: List<SearchResultItem>
)
