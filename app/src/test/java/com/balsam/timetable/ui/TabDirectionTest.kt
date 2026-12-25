package com.balsam.timetable.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TabDirectionTest {
    @Test fun adjacentAndNonAdjacentTabsUseDestinationOrder() {
        for (from in 0..3) for (to in 0..3) {
            assertEquals(to.compareTo(from), tabSlideDirection(from, to))
        }
    }

    @Test fun detailRoutesNeverPretendToBeTabs() {
        assertEquals(0, tabSlideDirection(-1, 2))
        assertEquals(0, tabSlideDirection(1, -1))
    }
}
