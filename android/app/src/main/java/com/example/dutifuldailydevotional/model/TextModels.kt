package com.example.dutifuldailydevotional.model

import androidx.compose.runtime.Immutable

@Immutable
data class TextVerse(val number: Int, val text: String)

@Immutable
data class TextDivision(val number: Int, val verses: List<TextVerse>)
