package com.example.dutifuldailydevotional

import android.content.Context
import com.example.dutifuldailydevotional.data.content.AssetContentRepository
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

// Temporary synchronous API for the original screens and widget.
typealias Tradition = com.example.dutifuldailydevotional.model.Tradition
typealias Devotional = com.example.dutifuldailydevotional.model.Devotional
typealias SourceReference = com.example.dutifuldailydevotional.model.SourceReference
typealias TextVerse = com.example.dutifuldailydevotional.model.TextVerse
typealias TextDivision = com.example.dutifuldailydevotional.model.TextDivision
typealias DevotionalParser = com.example.dutifuldailydevotional.data.content.DevotionalParser
typealias DevotionalProvider = com.example.dutifuldailydevotional.data.content.DevotionalProvider
typealias LocalText = com.example.dutifuldailydevotional.data.content.LocalTextParser

object ContentRepository {
    private var instance: AssetContentRepository? = null

    @Synchronized
    private fun repo(context: Context) = instance ?: AssetContentRepository(context).also { instance = it }

    fun devotionals(context: Context, tradition: Tradition) = repo(context).devotionalsSync(tradition)

    fun today(context: Context, tradition: Tradition, date: LocalDate = LocalDate.now()) =
        repo(context).todaySync(tradition, date)

    fun byId(context: Context, id: String) = repo(context).byIdSync(id)

    fun division(context: Context, devotional: Devotional) = runBlocking {
        repo(context).loadDivision(devotional)
    }
}
