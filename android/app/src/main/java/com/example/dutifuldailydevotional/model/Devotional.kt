package com.example.dutifuldailydevotional.model

import androidx.compose.runtime.Immutable

@Immutable
data class Devotional(
    val tradition: Tradition,
    val day: Int,
    val theme: String,
    val reference: String,
    val passageText: String,
    val reflection: String,
    val studyPrompts: List<String>,
) {
    /** Same id format as iOS, e.g. "christian-1". Keys favorites and notes. */
    val id: String get() = "${tradition.key}-$day"
    val shareText: String get() = "$passageText\n— $reference"
}
