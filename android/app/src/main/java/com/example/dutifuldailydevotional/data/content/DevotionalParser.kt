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
            var sorted = true
            var previousDay = Int.MIN_VALUE
            val parsed = List(entries.length()) { i ->
                val e = entries.getJSONObject(i)
                val day = e.getInt("day")
                if (day < previousDay) sorted = false
                previousDay = day
                val prompts = e.getJSONArray("studyPrompts")
                Devotional(
                    tradition,
                    day,
                    e.getString("theme"),
                    e.getString("reference"),
                    e.getString("passageText"),
                    e.getString("reflection"),
                    List(prompts.length()) { j -> prompts.getString(j) },
                )
            }
            if (sorted) parsed else parsed.sortedBy { it.day }
        }
    } catch (e: JSONException) {
        emptyList()
    }
}
