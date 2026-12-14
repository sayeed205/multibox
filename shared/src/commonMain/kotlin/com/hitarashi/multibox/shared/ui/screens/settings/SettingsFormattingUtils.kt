package com.hitarashi.multibox.shared.ui.screens.settings

import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import kotlin.math.roundToInt
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

internal fun formatShortFileSizeKmp(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${kb.roundToInt()} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${formatOneDecimal(mb)} MB"
    val gb = mb / 1024.0
    return "${formatOneDecimal(gb)} GB"
}

private fun formatOneDecimal(value: Double): String {
    val tenths = (value * 10.0).roundToInt()
    val whole = tenths / 10
    val frac = tenths % 10
    return "$whole.$frac"
}

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun formatShortDateTimeKmp(epochMs: Long, includeYear: Boolean = false): String {
    if (epochMs <= 0L) return ""
    val ldt = kotlin.time.Instant.fromEpochMilliseconds(epochMs)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    val monthNames = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val month = monthNames.getOrElse(ldt.month.number - 1) { "Jan" }
    val minuteStr = ldt.minute.toString().padStart(2, '0')
    val hourStr = ldt.hour.toString().padStart(2, '0')
    return if (includeYear) {
        val amPm = if (ldt.hour >= 12) "PM" else "AM"
        val hour12 = when {
            ldt.hour == 0 -> 12
            ldt.hour > 12 -> ldt.hour - 12
            else -> ldt.hour
        }
        "$month ${ldt.day}, ${ldt.year} at $hour12:$minuteStr $amPm"
    } else {
        "$month ${ldt.day}, $hourStr:$minuteStr"
    }
}

