package com.hitarashi.multibox.presentation.navigation

internal fun isMainRootRoute(route: String?): Boolean = when (route) {
    Screen.Home.route,
    Screen.Search.route,
    Screen.Library.route,
    Screen.WatchHome.route,
    Screen.WatchSearch.route,
    Screen.WatchLibrary.route,
    Screen.MoviesHome.route,
    Screen.ReadingsHome.route -> true
    else -> false
}

internal fun mainRootRouteIndex(route: String?): Int? = when (route) {
    Screen.Home.route, Screen.WatchHome.route -> 0
    Screen.Search.route, Screen.WatchSearch.route -> 1
    Screen.Library.route, Screen.WatchLibrary.route -> 2
    else -> null
}
