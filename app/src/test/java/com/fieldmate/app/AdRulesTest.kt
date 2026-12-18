package com.fieldmate.app

import com.fieldmate.app.ads.AfterSaveRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The full-screen ad after saving stays rare. */
class AdRulesTest {
    private val day = 24L * 60 * 60 * 1000
    private val first = 1_000_000_000_000L
    private val later = first + 4 * day

    @Test fun allowedWhenEveryRulePasses() =
        assertTrue(AfterSaveRule.allowed(now = later, firstUse = first, saves = 5, lastShown = 0, shownToday = 0))

    @Test fun notInTheFirstThreeDays() =
        assertFalse(AfterSaveRule.allowed(now = first + 2 * day, firstUse = first, saves = 50, lastShown = 0, shownToday = 0))

    @Test fun notBeforeTheFifthSave() =
        assertFalse(AfterSaveRule.allowed(now = later, firstUse = first, saves = 4, lastShown = 0, shownToday = 0))

    @Test fun atMostOneEveryFifteenMinutes() =
        assertFalse(AfterSaveRule.allowed(now = later, firstUse = first, saves = 9, lastShown = later - 14 * 60_000, shownToday = 1))

    @Test fun atMostTwoADay() =
        assertFalse(AfterSaveRule.allowed(now = later, firstUse = first, saves = 9, lastShown = 0, shownToday = 2))
}
