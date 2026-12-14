package com.ivor.ivormusic.ui.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MediaRouter measures the theme's colorPrimary against white, and the
 * measurement throws on anything that is not opaque. 5.4 crashed when the
 * Cast picker read a colorPrimary the theme never defined, which reads as 0.
 */
class CastRouteButtonTest {

    @Test
    fun opaqueColorsCanBeMeasured() {
        assertTrue(isOpaqueThemeColor(resolved = true, color = 0xFFFFFFFF.toInt()))
        assertTrue(isOpaqueThemeColor(resolved = true, color = 0xFF000000.toInt()))
        assertTrue(isOpaqueThemeColor(resolved = true, color = 0xFF212121.toInt()))
    }

    @Test
    fun aMissingColorIsRejected() {
        // The exact value behind "background can not be translucent: #0".
        assertFalse(isOpaqueThemeColor(resolved = true, color = 0))
        assertFalse(isOpaqueThemeColor(resolved = false, color = 0xFFFFFFFF.toInt()))
    }

    @Test
    fun aTranslucentColorIsRejected() {
        assertFalse(isOpaqueThemeColor(resolved = true, color = 0x80FFFFFF.toInt()))
        assertFalse(isOpaqueThemeColor(resolved = true, color = 0xFEFFFFFF.toInt()))
    }

    @Test
    fun theCastThemeColorsAreOpaque() {
        // Keep in step with res/values/cast_route_theme.xml and its night copy.
        for (color in listOf(0xFFFFFFFF, 0xFF6750A4, 0xFF212121, 0xFFD0BCFF)) {
            assertTrue(isOpaqueThemeColor(resolved = true, color = color.toInt()))
        }
    }
}
