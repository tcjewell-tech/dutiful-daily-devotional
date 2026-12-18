package com.example.dutifuldailydevotional.model

import androidx.compose.runtime.Immutable

@Immutable
data class SourceReference(val work: String, val division: Int, val verses: IntRange?) {
    fun contains(verse: Int): Boolean = verses?.contains(verse) ?: true

    companion object {
        private val bible = Regex("""(.+?) (\d+):(\d+)(?:-(\d+))?""")
        private val quran = Regex("""Qur['’]an (\d+):(\d+)(?:-(\d+))?""")
        private val enchiridion = Regex("""Enchiridion (\d+)""")
        private val stoic = Regex("""(Meditations|Seneca, Letters) (\d+)\.(\d+)(?:-(\d+))?""")

        fun parse(reference: String, tradition: Tradition): SourceReference? {
            val text = reference.trim { it == '\t' || it.category == CharCategory.SPACE_SEPARATOR }
            return when (tradition) {
                Tradition.CHRISTIAN, Tradition.JEWISH -> bible.matchEntire(text)?.groupValues?.let {
                    make(it[1], it[2], it[3], it[4])
                }
                Tradition.MUSLIM -> quran.matchEntire(text)?.groupValues?.let {
                    val surah = it[1].toIntOrNull()
                    if (surah == null || surah !in 1..114) null else make(surah.toString(), it[1], it[2], it[3])
                }
                Tradition.HUMANIST -> {
                    val chapter = enchiridion.matchEntire(text)
                    if (chapter != null) {
                        chapter.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
                            ?.let { SourceReference("Enchiridion", it, null) }
                    } else {
                        stoic.matchEntire(text)?.groupValues?.let {
                            make(if (it[1] == "Meditations") "Meditations" else "Letters", it[2], it[3], it[4])
                        }
                    }
                }
            }
        }

        private fun make(work: String, division: String, first: String, last: String): SourceReference? {
            val d = division.toIntOrNull() ?: return null
            val a = first.toIntOrNull() ?: return null
            val b = if (last.isEmpty()) a else last.toIntOrNull() ?: return null
            if (d <= 0 || a <= 0 || b < a) return null
            return SourceReference(work, d, a..b)
        }
    }
}
