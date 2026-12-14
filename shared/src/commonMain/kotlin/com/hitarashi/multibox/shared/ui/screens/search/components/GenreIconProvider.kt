package com.hitarashi.multibox.shared.ui.screens.search.components

import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols

object GenreIconProvider {

    fun getGenreSymbol(genreName: String?): MaterialSymbol {
        val normalized = normalizeGenreName(genreName) ?: return MaterialSymbols.MusicNote
        GENRE_ICON_BY_ALIAS[normalized]?.let { return it }

        for ((alias, symbol) in KEYWORD_CONTAINS_FALLBACKS) {
            if (normalized.contains(alias)) return symbol
        }
        return MaterialSymbols.MusicNote
    }

    private fun normalizeGenreName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val normalized = raw
            .lowercase()
            .replace('&', ' ')
            .replace('/', ' ')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return normalized.takeIf { it.isNotEmpty() }
    }

    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val KEYWORD_CONTAINS_FALLBACKS = listOf(
        "rock" to MaterialSymbols.Bolt,
        "metal" to MaterialSymbols.Whatshot,
        "punk" to MaterialSymbols.Bolt,
        "hip hop" to MaterialSymbols.Mic,
        "rap" to MaterialSymbols.Mic,
        "r b" to MaterialSymbols.SpatialAudio,
        "soul" to MaterialSymbols.SpatialAudio,
        "pop" to MaterialSymbols.Star,
        "indie" to MaterialSymbols.Palette,
        "jazz" to MaterialSymbols.GraphicEq,
        "classical" to MaterialSymbols.Piano,
        "orchestra" to MaterialSymbols.Piano,
        "piano" to MaterialSymbols.Piano,
        "electronic" to MaterialSymbols.Speaker,
        "techno" to MaterialSymbols.Speaker,
        "house" to MaterialSymbols.Speaker,
        "edm" to MaterialSymbols.Speaker,
        "synth" to MaterialSymbols.Piano,
        "folk" to MaterialSymbols.Headphones,
        "acoustic" to MaterialSymbols.Headphones,
        "country" to MaterialSymbols.Explore,
        "blues" to MaterialSymbols.MusicNote,
        "latin" to MaterialSymbols.Celebration,
        "reggae" to MaterialSymbols.Radio,
        "soundtrack" to MaterialSymbols.Movie,
        "score" to MaterialSymbols.Movie,
        "game" to MaterialSymbols.Tv,
        "gaming" to MaterialSymbols.Tv,
        "sleep" to MaterialSymbols.Bedtime,
        "relax" to MaterialSymbols.Bedtime,
        "chill" to MaterialSymbols.NightsStay,
        "ambient" to MaterialSymbols.NightsStay,
        "focus" to MaterialSymbols.Edit,
        "workout" to MaterialSymbols.Whatshot,
        "party" to MaterialSymbols.Celebration,
        "podcast" to MaterialSymbols.Podcasts
    )

    private val GENRE_ICON_BY_ALIAS: Map<String, MaterialSymbol> = buildMap {
        fun putAll(symbol: MaterialSymbol, vararg aliases: String) {
            aliases.forEach { put(it, symbol) }
        }
        putAll(
            MaterialSymbols.Bolt,
            "rock", "alt rock", "alternative", "alternative rock",
            "classic rock", "hard rock", "soft rock",
            "progressive rock", "prog rock", "psychedelic rock",
            "garage rock", "blues rock", "folk rock", "southern rock",
            "post rock", "post-rock", "art rock", "math rock",
            "shoegaze", "britpop", "grunge", "stoner rock",
            "j rock", "k rock"
        )
        putAll(
            MaterialSymbols.Star,
            "pop", "pop rock", "dance pop", "electropop",
            "synthpop", "synth pop", "teen pop", "adult contemporary",
            "indie pop", "alt pop", "alternative pop",
            "dream pop", "hyperpop", "city pop",
            "k pop", "j pop", "c pop"
        )
        putAll(
            MaterialSymbols.Palette,
            "indie", "indie rock", "lo fi", "lofi", "bedroom pop", "chill pop"
        )
        putAll(
            MaterialSymbols.Whatshot,
            "metal", "heavy metal", "thrash metal", "death metal", "black metal",
            "doom metal", "sludge metal", "power metal", "symphonic metal",
            "progressive metal", "industrial metal", "nu metal", "metalcore",
            "deathcore", "hardcore", "post metal", "workout", "gym", "fitness"
        )
        putAll(
            MaterialSymbols.Mic,
            "hip hop", "rap", "trap", "drill", "grime", "boom bap",
            "conscious hip hop", "g funk", "cloud rap", "reggaeton", "latin trap"
        )
        putAll(
            MaterialSymbols.SpatialAudio,
            "rnb", "r b", "soul", "neo soul", "funk", "disco", "motown", "quiet storm"
        )
        putAll(
            MaterialSymbols.Speaker,
            "electronic", "electronica", "edm", "electro",
            "house", "deep house", "tech house", "progressive house",
            "techno", "trance", "psytrance", "dubstep",
            "drum and bass", "dnb", "jungle", "breakbeat", "uk garage", "idm",
            "synthwave", "vaporwave", "retrowave", "downtempo", "trip hop"
        )
        putAll(
            MaterialSymbols.GraphicEq,
            "jazz", "smooth jazz", "bebop", "swing", "big band",
            "cool jazz", "hard bop", "fusion", "acid jazz", "latin jazz"
        )
        putAll(
            MaterialSymbols.Piano,
            "classical", "orchestra", "orchestral", "symphony", "symphonic",
            "piano", "concerto", "sonata", "opera", "baroque", "romantic", "modern classical"
        )
        putAll(MaterialSymbols.Explore, "country", "americana", "bluegrass", "alt country")
        putAll(MaterialSymbols.Headphones, "folk", "acoustic", "singer songwriter", "indie folk", "blues")
        putAll(MaterialSymbols.Radio, "reggae", "ska", "dancehall", "dub")
        putAll(MaterialSymbols.Public, "latin", "latino", "latin pop", "world", "world music", "afrobeats", "afrobeat", "afropop")
        putAll(MaterialSymbols.Schedule, "oldies", "retro", "50s", "60s", "70s", "80s", "90s", "00s", "2000s", "throwback")
        putAll(MaterialSymbols.Movie, "soundtrack", "ost", "score", "film", "movie", "anime soundtrack")
        putAll(MaterialSymbols.Tv, "gaming", "video game music", "vgm", "game soundtrack")
        putAll(MaterialSymbols.Bedtime, "sleep", "relax", "relaxation", "meditation", "calm", "chill", "spa", "ambient", "asmr")
        putAll(MaterialSymbols.Celebration, "party", "club", "dance", "celebration", "salsa", "bachata")
        putAll(MaterialSymbols.Edit, "focus", "study", "productivity")
        putAll(MaterialSymbols.Podcasts, "podcast", "audiobook", "spoken word")
        putAll(MaterialSymbols.Info, "unknown", "none", "n a", "unspecified")
    }
}
