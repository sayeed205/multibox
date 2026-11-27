package com.hitarashi.multibox.presentation.components

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class TelegramCountry(
    val iso: String,
    val name: String,
    val dialCode: String,
    val exampleHint: String
) {
    val flagEmoji: String
        get() = countryFlagEmoji(iso)
}

internal fun countryFlagEmoji(iso: String): String {
    val upper = iso.uppercase(Locale.US)
    if (upper.length != 2 || upper.any { it !in 'A'..'Z' }) return "🌐"
    val base = 0x1F1E6 - 'A'.code
    return buildString {
        append(Character.toChars(base + upper[0].code))
        append(Character.toChars(base + upper[1].code))
    }
}

internal fun detectDefaultTelegramCountry(context: Context): TelegramCountry {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val candidates = listOfNotNull(
        tm?.simCountryIso?.takeIf { it.length == 2 },
        tm?.networkCountryIso?.takeIf { it.length == 2 },
        Locale.getDefault().country.takeIf { it.length == 2 }
    )
    for (iso in candidates) {
        TELEGRAM_COUNTRIES.firstOrNull { it.iso.equals(iso, ignoreCase = true) }?.let { return it }
    }
    return TELEGRAM_COUNTRIES.first { it.iso == "US" }
}

internal fun findCountryByDialCode(dialDigits: String): TelegramCountry? {
    if (dialDigits.isEmpty()) return null
    return TELEGRAM_COUNTRIES.firstOrNull { it.dialCode == dialDigits }
}

internal fun splitE164Phone(
    rawPhone: String,
    fallback: TelegramCountry
): Pair<TelegramCountry, String> {
    val trimmed = rawPhone.trim()
    val digitsOnly = trimmed.filter(Char::isDigit)
    if (!trimmed.startsWith("+") || digitsOnly.isEmpty()) {
        return fallback to digitsOnly
    }
    val match = COUNTRIES_BY_DIAL_LENGTH.firstOrNull { digitsOnly.startsWith(it.dialCode) }
    return if (match != null) {
        match to digitsOnly.removePrefix(match.dialCode)
    } else {
        fallback to digitsOnly
    }
}

