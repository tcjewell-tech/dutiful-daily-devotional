package com.example.dutifuldailydevotional

import com.example.dutifuldailydevotional.model.DeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkTest {
    @Test fun widgetLinkOpensToday() {
        assertEquals(DeepLink.Today, DeepLink.parse("dutifuldevotional://today"))
    }

    @Test fun pathAndQueryDoNotChangeTheHostRouteLikeIos() {
        assertEquals(DeepLink.Today, DeepLink.parse("dutifuldevotional://today/extra/segment?from=widget"))
        assertNull(DeepLink.parse("dutifuldevotional://archive/today"))
    }

    @Test fun ignoresMalformedAndUnrelatedLinks() {
        for (uri in listOf(null, "", "otherapp://today", "dutifuldevotional://archive", "dutifuldevotional:today",
            "dutifuldevotional://today.example", "dutifuldevotional://today/%", "not a link")) {
            assertNull(uri, DeepLink.parse(uri))
        }
    }
}
