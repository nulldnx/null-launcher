package com.nulldnx.launcher.util

import java.util.Locale

object DotCommands {
    const val THEME = ".theme"
    const val HIDDEN = ".hidden"
    const val POWER = ".power"

    fun isTheme(query: String): Boolean =
        query.trim().lowercase(Locale.ROOT) == THEME

    fun isHidden(query: String): Boolean =
        query.trim().lowercase(Locale.ROOT) == HIDDEN

    fun isPower(query: String): Boolean =
        query.trim().lowercase(Locale.ROOT) == POWER

    fun isDotCommand(query: String): Boolean =
        isTheme(query) || isHidden(query) || isPower(query)
}
