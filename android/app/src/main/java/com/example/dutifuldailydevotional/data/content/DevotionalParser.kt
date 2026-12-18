package com.example.dutifuldailydevotional.data.content

import com.example.dutifuldailydevotional.model.Devotional
import com.example.dutifuldailydevotional.model.Tradition
import org.json.JSONException
import org.json.JSONObject

object DevotionalParser {
    /** Entries sorted by day; malformed content yields an empty list (tests catch it before release). */
    fun parse(json: String, tradition: Tradition): List<Devotional> = try {
        val root = JSONObject(json)
        if (root.getString("tradition") != tradition.key) {
            emptyList()
        } else {
            val entries = root.getJSONArray("entries")
            (0 until entries.length()).map { i ->
                val e = entries.getJSONObject(i)
                val prompts = e.getJSONArray("studyPrompts")
                Devotional(
                    tradition, e.getInt("day"), e.getString("theme"), e.getString("reference"),
                    e.getString("passageText"), e.getString("reflection"),
                    (0 until prompts.length()).map(prompts::getString),
                )
            }.sortedBy { it.day }
        }
    } catch (e: JSONException) {
        emptyList()
    }
}