internal fun mapIconNameToMaterialSymbol(iconName: String): MaterialSymbol = when (iconName) {
    "AccountCircle" -> MaterialSymbols.AccountCircle
    "Add" -> MaterialSymbols.Add
    "Analytics", "Assessment" -> MaterialSymbols.Analytics
    "ArrowBack" -> MaterialSymbols.ArrowBack
    "ArrowForward" -> MaterialSymbols.ArrowForward
    "Article" -> MaterialSymbols.Book
    "AutoAwesome" -> MaterialSymbols.AutoAwesome
    "AutoStories" -> MaterialSymbols.AutoStories
    "Balance" -> MaterialSymbols.Balance
    "BarChart" -> MaterialSymbols.BarChart
    "Bluetooth" -> MaterialSymbols.Bluetooth
    "BlurOn" -> MaterialSymbols.BlurOn
    "Book" -> MaterialSymbols.Book
    "Bookmark" -> MaterialSymbols.Bookmark
    "BrokenImage" -> MaterialSymbols.Image
    "BugReport" -> MaterialSymbols.BugReport
    "CalendarToday" -> MaterialSymbols.CalendarToday
    "Category" -> MaterialSymbols.Category
    "Celebration" -> MaterialSymbols.Celebration
    "Check" -> MaterialSymbols.Check
    "CheckCircle" -> MaterialSymbols.CheckCircle
    "ChevronRight" -> MaterialSymbols.ChevronRight
    "ClearAll" -> MaterialSymbols.ClearAll
    "Close" -> MaterialSymbols.Close
    "Cloud" -> MaterialSymbols.Cloud
    "CloudDone", "DownloadDone" -> MaterialSymbols.DownloadDone
    "CloudDownload" -> MaterialSymbols.CloudDownload
    "CloudQueue" -> MaterialSymbols.CloudQueue
    "CloudSync" -> MaterialSymbols.CloudSync
    "Code" -> MaterialSymbols.Code
    "ContentCopy" -> MaterialSymbols.ContentCopy
    "Contrast" -> MaterialSymbols.Contrast
    "DarkMode" -> MaterialSymbols.DarkMode
    "Dataset" -> MaterialSymbols.Dataset
    "Delete" -> MaterialSymbols.Delete
    "DeleteForever" -> MaterialSymbols.DeleteForever
    "DeleteOutline" -> MaterialSymbols.DeleteOutline
    "DeleteSweep" -> MaterialSymbols.DeleteSweep
    "Deselect" -> MaterialSymbols.Deselect
    "DeveloperBoard" -> MaterialSymbols.DeveloperBoard
    "DeveloperMode" -> MaterialSymbols.DeveloperMode
    "Devices" -> MaterialSymbols.Devices
    "Done" -> MaterialSymbols.Done
    "Download" -> MaterialSymbols.Download
    "DownloadForOffline" -> MaterialSymbols.DownloadForOffline
    "Edit" -> MaterialSymbols.Edit
    "Equalizer" -> MaterialSymbols.Equalizer
    "ErrorOutline" -> MaterialSymbols.ErrorOutline
    "ExpandLess" -> MaterialSymbols.ExpandLess
    "ExpandMore" -> MaterialSymbols.ExpandMore
    "Explore" -> MaterialSymbols.Explore
    "Favorite" -> MaterialSymbols.Favorite
    "Folder" -> MaterialSymbols.Folder
    "FolderOff" -> MaterialSymbols.FolderOff
    "FontDownload" -> MaterialSymbols.FontDownload
    "FormatAlignCenter" -> MaterialSymbols.FormatAlignCenter
    "FormatSize" -> MaterialSymbols.FormatSize
    "Gavel" -> MaterialSymbols.Gavel
    "GraphicEq" -> MaterialSymbols.GraphicEq
    "GridView" -> MaterialSymbols.GridView
    "Groups" -> MaterialSymbols.Groups
    "Headphones" -> MaterialSymbols.Headphones
    "Highlight" -> MaterialSymbols.Highlight
    "HighQuality" -> MaterialSymbols.HighQuality
    "History" -> MaterialSymbols.History
    "Home" -> MaterialSymbols.Home
    "Info" -> MaterialSymbols.Info
    "InstantMix" -> MaterialSymbols.AutoFixHigh
    "KeyboardArrowDown" -> MaterialSymbols.KeyboardArrowDown
    "KeyboardArrowUp" -> MaterialSymbols.KeyboardArrowUp
    "Language" -> MaterialSymbols.Language
    "LibraryAdd" -> MaterialSymbols.LibraryAdd
    "LibraryMusic" -> MaterialSymbols.LibraryMusic
    "LightMode" -> MaterialSymbols.LightMode
    "LinearScale" -> MaterialSymbols.Tune
    "LinkOff" -> MaterialSymbols.LinkOff
    "Lock" -> MaterialSymbols.Lock
    "LockOpen" -> MaterialSymbols.LockOpen
    "Logout" -> MaterialSymbols.PowerSettingsNew
    "Lyrics" -> MaterialSymbols.Lyrics
    "Memory" -> MaterialSymbols.Memory
    "MenuBook" -> MaterialSymbols.MenuBook
    "MoreVert" -> MaterialSymbols.MoreVert
    "Movie" -> MaterialSymbols.Movie
    "MusicNote" -> MaterialSymbols.MusicNote
    "NewReleases" -> MaterialSymbols.NewReleases
    "NightsStay" -> MaterialSymbols.NightsStay
    "NotificationsOff" -> MaterialSymbols.NotificationsOff
    "OfflinePin" -> MaterialSymbols.OfflinePin
    "OpenInNew" -> MaterialSymbols.OpenInNew
    "Palette" -> MaterialSymbols.Palette
    "Pause" -> MaterialSymbols.Pause
    "Person" -> MaterialSymbols.Person
    "PhoneAndroid" -> MaterialSymbols.PhoneAndroid
    "PhotoLibrary" -> MaterialSymbols.PhotoLibrary
    "PlayArrow" -> MaterialSymbols.PlayArrow
    "PlaylistAdd" -> MaterialSymbols.PlaylistAdd
    "PowerSettingsNew" -> MaterialSymbols.PowerSettingsNew
    "Public" -> MaterialSymbols.Public
    "QueueMusic" -> MaterialSymbols.QueueMusic
    "Refresh" -> MaterialSymbols.Refresh
    "RestartAlt" -> MaterialSymbols.RestartAlt
    "RoundedCorner" -> MaterialSymbols.RoundedCorner
    "Save" -> MaterialSymbols.Save
    "Schedule" -> MaterialSymbols.Schedule
    "Science" -> MaterialSymbols.Science
    "Search" -> MaterialSymbols.Search
    "SearchOff" -> MaterialSymbols.SearchOff
    "SelectAll" -> MaterialSymbols.SelectAll
    "Settings" -> MaterialSymbols.Settings
    "Share" -> MaterialSymbols.Share
    "Shield" -> MaterialSymbols.Shield
    "ShowChart" -> MaterialSymbols.ShowChart
    "Shuffle" -> MaterialSymbols.Shuffle
    "SkipNext" -> MaterialSymbols.SkipNext
    "SkipPrevious" -> MaterialSymbols.SkipPrevious
    "SmartToy" -> MaterialSymbols.SmartToy
    "Sort" -> MaterialSymbols.Sort
    "SortByAlpha" -> MaterialSymbols.SortByAlpha
    "Speaker" -> MaterialSymbols.Speaker
    "Speed" -> MaterialSymbols.Speed
    "Star" -> MaterialSymbols.Star
    "Storage" -> MaterialSymbols.Storage
    "Style" -> MaterialSymbols.Style
    "Subtitles" -> MaterialSymbols.Subtitles
    "SurroundSound" -> MaterialSymbols.SurroundSound
    "SwapHoriz" -> MaterialSymbols.SwapHoriz
    "Sync" -> MaterialSymbols.Sync
    "SystemUpdate" -> MaterialSymbols.SystemUpdate
    "Translate" -> MaterialSymbols.Translate
    "Tune" -> MaterialSymbols.Tune
    "Tv" -> MaterialSymbols.Tv
    "UploadFile" -> MaterialSymbols.UploadFile
    "Usb" -> MaterialSymbols.Usb
    "ViewAgenda" -> MaterialSymbols.ViewAgenda
    "ViewCarousel" -> MaterialSymbols.ViewCarousel
    "ViewList" -> MaterialSymbols.ViewList
    "ViewModule" -> MaterialSymbols.ViewModule
    "ViewQuilt" -> MaterialSymbols.ViewQuilt
    "Visibility" -> MaterialSymbols.Visibility
    "VisibilityOff" -> MaterialSymbols.VisibilityOff
    "VolumeDown" -> MaterialSymbols.VolumeDown
    "VolumeUp" -> MaterialSymbols.VolumeUp
    "Warning" -> MaterialSymbols.Warning
    "WbSunny" -> MaterialSymbols.WbSunny
    "Whatshot" -> MaterialSymbols.Whatshot
    else -> MaterialSymbols.Settings
}
