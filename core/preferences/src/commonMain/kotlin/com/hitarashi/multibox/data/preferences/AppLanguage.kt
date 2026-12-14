package com.hitarashi.multibox.data.preferences

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    ARABIC("ar"),
    CZECH("cs"),
    GERMAN("de"),
    SPANISH("es"),
    FRENCH("fr"),
    INDONESIAN("in"),
    ITALIAN("it"),
    KOREAN("ko"),
    NORWEGIAN_BOKMAL("nb"),
    RUSSIAN("ru"),
    SLOVAK("sk"),
    TURKISH("tr"),
    ZH_RCN("zh-CN"),
    VIETNAMESE("vi"),
    PORTUGUESE_BR("pt-BR");

    companion object {
        val supportedLanguageTags: Set<String> = entries.map { it.tag }.toSet()

        fun normalize(languageTag: String?): String {
            val normalized = languageTag?.trim() ?: return SYSTEM.tag
            return entries.find { it.tag.equals(normalized, ignoreCase = true) }?.tag ?: SYSTEM.tag
        }
    }
}
