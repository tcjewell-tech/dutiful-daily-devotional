package com.example.dutifuldailydevotional.model

/** Mirrors `Shared/Tradition.swift`; `key` matches the JSON file names and `tradition` field. */
enum class Tradition(
    val displayName: String,
    val sourceName: String,
    val sourceAttribution: String,
    val textDirectory: String,
) {
    CHRISTIAN(
        "Christian", "World English Bible",
        "Scripture from the World English Bible (WEB), which is in the public domain.", "web",
    ),
    JEWISH(
        "Jewish", "JPS 1917 Tanakh",
        "Scripture from The Holy Scriptures According to the Masoretic Text (Jewish Publication Society, 1917), " +
            "which is in the public domain. Verse numbers follow the Hebrew text.", "jps1917",
    ),
    MUSLIM(
        "Muslim", "The Qur'an, Pickthall translation",
        "Qur'an text from The Meaning of the Glorious Koran, translated by Marmaduke Pickthall (1930), " +
            "in the public domain in the United States.", "pickthall",
    ),
    HUMANIST(
        "Humanist", "Stoic writings: Marcus Aurelius, Epictetus, Seneca",
        "Marcus Aurelius, Meditations, and Epictetus, Enchiridion, translated by George Long; Seneca, Moral " +
            "Letters to Lucilius, translated by Richard M. Gummere. All in the public domain.", "stoics",
    );

    val key: String get() = name.lowercase()

    companion object {
        fun fromKey(key: String?): Tradition? = entries.firstOrNull { it.key == key }
    }
}
