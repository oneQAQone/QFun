package me.yxp.qfun.plugin.view

import org.junit.Assert.assertEquals
import org.junit.Test

class PluginEntryModeTest {

    @Test
    fun missingOrUnknownPreferenceRestoresOriginalFloatingEntry() {
        assertEquals(setOf(PluginEntryMode.FLOATING), PluginEntryMode.parse(null))
        assertEquals(setOf(PluginEntryMode.FLOATING), PluginEntryMode.parse("obsolete"))
    }

    @Test
    fun emptyValueDisablesEveryEntry() {
        assertEquals(emptySet<PluginEntryMode>(), PluginEntryMode.parse(""))
    }

    @Test
    fun everyModeHasAStableDistinctStoredValue() {
        assertEquals(2, PluginEntryMode.entries.map { it.preferenceValue }.toSet().size)
        for (mode in PluginEntryMode.entries) {
            assertEquals(setOf(mode), PluginEntryMode.parse(mode.preferenceValue))
        }
    }

    @Test
    fun bothEntriesCanBeEnabledAtTheSameTime() {
        assertEquals(
            setOf(PluginEntryMode.FLOATING, PluginEntryMode.PLUS_PANEL),
            PluginEntryMode.parse("floating,plus_panel")
        )
    }
}
