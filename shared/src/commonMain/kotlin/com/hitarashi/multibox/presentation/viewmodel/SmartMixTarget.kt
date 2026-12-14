package com.hitarashi.multibox.presentation.viewmodel

/** Where the Smart Mix composer was opened from, which decides its primary action. */
enum class SmartMixTarget {
    /** Library: the preview can be played or saved as a playlist. */
    Library,
    /** Daily Mix: the preview can replace today's Daily Mix (with undo) or be saved. */
    DailyMix,
}
