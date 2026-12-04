package com.nuvio.tv.livetv.data

// Extracted from NuvioPlusIPTV LiveTvRepository and GuideListingCoverage so
// the XMLTV parser can be integrated before the full playlist repository.
private val PLACEHOLDER_TITLES = Regex(
    """(programming|program|programme|no information|no info|no program information|no programme information|""" +
        """to be announced|tba|tbd|n/?a|off air|no data|no epg|not available|information not available|""" +
        """regular programming|scheduled programming|paid programming|coming soon|no program guide available)\.?"""
)
private val otherGuidePlaceholders = setOf("", "schedule unavailable", "no schedule", "check back later", "no event")

internal fun isGuidePlaceholderTitle(title: String): Boolean =
    PLACEHOLDER_TITLES.matches(title.trim().lowercase())

internal fun isExplicitGuidePlaceholder(title: String): Boolean =
    isGuidePlaceholderTitle(title) || title.trim().lowercase() in otherGuidePlaceholders
