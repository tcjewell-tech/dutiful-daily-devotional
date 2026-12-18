package com.example.dutifuldailydevotional.data.content

import android.util.JsonReader
import com.example.dutifuldailydevotional.model.SourceReference
import com.example.dutifuldailydevotional.model.TextDivision
import com.example.dutifuldailydevotional.model.TextVerse
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader

object LocalTextParser {
    fun division(json: String, number: Int): TextDivision? {
        try {
            val divisions = JSONObject(json).getJSONArray("divisions")
            for (i in 0 until divisions.length()) {
                val division = divisions.getJSONObject(i)
                if (division.getInt("number") != number) continue
                val verses = division.getJSONArray("verses")
                return TextDivision(number, List(verses.length()) { index ->
                    val verse = verses.getJSONObject(index)
                    TextVerse(verse.getInt("number"), verse.getString("text"))
                })
            }
        } catch (_: JSONException) {
            return null
        }
        return null
    }

    fun divisionFromStream(input: InputStream, number: Int): TextDivision? {
        try {
            JsonReader(BufferedReader(InputStreamReader(input, Charsets.UTF_8), 8192)).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    if (reader.nextName() != "divisions") {
                        reader.skipValue()
                        continue
                    }
                    reader.beginArray()
                    while (reader.hasNext()) {
                        readDivision(reader, number)?.let { return it }
                    }
                    reader.endArray()
                }
                reader.endObject()
            }
        } catch (_: IOException) {
            return null
        } catch (_: IllegalStateException) {
            return null
        } catch (_: NumberFormatException) {
            return null
        }
        return null
    }

    private fun readDivision(reader: JsonReader, target: Int): TextDivision? {
        var number: Int? = null
        var verses: List<TextVerse>? = null
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "number" -> number = reader.nextInt()
                // Bundled works put number first. Also support reordered object fields.
                "verses" -> if (number == null || number == target) {
                    verses = readVerses(reader)
                } else {
                    reader.skipValue()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return if (number == target && verses != null) TextDivision(target, verses) else null
    }

    private fun readVerses(reader: JsonReader): List<TextVerse> = buildList {
        reader.beginArray()
        while (reader.hasNext()) {
            var number: Int? = null
            var text: String? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "number" -> number = reader.nextInt()
                    "text" -> text = reader.nextString()
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            add(TextVerse(checkNotNull(number), checkNotNull(text)))
        }
        reader.endArray()
    }

    fun passageText(division: TextDivision, reference: SourceReference): String? {
        val verses = division.verses.filter { reference.contains(it.number) }
        if (verses.isEmpty()) return null
        val range = reference.verses
        if (range != null && (verses.size != range.count() || verses.distinctBy { it.number }.size != verses.size)) {
            return null
        }
        return verses.joinToString(" ") { it.text }
    }
}
