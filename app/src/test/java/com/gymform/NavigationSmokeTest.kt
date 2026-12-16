package com.gymform

import com.gymform.ui.navigation.GymFormDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationSmokeTest {

    @Test
    fun destinations_containAllFiveRequiredScreensWithUniqueRoutes() {
        val routes = GymFormDestination.entries.map { it.route }
        assertEquals(5, routes.size)
        assertEquals(routes.distinct().size, routes.size)
        assertTrue(routes.containsAll(listOf("home", "record", "analyze", "history", "stats")))
    }
}
