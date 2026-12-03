package com.example.famekodriver.core.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class MapStyleManagerTest {

    @Test
    fun testRouteLineColorsForLightAndDark() {
        val lightRouteColor = MapStyleManager.getRouteLineColor(isDark = false)
        val darkRouteColor = MapStyleManager.getRouteLineColor(isDark = true)

        assertEquals("#004E89", lightRouteColor)
        assertEquals("#38BDF8", darkRouteColor)
    }

    @Test
    fun testStyleUrlsForOsmProvider() {
        val lightUrl = MapStyleManager.getStyleUrl(
            context = mockContext(isNightMode = false),
            mode = MapAppearanceMode.LIGHT
        )
        val darkUrl = MapStyleManager.getStyleUrl(
            context = mockContext(isNightMode = false),
            mode = MapAppearanceMode.DARK
        )

        assertEquals(MapStyleManager.OSM_LIGHT_STYLE, lightUrl)
        assertEquals(MapStyleManager.OSM_DARK_STYLE, darkUrl)
    }

    @Test
    fun testSystemModeThemeResolution() {
        val darkSystemContext = mockContext(isNightMode = true)
        val lightSystemContext = mockContext(isNightMode = false)

        assertTrue(MapStyleManager.isDarkMode(darkSystemContext, MapAppearanceMode.SYSTEM))
        assertFalse(MapStyleManager.isDarkMode(lightSystemContext, MapAppearanceMode.SYSTEM))

        // Explicit LIGHT/DARK overrides system
        assertFalse(MapStyleManager.isDarkMode(darkSystemContext, MapAppearanceMode.LIGHT))
        assertTrue(MapStyleManager.isDarkMode(lightSystemContext, MapAppearanceMode.DARK))

        val darkSystemUrl = MapStyleManager.getStyleUrl(darkSystemContext, MapAppearanceMode.SYSTEM)
        val lightSystemUrl = MapStyleManager.getStyleUrl(lightSystemContext, MapAppearanceMode.SYSTEM)

        assertEquals(MapStyleManager.OSM_DARK_STYLE, darkSystemUrl)
        assertEquals(MapStyleManager.OSM_LIGHT_STYLE, lightSystemUrl)
    }

    private fun mockContext(isNightMode: Boolean): android.content.Context {
        val context = org.mockito.Mockito.mock(android.content.Context::class.java)
        val resources = org.mockito.Mockito.mock(android.content.res.Resources::class.java)
        val config = android.content.res.Configuration()
        config.uiMode = if (isNightMode) {
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        } else {
            android.content.res.Configuration.UI_MODE_NIGHT_NO
        }
        org.mockito.Mockito.`when`(context.resources).thenReturn(resources)
        org.mockito.Mockito.`when`(resources.configuration).thenReturn(config)
        return context
    }
}