internal val TELEGRAM_COUNTRIES: List<TelegramCountry> = listOf(
    TelegramCountry("AF", "Afghanistan", "93", "70 123 4567"),
    TelegramCountry("AL", "Albania", "355", "67 212 3456"),
    TelegramCountry("DZ", "Algeria", "213", "551 23 45 67"),
    TelegramCountry("AR", "Argentina", "54", "11 2345 6789"),
    TelegramCountry("AM", "Armenia", "374", "77 123456"),
    TelegramCountry("AU", "Australia", "61", "412 345 678"),
    TelegramCountry("AT", "Austria", "43", "664 123456"),
    TelegramCountry("AZ", "Azerbaijan", "994", "40 123 45 67"),
    TelegramCountry("BH", "Bahrain", "973", "3600 1234"),
    TelegramCountry("BD", "Bangladesh", "880", "1812 345678"),
    TelegramCountry("BY", "Belarus", "375", "29 491 19 11"),
    TelegramCountry("BE", "Belgium", "32", "470 12 34 56"),
    TelegramCountry("BO", "Bolivia", "591", "71234567"),
    TelegramCountry("BA", "Bosnia & Herzegovina", "387", "61 123 456"),
    TelegramCountry("BR", "Brazil", "55", "11 96123 4567"),
    TelegramCountry("BG", "Bulgaria", "359", "48 123 456"),
    TelegramCountry("KH", "Cambodia", "855", "91 234 567"),
    TelegramCountry("CA", "Canada", "1", "204 234 5678"),
    TelegramCountry("CL", "Chile", "56", "2 2123 4567"),
    TelegramCountry("CN", "China", "86", "131 2345 6789"),
    TelegramCountry("CO", "Colombia", "57", "321 1234567"),
    TelegramCountry("CR", "Costa Rica", "506", "8312 3456"),
    TelegramCountry("HR", "Croatia", "385", "91 234 5678"),
    TelegramCountry("CY", "Cyprus", "357", "96 123456"),
    TelegramCountry("CZ", "Czechia", "420", "601 123 456"),
    TelegramCountry("DK", "Denmark", "45", "32 12 34 56"),
    TelegramCountry("DO", "Dominican Republic", "1", "809 234 5678"),
    TelegramCountry("EC", "Ecuador", "593", "99 123 4567"),
    TelegramCountry("EG", "Egypt", "20", "100 123 4567"),
    TelegramCountry("SV", "El Salvador", "503", "7012 3456"),
    TelegramCountry("EE", "Estonia", "372", "5123 4567"),
    TelegramCountry("ET", "Ethiopia", "251", "91 123 4567"),
    TelegramCountry("FI", "Finland", "358", "41 2345678"),
    TelegramCountry("FR", "France", "33", "6 12 34 56 78"),
    TelegramCountry("GE", "Georgia", "995", "555 12 34 56"),
    TelegramCountry("DE", "Germany", "49", "1512 3456789"),
    TelegramCountry("GH", "Ghana", "233", "23 123 4567"),
    TelegramCountry("GR", "Greece", "30", "691 234 5678"),
    TelegramCountry("GT", "Guatemala", "502", "5123 4567"),
    TelegramCountry("HK", "Hong Kong", "852", "5123 4567"),
    TelegramCountry("HU", "Hungary", "36", "20 123 4567"),
    TelegramCountry("IS", "Iceland", "354", "611 1234"),
    TelegramCountry("IN", "India", "91", "98765 43210"),
    TelegramCountry("ID", "Indonesia", "62", "812 345 678"),
    TelegramCountry("IR", "Iran", "98", "912 345 6789"),
    TelegramCountry("IQ", "Iraq", "964", "791 234 5678"),
    TelegramCountry("IE", "Ireland", "353", "85 012 3456"),
    TelegramCountry("IL", "Israel", "972", "50 234 5678"),
    TelegramCountry("IT", "Italy", "39", "312 345 6789"),
    TelegramCountry("JP", "Japan", "81", "90 1234 5678"),
    TelegramCountry("JO", "Jordan", "962", "7 9012 3456"),
    TelegramCountry("KZ", "Kazakhstan", "7", "771 000 9998"),
    TelegramCountry("KE", "Kenya", "254", "712 123456"),
    TelegramCountry("KW", "Kuwait", "965", "500 12345"),
    TelegramCountry("KG", "Kyrgyzstan", "996", "700 123 456"),
    TelegramCountry("LV", "Latvia", "371", "21 234 567"),
    TelegramCountry("LB", "Lebanon", "961", "71 123 456"),
    TelegramCountry("LT", "Lithuania", "370", "612 34567"),
    TelegramCountry("LU", "Luxembourg", "352", "628 123 456"),
    TelegramCountry("MY", "Malaysia", "60", "12 345 6789"),
    TelegramCountry("MX", "Mexico", "52", "222 123 4567"),
    TelegramCountry("MD", "Moldova", "373", "621 12 345"),
    TelegramCountry("MA", "Morocco", "212", "650 123456"),
    TelegramCountry("MM", "Myanmar", "95", "9 212 3456"),
    TelegramCountry("NP", "Nepal", "977", "984 1234567"),
    TelegramCountry("NL", "Netherlands", "31", "6 12345678"),
    TelegramCountry("NZ", "New Zealand", "64", "21 123 4567"),
    TelegramCountry("NG", "Nigeria", "234", "802 123 4567"),
    TelegramCountry("MK", "North Macedonia", "389", "72 345 678"),
    TelegramCountry("NO", "Norway", "47", "406 12 345"),
    TelegramCountry("OM", "Oman", "968", "9212 3456"),
    TelegramCountry("PK", "Pakistan", "92", "301 2345678"),
    TelegramCountry("PA", "Panama", "507", "6123 4567"),
    TelegramCountry("PY", "Paraguay", "595", "961 456789"),
    TelegramCountry("PE", "Peru", "51", "912 345 678"),
    TelegramCountry("PH", "Philippines", "63", "905 123 4567"),
    TelegramCountry("PL", "Poland", "48", "512 345 678"),
    TelegramCountry("PT", "Portugal", "351", "912 345 678"),
    TelegramCountry("QA", "Qatar", "974", "3312 3456"),
    TelegramCountry("RO", "Romania", "40", "712 034 567"),
    TelegramCountry("RU", "Russia", "7", "912 345 67 89"),
    TelegramCountry("SA", "Saudi Arabia", "966", "51 234 5678"),
    TelegramCountry("RS", "Serbia", "381", "60 1234567"),
    TelegramCountry("SG", "Singapore", "65", "8123 4567"),
    TelegramCountry("SK", "Slovakia", "421", "912 123 456"),
    TelegramCountry("SI", "Slovenia", "386", "31 234 567"),
    TelegramCountry("ZA", "South Africa", "27", "71 123 4567"),
    TelegramCountry("KR", "South Korea", "82", "10 2000 0000"),
    TelegramCountry("ES", "Spain", "34", "612 34 56 78"),
    TelegramCountry("LK", "Sri Lanka", "94", "71 234 5678"),
    TelegramCountry("SE", "Sweden", "46", "70 123 45 67"),
    TelegramCountry("CH", "Switzerland", "41", "78 123 45 67"),
    TelegramCountry("TW", "Taiwan", "886", "912 345 678"),
    TelegramCountry("TZ", "Tanzania", "255", "621 234 567"),
    TelegramCountry("TH", "Thailand", "66", "81 234 5678"),
    TelegramCountry("TN", "Tunisia", "216", "20 123 456"),
    TelegramCountry("TR", "Turkey", "90", "501 234 56 78"),
    TelegramCountry("UA", "Ukraine", "380", "50 123 4567"),
    TelegramCountry("AE", "United Arab Emirates", "971", "50 123 4567"),
    TelegramCountry("GB", "United Kingdom", "44", "7400 123456"),
    TelegramCountry("US", "United States", "1", "201 555 0123"),
    TelegramCountry("UY", "Uruguay", "598", "94 231 234"),
    TelegramCountry("UZ", "Uzbekistan", "998", "91 234 56 78"),
    TelegramCountry("VE", "Venezuela", "58", "412 1234567"),
    TelegramCountry("VN", "Vietnam", "84", "91 234 56 78")
)

private val COUNTRIES_BY_DIAL_LENGTH: List<TelegramCountry> =
    TELEGRAM_COUNTRIES.sortedByDescending { it.dialCode.length }
