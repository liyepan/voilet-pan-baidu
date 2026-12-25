package com.linuxacme.voiletpan

import com.linuxacme.voiletpan.data.model.HolidayThemeMode
import com.linuxacme.voiletpan.ui.theme.HolidayThemeManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class HolidayThemeTest {
    @Test
    fun autoModeActivatesOnlyOnDecember25() {
        assertTrue(HolidayThemeManager.isChristmasActive(HolidayThemeMode.AUTO, Calendar.DECEMBER, 25))
        assertFalse(HolidayThemeManager.isChristmasActive(HolidayThemeMode.AUTO, Calendar.DECEMBER, 24))
        assertFalse(HolidayThemeManager.isChristmasActive(HolidayThemeMode.AUTO, Calendar.DECEMBER, 26))
        assertFalse(HolidayThemeManager.isChristmasActive(HolidayThemeMode.AUTO, Calendar.NOVEMBER, 25))
    }

    @Test
    fun alwaysChristmasOverridesDate() {
        assertTrue(HolidayThemeManager.isChristmasActive(HolidayThemeMode.ALWAYS_CHRISTMAS, Calendar.JULY, 1))
    }

    @Test
    fun offDisablesEvenOnChristmasDay() {
        assertFalse(HolidayThemeManager.isChristmasActive(HolidayThemeMode.OFF, Calendar.DECEMBER, 25))
    }
}
