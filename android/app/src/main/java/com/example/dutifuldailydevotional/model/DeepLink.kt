package com.example.dutifuldailydevotional.model

sealed interface DeepLink {
    data object Today : DeepLink

    companion object {
        // The iOS route is selected by scheme and host. Paths, queries and fragments are optional.
        private val today = Regex("""dutifuldevotional://today(?::[0-9]+)?(?:[/?#].*)?""")
        private val malformed = Regex("""[\s\p{Cc}\p{Z}<>"{}|\\^`]|%(?![0-9A-Fa-f]{2})|#.*#""")

        fun parse(uriString: String?): DeepLink? {
            if (uriString == null || !today.matches(uriString) || malformed.containsMatchIn(uriString)) return null
            return Today
        }
    }
}
