package com.hitarashi.multibox.presentation.navigation

internal fun isMainRootRoute(route: String?): Boolean = when (route?.substringBefore('?')) {
    Screen.Home.rootRoute,
    Screen.Search.rootRoute,
    Screen.Library.rootRoute,
    Screen.WatchHome.rootRoute,
    Screen.WatchSearch.rootRoute,
    Screen.WatchLibrary.rootRoute,
    Screen.MoviesHome.rootRoute,
    Screen.ReadingsHome.rootRoute,
    Screen.ReadingsSearch.rootRoute,
    Screen.ReadingsLibrary.rootRoute -> true
    else -> false
}

internal fun mainRootRouteIndex(route: String?): Int? = when (route?.substringBefore('?')) {
    Screen.Home.rootRoute, Screen.WatchHome.rootRoute, Screen.ReadingsHome.rootRoute -> 0
    Screen.Search.rootRoute, Screen.WatchSearch.rootRoute, Screen.ReadingsSearch.rootRoute -> 1
    Screen.Library.rootRoute, Screen.WatchLibrary.rootRoute, Screen.ReadingsLibrary.rootRoute -> 2
    else -> null
}
