package com.nulldnx.launcher.model

sealed class SearchResult {
    data class AppItem(val app: AppInfo) : SearchResult()
    data class ContactItem(val contact: ContactInfo) : SearchResult()
    data class ClickToChatCard(
        val rawInput: String,
        val formattedNumber: String,
        val internationalNumber: String,
        val countryLabel: String
    ) : SearchResult()
    data class CalculatorItem(val formula: String, val result: String) : SearchResult()
    data class WebSearchItem(val query: String) : SearchResult()
    data class ChipActionItem(val id: String, val label: String, val iconRes: Int) : SearchResult()
}
