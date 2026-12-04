package com.hitarashi.multibox.presentation.navigation

internal fun isMainRootRoute(route: String?): Boolean = when (route) {
    Screen.Home.route,
    Screen.Search.route,
    Screen.Library.route,
    Screen.WatchHome.route,
    Screen.WatchSearch.route,
    Screen.WatchLibrary.route,
    Screen.MoviesHome.route,
    Screen.ReadingsHome.route,
    Screen.ReadingsSearch.route,
    Screen.ReadingsLibrary.route -> true
    else -> false
}

internal fun mainRootRouteIndex(route: String?): Int? = when (route) {
    Screen.Home.route, Screen.WatchHome.route, Screen.ReadingsHome.route -> 0
    Screen.Search.route, Screen.WatchSearch.route, Screen.ReadingsSearch.route -> 1
    Screen.Library.route, Screen.WatchLibrary.route, Screen.ReadingsLibrary.route -> 2
    else -> null
}
