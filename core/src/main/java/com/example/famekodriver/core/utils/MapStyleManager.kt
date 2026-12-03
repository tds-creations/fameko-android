package com.example.famekodriver.core.utils

import android.content.Context
import android.content.res.Configuration
import android.util.Log
import com.example.famekodriver.core.data.SessionManager
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style

enum class MapAppearanceMode {
    SYSTEM,
    LIGHT,
    DARK
}

/**
 * Centralized Map Style Manager responsible for resolving Light and Dark map styles
 * for OpenStreetMap (OSM) tile rendering via MapLibre, preserving map camera/overlays,
 * and gracefully handling style load errors.
 */
object MapStyleManager {
    private const val TAG = "MapStyleManager"

    // OpenStreetMap (OSM) Compatible Vector Styles for MapLibre
    const val OSM_LIGHT_STYLE = "https://basemaps.cartocdn.com/gl/positron-gl-style/style.json"
    const val OSM_DARK_STYLE = "https://basemaps.cartocdn.com/gl/dark-matter-gl-style/style.json"

    /**
     * Determines whether dark mode should be applied based on the user's MapAppearanceMode
     * preference and the system theme configuration.
     */
    fun isDarkMode(context: Context, mode: MapAppearanceMode): Boolean {
        return when (mode) {
            MapAppearanceMode.LIGHT -> false
            MapAppearanceMode.DARK -> true
            MapAppearanceMode.SYSTEM -> {
                val nightModeFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightModeFlags == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    /**
     * Resolves the appropriate OSM map style URL based on appearance mode and context.
     */
    fun getStyleUrl(context: Context, mode: MapAppearanceMode): String {
        val dark = isDarkMode(context, mode)
        return if (dark) OSM_DARK_STYLE else OSM_LIGHT_STYLE
    }

    /**
     * Resolves active OSM style URL using saved SessionManager preferences.
     */
    fun getActiveStyleUrl(context: Context, sessionManager: SessionManager): String {
        val mode = sessionManager.getMapAppearanceMode()
        return getStyleUrl(context, mode)
    }

    /**
     * Applies a style URL to a MapLibreMap instance, preserving camera state and executing callbacks.
     */
    fun applyStyle(
        context: Context,
        map: MapLibreMap,
        styleUrl: String,
        onStyleLoaded: (Style) -> Unit,
        onStyleError: ((String) -> Unit)? = null
    ) {
        val preservedCameraPosition: CameraPosition = map.cameraPosition
        Log.d(TAG, "Applying OSM style: $styleUrl, preserving camera pos: ${preservedCameraPosition.target}")

        map.setStyle(styleUrl) { style ->
            try {
                // Restore camera position to prevent reset when switching styles
                map.moveCamera(CameraUpdateFactory.newCameraPosition(preservedCameraPosition))
                onStyleLoaded(style)
            } catch (e: Exception) {
                Log.e(TAG, "Error during style load callback execution", e)
                onStyleError?.invoke(e.message ?: "Failed to set style layers")
            }
        }
    }

    /**
     * Returns high-contrast navigation line color based on whether dark mode is active.
     */
    fun getRouteLineColor(isDark: Boolean): String {
        return if (isDark) "#38BDF8" else "#004E89" // Bright Cyan Blue for Dark Mode, Deep Navy for Light Mode
    }
}
