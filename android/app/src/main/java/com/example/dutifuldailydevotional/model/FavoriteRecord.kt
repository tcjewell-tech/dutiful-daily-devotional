package com.example.dutifuldailydevotional.model

import androidx.compose.runtime.Immutable

@Immutable
data class FavoriteRecord(val devotionalId: String, val createdAtMillis: Long)
